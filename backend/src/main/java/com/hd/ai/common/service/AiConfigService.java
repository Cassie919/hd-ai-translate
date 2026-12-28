package com.hd.ai.common.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hd.ai.common.dto.AiConfigResponse;
import com.hd.ai.common.dto.AiConfigTestResponse;
import com.hd.ai.common.entity.User;
import com.hd.ai.common.entity.UserAiConfig;
import com.hd.ai.common.repository.UserAiConfigRepository;
import com.hd.ai.maiMemo.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * AI 配置读写服务。
 * <p>
 * 负责查询/保存/删除当前用户的个人 AI 配置（api-key、model）。
 * 个人配置仅供该用户使用；未配置时回落到全局默认配置。
 */
@Slf4j
@Service
public class AiConfigService {

    /** 测试接口专用的官方 API 端点与模型（独立 HTTP 调用，不触碰全局 DashScope SDK 常量） */
    private static final String TEST_ENDPOINT =
            "https://cn-beijing.maas.qianwenaiapi.com/api/v1/services/aigc/multimodal-generation/generation";
    private static final String TEST_MODEL = "qwen4-35b-a3b";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final UserRepository userRepository;
    private final UserAiConfigRepository userAiConfigRepository;
    private final DynamicAiModelService dynamicAiModelService;

    public AiConfigService(UserRepository userRepository,
                           UserAiConfigRepository userAiConfigRepository,
                           DynamicAiModelService dynamicAiModelService) {
        this.userRepository = userRepository;
        this.userAiConfigRepository = userAiConfigRepository;
        this.dynamicAiModelService = dynamicAiModelService;
    }

    /**
     * 查询当前用户生效的 AI 配置（个人优先，否则全局）。
     * <p>
     * 返回的 apiKey 为脱敏值，避免明文回显。
     *
     * @param userId Cookie 中的 userId（即 {@code User.userKey}）
     * @return 生效配置（脱敏）
     */
    public AiConfigResponse getConfig(String userId) {
        DynamicAiModelService.ResolvedConfig resolved = dynamicAiModelService.resolveConfig(userId);
        boolean personal = "USER".equals(resolved.source());
        return AiConfigResponse.builder()
                .apiKey(maskApiKey(resolved.apiKey()))
                .model(resolved.model())
                .source(resolved.source())
                .personal(personal)
                .build();
    }

    /**
     * 保存/更新当前用户的个人 AI 配置。
     * <p>
     * apiKey / model 任一为空表示「保持原值不变」（用于前端脱敏后未回填的场景）。
     * 保存后失效该用户的模型缓存，使新配置即时生效。
     *
     * @param userId Cookie 中的 userId（即 {@code User.userKey}）
     * @param apiKey 新的 api-key（可为空，表示不修改）
     * @param model  新的 model（可为空，表示不修改）
     */
    public void saveConfig(String userId, String apiKey, String model) {
        // 查找或创建用户
        User user = userRepository.findByUserKey(userId)
                .orElseGet(() -> userRepository.save(User.builder().userKey(userId).build()));

        // 查找或创建个人配置
        UserAiConfig config = userAiConfigRepository.findByUserId(user.getId())
                .orElseGet(() -> UserAiConfig.builder().userId(user.getId()).build());

        // 仅覆盖非空字段
        if (apiKey != null && !apiKey.isBlank()) {
            config.setApiKey(apiKey.trim());
        }
        if (model != null && !model.isBlank()) {
            config.setModel(model.trim());
        }
        userAiConfigRepository.save(config);

        // 失效缓存，使新配置即时生效
        dynamicAiModelService.evict(userId);
        log.info("保存用户 {} 的 AI 配置完成", userId);
    }

    /**
     * 删除当前用户的个人 AI 配置，回落到全局默认。
     *
     * @param userId Cookie 中的 userId（即 {@code User.userKey}）
     */
    public void deleteConfig(String userId) {
        userRepository.findByUserKey(userId).ifPresent(user ->
                userAiConfigRepository.findByUserId(user.getId())
                        .ifPresent(userAiConfigRepository::delete));
        dynamicAiModelService.evict(userId);
        log.info("删除用户 {} 的个人 AI 配置完成", userId);
    }

    /**
     * 测试当前生效的 API Key 是否可用。
     * <p>
     * 通过独立 HTTP 调用（不依赖任何 DashScope SDK 全局状态）向专用端点 {@link #TEST_ENDPOINT}
     * 发起一次极简多模态对话，验证 api-key 连通性。
     * api-key 取自 {@link DynamicAiModelService#resolveConfig(String)}（个人优先，否则全局），不回显。
     *
     * @param userId Cookie 中的 userId（即 {@code User.userKey}）
     * @return 测试结果（模型、来源、成功标志、消息、耗时）
     */
    public AiConfigTestResponse testModel(String userId) {
        DynamicAiModelService.ResolvedConfig resolved = dynamicAiModelService.resolveConfig(userId);
        long start = System.currentTimeMillis();
        try {
            Map<String, Object> requestBody = Map.of(
                    "model", TEST_MODEL,
                    "input", Map.of("messages", List.of(Map.of(
                            "role", "user",
                            "content", List.of(Map.of("text", "只回复 OK"))))));

            String responseBody = RestClient.create().post()
                    .uri(TEST_ENDPOINT)
                    .header("Authorization", "Bearer " + resolved.apiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(requestBody)
                    .exchange((req, res) -> {
                        String body = new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8);
                        if (!res.getStatusCode().is2xxSuccessful()) {
                            throw new RuntimeException(body);
                        }
                        return body;
                    });

            JsonNode choices = OBJECT_MAPPER.readTree(responseBody)
                    .path("output").path("choices");
            String content = choices.isEmpty() ? "" : String.valueOf(
                    choices.get(0).path("message").path("content").path(0).path("text").asText());
            return AiConfigTestResponse.builder()
                    .model(TEST_MODEL)
                    .source(resolved.source())
                    .success(true)
                    .message(truncate(content, 200))
                    .elapsedMs(System.currentTimeMillis() - start)
                    .build();
        } catch (Exception e) {
            log.warn("测试模型可用性失败, model={}, source={}, error={}", TEST_MODEL, resolved.source(), e.getMessage());
            return AiConfigTestResponse.builder()
                    .model(TEST_MODEL)
                    .source(resolved.source())
                    .success(false)
                    .message(truncate(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage(), 300))
                    .elapsedMs(System.currentTimeMillis() - start)
                    .build();
        }
    }

    private String truncate(String text, int maxLength) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String trimmed = text.trim();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength) + "...";
    }

    /**
     * api-key 脱敏：保留前 4 位 + "****"。
     * 长度不足 4 位时整体用 "****" 代替。
     */
    private String maskApiKey(String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            return "";
        }
        if (apiKey.length() <= 4) {
            return "****";
        }
        return apiKey.substring(0, 4) + "****";
    }
}
