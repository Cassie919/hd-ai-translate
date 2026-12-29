package com.hd.ai.common.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.DefaultToolExecutionEligibilityPredicate;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionEligibilityPredicate;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 基于 Maas 多模态生成端点的 {@link ChatModel} 实现。
 * <p>
 * 用于替代默认打向阿里云官方文本端点的 {@code DashScopeChatModel}，
 * 使 Spring AI 的 {@code ChatClient}（含 advisor / chat memory / tool callbacks）能继续零改动工作，
 * 同时底层请求走 {@link MaasChatService#ENDPOINT} 的正确 URL 与多模态消息格式。
 * <p>
 * Tool 调用循环与 {@code DashScopeChatModel} 一致，由 {@link ToolCallingManager} 驱动。
 */
@Slf4j
public class MaasChatModel implements ChatModel {

    private static final int MAX_TOOL_ROUNDS = 10;
    private static final ObjectMapper OBJECT_MAPPER = MaasChatService.objectMapper();

    private final String apiKey;
    private final String model;
    private final ToolCallingManager toolCallingManager;
    private final ToolExecutionEligibilityPredicate toolExecutionEligibilityPredicate;
    private final ChatOptions defaultOptions;

    public MaasChatModel(String apiKey, String model) {
        this.apiKey = apiKey;
        this.model = model;
        this.toolCallingManager = DefaultToolCallingManager.builder().build();
        this.toolExecutionEligibilityPredicate = new DefaultToolExecutionEligibilityPredicate();
        this.defaultOptions = ToolCallingChatOptions.builder().model(model).build();
    }

    @Override
    public ChatOptions getDefaultOptions() {
        return defaultOptions;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        ChatOptions runtimeOptions = prompt.getOptions() != null ? prompt.getOptions() : defaultOptions;
        List<Message> messages = new ArrayList<>(prompt.getInstructions());

        for (int round = 0; round < MAX_TOOL_ROUNDS; round++) {
            ChatResponse response = doCall(messages, runtimeOptions);
            if (!toolExecutionEligibilityPredicate.isToolExecutionRequired(runtimeOptions, response)) {
                return response;
            }
            ToolExecutionResult result = toolCallingManager.executeToolCalls(
                    new Prompt(messages, runtimeOptions), response);
            if (result.returnDirect()) {
                return ChatResponse.builder()
                        .generations(ToolExecutionResult.buildGenerations(result))
                        .build();
            }
            messages = new ArrayList<>(result.conversationHistory());
        }
        log.warn("MaasChatModel 工具调用达到最大轮数 {}, 返回最后一轮结果", MAX_TOOL_ROUNDS);
        return doCall(messages, runtimeOptions);
    }

    private ChatResponse doCall(List<Message> messages, ChatOptions options) {
        List<Map<String, Object>> maasMessages = new ArrayList<>(messages.size());
        for (Message message : messages) {
            maasMessages.addAll(toMaasMessages(message));
        }

        List<Map<String, Object>> tools = List.of();
        if (options instanceof ToolCallingChatOptions toolOptions) {
            List<ToolDefinition> definitions = toolCallingManager.resolveToolDefinitions(toolOptions);
            tools = toMaasTools(definitions);
        }

        log.debug("MaasChatModel 调用, model={}, messages={}, tools={}",
                model, maasMessages.size(), tools.size());
        String responseBody = MaasChatService.callRaw(apiKey, model, maasMessages, tools);
        ChatResponse response = parseResponse(responseBody);
        AssistantMessage output = response.getResult().getOutput();
        log.debug("MaasChatModel 返回, model={}, textLength={}, toolCalls={}",
                model,
                output.getText() == null ? 0 : output.getText().length(),
                output.getToolCalls() == null ? 0 : output.getToolCalls().size());
        return response;
    }

    private List<Map<String, Object>> toMaasMessages(Message message) {
        List<Map<String, Object>> result = new ArrayList<>();

        if (message instanceof ToolResponseMessage toolResponseMessage) {
            for (ToolResponseMessage.ToolResponse response : toolResponseMessage.getResponses()) {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("role", "tool");
                map.put("tool_call_id", response.id());
                map.put("content", List.of(Map.of("text", response.responseData() == null ? "" : response.responseData())));
                result.add(map);
            }
            return result;
        }

        String role;
        if (message instanceof SystemMessage) {
            role = "system";
        } else if (message instanceof UserMessage) {
            role = "user";
        } else if (message instanceof AssistantMessage) {
            role = "assistant";
        } else {
            role = switch (message.getMessageType()) {
                case SYSTEM -> "system";
                case USER -> "user";
                case ASSISTANT -> "assistant";
                default -> "user";
            };
        }

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("role", role);
        String text = message.getText() == null ? "" : message.getText();
        map.put("content", List.of(Map.of("text", text)));

        if (message instanceof AssistantMessage assistantMessage && assistantMessage.hasToolCalls()) {
            List<Map<String, Object>> toolCalls = new ArrayList<>();
            for (AssistantMessage.ToolCall tc : assistantMessage.getToolCalls()) {
                Map<String, Object> function = new LinkedHashMap<>();
                function.put("name", tc.name());
                function.put("arguments", tc.arguments() == null ? "{}" : tc.arguments());
                Map<String, Object> call = new LinkedHashMap<>();
                call.put("id", tc.id());
                call.put("type", "function");
                call.put("function", function);
                toolCalls.add(call);
            }
            map.put("tool_calls", toolCalls);
        }
        result.add(map);
        return result;
    }

    private List<Map<String, Object>> toMaasTools(List<ToolDefinition> definitions) {
        if (definitions == null || definitions.isEmpty()) {
            return List.of();
        }
        List<Map<String, Object>> tools = new ArrayList<>(definitions.size());
        for (ToolDefinition definition : definitions) {
            Map<String, Object> function = new LinkedHashMap<>();
            function.put("name", definition.name());
            function.put("description", definition.description());
            try {
                String schema = definition.inputSchema() == null || definition.inputSchema().isBlank()
                        ? "{}" : definition.inputSchema();
                function.put("parameters", OBJECT_MAPPER.readValue(schema, new TypeReference<Map<String, Object>>() {}));
            } catch (Exception e) {
                log.warn("解析工具 {} 的 inputSchema 失败: {}", definition.name(), e.getMessage());
                function.put("parameters", Map.of("type", "object", "properties", Map.of()));
            }
            Map<String, Object> tool = new LinkedHashMap<>();
            tool.put("type", "function");
            tool.put("function", function);
            tools.add(tool);
        }
        return tools;
    }

    private ChatResponse parseResponse(String responseBody) {
        try {
            JsonNode root = OBJECT_MAPPER.readTree(responseBody);
            JsonNode choices = root.path("output").path("choices");
            if (choices.isEmpty()) {
                return new ChatResponse(List.of(new Generation(new AssistantMessage(""))));
            }
            JsonNode messageNode = choices.get(0).path("message");
            String content = extractTextNode(messageNode.path("content"));
            List<AssistantMessage.ToolCall> toolCalls = extractToolCalls(messageNode.path("tool_calls"));
            Map<String, Object> metadata = new HashMap<>();
            metadata.put("id", root.path("request_id").asText(""));
            AssistantMessage assistantMessage = new AssistantMessage(content, metadata, toolCalls);
            return new ChatResponse(List.of(new Generation(assistantMessage)));
        } catch (Exception e) {
            log.error("解析 Maas 响应失败, responseBody={}", responseBody, e);
            throw new RuntimeException("解析 Maas 响应失败", e);
        }
    }

    private String extractTextNode(JsonNode contentNode) {
        if (contentNode == null || contentNode.isMissingNode() || contentNode.isNull()) {
            return "";
        }
        if (contentNode.isTextual()) {
            return contentNode.asText();
        }
        if (contentNode.isArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonNode part : contentNode) {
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

    private List<AssistantMessage.ToolCall> extractToolCalls(JsonNode toolCallsNode) {
        if (toolCallsNode == null || !toolCallsNode.isArray()) {
            return List.of();
        }
        List<AssistantMessage.ToolCall> result = new ArrayList<>();
        for (JsonNode node : toolCallsNode) {
            String id = node.path("id").asText("");
            JsonNode function = node.path("function");
            String name = function.path("name").asText("");
            JsonNode argumentsNode = function.path("arguments");
            String arguments;
            if (argumentsNode.isTextual()) {
                arguments = argumentsNode.asText();
            } else if (argumentsNode.isMissingNode() || argumentsNode.isNull()) {
                arguments = "{}";
            } else {
                arguments = argumentsNode.toString();
            }
            result.add(new AssistantMessage.ToolCall(id, "function", name, arguments));
        }
        return result;
    }
}
