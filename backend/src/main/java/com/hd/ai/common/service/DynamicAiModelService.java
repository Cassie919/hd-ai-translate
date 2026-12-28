package com.hd.ai.common.service;

import com.hd.ai.common.entity.AiGlobalConfig;
import com.hd.ai.common.entity.UserAiConfig;
import com.hd.ai.common.repository.AiGlobalConfigRepository;
import com.hd.ai.common.repository.UserAiConfigRepository;
import com.hd.ai.maiMemo.repository.UserRepository;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 动态 AI 模型解析服务。
 * <p>
 * 核心职责：根据用户动态解析出对应的 {@link ChatModel}，实现「全局默认 + 用户个人」两级配置：
 * <ul>
 *   <li>用户设置了个人 api-key / model，则使用个人配置（仅该用户生效）；</li>
 *   <li>否则回落到全局默认配置（所有用户共享）。</li>
 * </ul>
 * <p>
 * 由于 Spring Boot 自动装配的 ChatModel 是启动时构建的单例，无法在运行时切换 key/model，
 * 因此本服务在运行时通过 {@link MaasChatModel} 手动构建模型实例（底层走 Maas 多模态生成端点），
 * 并用本地 {@link ConcurrentHashMap} 缓存，避免每次请求重复创建（单机部署够用）。
 */
@Slf4j
@Service
public class DynamicAiModelService {

    private static final Long GLOBAL_CONFIG_ID = 1L;

    private final AiGlobalConfigRepository globalConfigRepository;
    private final UserAiConfigRepository userAiConfigRepository;
    private final UserRepository userRepository;

    /**
     * 默认 api-key（来自 yml: spring.ai.dashscope.api-key），作为全局配置的兜底初始值。
     */
    @Value("${spring.ai.dashscope.api-key:}")
    private String defaultApiKey;

    /**
     * 默认 model（来自 yml: spring.ai.dashscope.chat.options.model），作为全局配置的兜底初始值。
     */
    @Value("${spring.ai.dashscope.chat.options.model:}")
    private String defaultModel;

    /**
     * 本地模型缓存：key = userId + "|" + apiKey + "|" + model，value = 构建好的 ChatModel。
     */
    private final Map<String, ChatModel> chatModelCache = new ConcurrentHashMap<>();

    public DynamicAiModelService(AiGlobalConfigRepository globalConfigRepository,
                                 UserAiConfigRepository userAiConfigRepository,
                                 UserRepository userRepository) {
        this.globalConfigRepository = globalConfigRepository;
        this.userAiConfigRepository = userAiConfigRepository;
        this.userRepository = userRepository;
    }

    /**
     * 启动时确保全局默认配置存在：若表为空，则用 yml 中的默认值初始化一行（id = 1）。
     * <p>
     * 容错保护：若首次启动时表尚未建好（ddl-auto 时序极端情况）导致异常，
     * 仅记录 warn，不中断启动。此时运行时仍可通过 {@link #resolveConfig} 的 yml 兜底正常工作。
     */
    @PostConstruct
    public void initGlobalConfig() {
        try {
            if (globalConfigRepository.findDefaultConfig().isEmpty()) {
                AiGlobalConfig config = AiGlobalConfig.builder()
                        .id(GLOBAL_CONFIG_ID)
                        .apiKey(defaultApiKey)
                        .model(defaultModel)
                        .build();
                globalConfigRepository.save(config);
                log.info("初始化全局默认 AI 配置完成, model={}", defaultModel);
            }
        } catch (Exception e) {
            log.warn("初始化全局默认 AI 配置失败（表可能尚未创建），将使用 yml 默认值兜底: {}", e.getMessage());
        }
    }

    /**
     * 根据 userId（Cookie 中的 userKey）解析出该用户应使用的 ChatModel。
     * <p>
     * 优先级：用户个人配置 &gt; 全局默认配置。
     *
     * @param userId Cookie 中的 userId（即 {@code User.userKey}）
     * @return 对应的 ChatModel
     */
    public ChatModel resolveChatModel(String userId) {
        ResolvedConfig resolved = resolveConfig(userId);
        String cacheKey = buildCacheKey(userId, resolved.apiKey(), resolved.model());

        return chatModelCache.computeIfAbsent(cacheKey, key -> buildChatModel(resolved.apiKey(), resolved.model()));
    }

    /**
     * 根据 userId 解析出对应的 ChatClient（基于动态模型构建）。
     * <p>
     * 供后续改造各 App 类时按需调用。
     *
     * @param userId Cookie 中的 userId（即 {@code User.userKey}）
     * @return 对应的 ChatClient
     */
    public ChatClient resolveChatClient(String userId) {
        return ChatClient.builder(resolveChatModel(userId)).build();
    }

    /**
     * 解析该用户最终生效的配置（个人优先，否则全局）。
     * <p>
     * 公开给 {@link com.hd.ai.common.service.AiConfigService} 复用，避免解析逻辑重复。
     *
     * @param userId Cookie 中的 userId（即 {@code User.userKey}）
     * @return 生效配置及来源
     */
    public ResolvedConfig resolveConfig(String userId) {
        // 个人配置
        if (userId != null && !userId.isBlank()) {
            Long userDbId = userRepository.findByUserKey(userId).map(u -> u.getId()).orElse(null);
            if (userDbId != null) {
                UserAiConfig userConfig = userAiConfigRepository.findByUserId(userDbId).orElse(null);
                if (userConfig != null && isNotEmpty(userConfig.getApiKey())) {
                    return new ResolvedConfig(userConfig.getApiKey(), userConfig.getModel(), "USER");
                }
            }
        }

        // 全局默认配置
        AiGlobalConfig global = globalConfigRepository.findDefaultConfig().orElse(null);
        if (global != null && isNotEmpty(global.getApiKey())) {
            return new ResolvedConfig(global.getApiKey(), global.getModel(), "GLOBAL");
        }

        // 兜底：使用 yml 默认值
        return new ResolvedConfig(defaultApiKey, defaultModel, "GLOBAL");
    }

    /**
     * 构建 MaasChatModel。
     * <p>
     * 底层直连 Maas 多模态生成端点，支持动态 apiKey 与 model，
     * 并兼容 Spring AI ChatClient 的 advisor / chat memory / tool callbacks。
     */
    private ChatModel buildChatModel(String apiKey, String model) {
        ChatModel chatModel = new MaasChatModel(apiKey, model);
        log.info("构建动态 MaasChatModel 完成, model={}", model);
        return chatModel;
    }

    /**
     * 失效指定用户的模型缓存（用户更新个人配置时调用）。
     */
    public void evict(String userId) {
        String prefix = userId + "|";
        chatModelCache.keySet().removeIf(key -> key.startsWith(prefix));
        log.info("已失效用户 {} 的模型缓存", userId);
    }

    /**
     * 失效全部模型缓存（全局配置变更时调用）。
     */
    public void evictAll() {
        chatModelCache.clear();
        log.info("已失效全部模型缓存");
    }

    private String buildCacheKey(String userId, String apiKey, String model) {
        return userId + "|" + apiKey + "|" + model;
    }

    private boolean isNotEmpty(String s) {
        return s != null && !s.isBlank();
    }

    /**
     * 解析后的最终配置（不可变）。
     *
     * @param apiKey 生效的 api-key（明文，仅内部使用）
     * @param model  生效的 model
     * @param source 来源：USER（个人）/ GLOBAL（全局默认）
     */
    public record ResolvedConfig(String apiKey, String model, String source) {
    }
}
