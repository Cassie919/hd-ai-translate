package com.hd.ai.common.service;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Maas（千问多模态生成端点）统一 HTTP 调用服务。
 * <p>
 * 与 {@link AiConfigService#testModel(String)} 已验证可用的调用方式保持一致：
 * 直连 {@link #ENDPOINT}，请求体为 DashScope 原生多模态格式，
 * 响应取 {@code output.choices[0].message.content[0].text}。
 * <p>
 * 按 userId 通过 {@link DynamicAiModelService#resolveConfig(String)} 动态解析 api-key / model
 * （个人优先，否则全局），不依赖任何 DashScope SDK 的默认 URL。
 */
@Slf4j
@Service
public class MaasChatService {

    public static final String ENDPOINT =
            "https://cn-beijing.maas.qianwenaiapi.com/api/v1/services/aigc/multimodal-generation/generation";

    private static final RestClient REST_CLIENT = RestClient.create();
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final DynamicAiModelService dynamicAiModelService;

    public MaasChatService(DynamicAiModelService dynamicAiModelService) {
        this.dynamicAiModelService = dynamicAiModelService;
    }

    /**
     * 发送一条 user 消息，返回模型输出的纯文本。
     */
    public String call(String userId, String message) {
        DynamicAiModelService.ResolvedConfig resolved = dynamicAiModelService.resolveConfig(userId);
        String responseBody = callRaw(resolved.apiKey(), resolved.model(),
                List.of(userMessage(message)), null);
        return extractText(responseBody);
    }

    /**
     * 发送一条 user 消息，并把模型输出解析为指定类型（自动去掉 ```json ... ``` 代码块包裹）。
     */
    public <T> T call(String userId, String message, ParameterizedTypeReference<T> typeRef) {
        return parseJson(call(userId, message), typeRef);
    }

    /**
     * 发送包含文本与媒体（图片 / PDF）的多模态 user 消息，返回模型输出的纯文本。
     */
    public String call(String userId, List<Map<String, Object>> contentParts) {
        DynamicAiModelService.ResolvedConfig resolved = dynamicAiModelService.resolveConfig(userId);
        String responseBody = callRaw(resolved.apiKey(), resolved.model(),
                List.of(userMessage(contentParts)), null);
        return extractText(responseBody);
    }

    /**
     * 发送多模态 user 消息，并把模型输出解析为指定类型。
     */
    public <T> T call(String userId, List<Map<String, Object>> contentParts, ParameterizedTypeReference<T> typeRef) {
        return parseJson(call(userId, contentParts), typeRef);
    }

    private <T> T parseJson(String content, ParameterizedTypeReference<T> typeRef) {
        try {
            JavaType javaType = OBJECT_MAPPER.getTypeFactory().constructType(typeRef.getType());
            return OBJECT_MAPPER.readValue(stripCodeFence(content), javaType);
        } catch (Exception e) {
            log.error("解析 Maas 返回 JSON 失败, content={}", content, e);
            throw new RuntimeException("解析 Maas 返回 JSON 失败", e);
        }
    }

    /**
     * 构造一条 Maas 多模态格式的 user 消息。
     */
    public static Map<String, Object> userMessage(String text) {
        return userMessage(List.of(textPart(text)));
    }

    /**
     * 构造一条 Maas 多模态格式的 user 消息（内容由多个 part 组成）。
     */
    public static Map<String, Object> userMessage(List<Map<String, Object>> contentParts) {
        return Map.of("role", "user", "content", contentParts);
    }

    public static Map<String, Object> textPart(String text) {
        return Map.of("text", text == null ? "" : text);
    }

    /** 图片 part：data URI，形如 data:image/png;base64,... */
    public static Map<String, Object> imagePart(String imageDataUri) {
        return Map.of("image", imageDataUri);
    }

    /** PDF 文件 part：data URI，形如 data:application/pdf;base64,... */
    public static Map<String, Object> pdfFilePart(String pdfDataUri) {
        return Map.of("type", "file", "file_data", pdfDataUri);
    }

    /**
     * 直接向 Maas 端点发起一次请求，返回原始响应体字符串。
     * 非 2xx 时抛出包含服务端原始报文的异常，便于排查。
     */
    public static String callRaw(String apiKey, String model,
                                 List<Map<String, Object>> messages,
                                 List<Map<String, Object>> tools) {
        Map<String, Object> input = new HashMap<>();
        input.put("messages", messages);
        Map<String, Object> body = new HashMap<>();
        body.put("model", model);
        body.put("input", input);
        if (tools != null && !tools.isEmpty()) {
            body.put("tools", tools);
        }
        long start = System.currentTimeMillis();
        log.info("Maas 请求开始, model={}, messages={}, tools={}, content={}",
                model, messages == null ? 0 : messages.size(), tools == null ? 0 : tools.size(),
                summarizeMessages(messages));
        try {
            return REST_CLIENT.post()
                    .uri(ENDPOINT)
                    .header("Authorization", "Bearer " + apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange((req, res) -> {
                        String respBody = new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8);
                        log.info("Maas 响应结束, model={}, status={}, elapsedMs={}, response={}",
                                model, res.getStatusCode().value(), System.currentTimeMillis() - start,
                                truncate(respBody, 500));
                        if (!res.getStatusCode().is2xxSuccessful()) {
                            throw new RuntimeException("Maas HTTP " + res.getStatusCode().value() + ": " + respBody);
                        }
                        return respBody;
                    });
        } catch (Exception e) {
            log.error("Maas 请求异常, model={}, elapsedMs={}, error={}",
                    model, System.currentTimeMillis() - start, e.getMessage());
            throw e;
        }
    }

    /** 生成消息摘要：文本截断、媒体仅标记，避免打印 base64 与过长 prompt，且不打印 apiKey。 */
    private static String summarizeMessages(List<Map<String, Object>> messages) {
        if (messages == null || messages.isEmpty()) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < messages.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            Map<String, Object> msg = messages.get(i);
            sb.append("{role=").append(msg.get("role"));
            Object content = msg.get("content");
            if (content instanceof List<?> parts) {
                StringBuilder text = new StringBuilder();
                boolean hasMedia = false;
                for (Object part : parts) {
                    if (part instanceof Map<?, ?> p) {
                        if (p.containsKey("text")) {
                            text.append(p.get("text"));
                        } else if (p.containsKey("image") || p.containsKey("file_data")) {
                            hasMedia = true;
                        }
                    } else if (part instanceof String s) {
                        text.append(s);
                    }
                }
                sb.append(", text=\"").append(truncate(text.toString(), 200)).append("\"");
                if (hasMedia) {
                    sb.append(", media=true");
                }
            } else if (content != null) {
                sb.append(", text=\"").append(truncate(content.toString(), 200)).append("\"");
            }
            sb.append("}");
        }
        return sb.append("]").toString();
    }

    private static String truncate(String text, int maxLength) {
        if (text == null) {
            return "";
        }
        String trimmed = text.trim();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength) + "...";
    }

    /**
     * 从 Maas 原始响应体中提取第一条 choice 的文本内容，
     * 兼容 {@code content} 为数组 {@code [{"text":"..."}]} 或直接字符串两种形式。
     */
    public static String extractText(String responseBody) {
        try {
            com.fasterxml.jackson.databind.JsonNode choices = OBJECT_MAPPER.readTree(responseBody)
                    .path("output").path("choices");
            if (choices.isEmpty()) {
                return "";
            }
            return extractTextNode(choices.get(0).path("message").path("content"));
        } catch (Exception e) {
            log.error("解析 Maas 响应失败, responseBody={}", responseBody, e);
            throw new RuntimeException("解析 Maas 响应失败", e);
        }
    }

    private static String extractTextNode(com.fasterxml.jackson.databind.JsonNode contentNode) {
        if (contentNode == null || contentNode.isMissingNode() || contentNode.isNull()) {
            return "";
        }
        if (contentNode.isTextual()) {
            return contentNode.asText();
        }
        if (contentNode.isArray()) {
            StringBuilder sb = new StringBuilder();
            for (com.fasterxml.jackson.databind.JsonNode part : contentNode) {
                if (part.has("text")) {
                    sb.append(part.path("text").asText());
                } else if (part.isTextual()) {
                    sb.append(part.asText());
                }
            }
            return sb.toString();
        }
        return contentNode.toString();
    }

    public static ObjectMapper objectMapper() {
        return OBJECT_MAPPER;
    }

    /**
     * 去掉模型可能输出的 ```json ... ``` 代码块包裹，只保留纯 JSON 文本。
     */
    public static String stripCodeFence(String content) {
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
