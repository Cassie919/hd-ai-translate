package com.hd.ai.translate.app;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hd.ai.common.interceptor.UserContext;
import com.hd.ai.common.service.DynamicAiModelService;
import com.hd.ai.translate.dto.TranslateItem;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Slf4j
public class APP_v1 {

    private final DynamicAiModelService dynamicAiModelService;
    private final ObjectMapper objectMapper;

    /**
     * 通过 {@link DynamicAiModelService} 按当前用户动态解析 ChatClient（底层走 Maas 多模态生成端点），
     * 支持个人配置优先、全局默认兜底，且不再依赖 Spring 自动装配的 DashScope 默认端点。
     */
    public APP_v1(DynamicAiModelService dynamicAiModelService, ObjectMapper objectMapper) {
        this.dynamicAiModelService = dynamicAiModelService;
        this.objectMapper = objectMapper;
    }

    public List<TranslateItem> ask(String message) {
        log.info("开始翻译请求");
        ChatClient chatClient = dynamicAiModelService.resolveChatClient(UserContext.getUserId());
        String content = chatClient
                .prompt()
                .user(message)
                .call()
                .content();
        List<TranslateItem> result = parseJsonList(content, new TypeReference<List<TranslateItem>>() {});
        log.info("翻译请求完成，返回结果: {}", result);
        return result;
    }

    /**
     * 通用 AI 调用方法，按指定类型反序列化返回结果。
     * 适用于返回结构非 {@link TranslateItem} 列表的场景，例如词性还原返回字符串列表。
     *
     * @param message 提示词
     * @param typeRef 目标返回类型的类型引用
     * @param <T>     返回类型
     * @return AI 返回结果
     */
    public <T> T ask(String message, ParameterizedTypeReference<T> typeRef) {
        log.info("开始 AI 请求");
        ChatClient chatClient = dynamicAiModelService.resolveChatClient(UserContext.getUserId());
        String content = chatClient
                .prompt()
                .user(message)
                .call()
                .content();
        T result = parseJson(content, objectMapper.getTypeFactory().constructType(typeRef.getType()));
        log.info("AI 请求完成，返回结果: {}", result);
        return result;
    }

    private <T> T parseJsonList(String content, TypeReference<T> typeRef) {
        return parseJson(content, objectMapper.getTypeFactory().constructType(typeRef.getType()));
    }

    private <T> T parseJson(String content, JavaType javaType) {
        try {
            return objectMapper.readValue(stripCodeFence(content), javaType);
        } catch (Exception e) {
            log.error("解析 AI 返回 JSON 失败, content={}", content, e);
            throw new RuntimeException("解析 AI 返回 JSON 失败", e);
        }
    }

    /**
     * 去掉模型可能输出的 ```json ... ``` 代码块包裹，只保留纯 JSON 文本。
     */
    private String stripCodeFence(String content) {
        if (content == null) {
            return "";
        }
        String text = content.trim();
        if (text.startsWith("```")) {
            int firstNewline = text.indexOf('\n');
            if (firstNewline >= 0) {
                text = text.substring(firstNewline + 1);
            }
            int lastFence = text.lastIndexOf("```");
            if (lastFence >= 0) {
                text = text.substring(0, lastFence);
            }
            text = text.trim();
        }
        return text;
    }

}
