package com.hd.ai.vocabPrediction.app;

import com.hd.ai.common.interceptor.UserContext;
import com.hd.ai.common.service.DynamicAiModelService;
import com.hd.ai.vocabPrediction.dto.VocabWord;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Slf4j
public class VocabPredictionAI {

    private final DynamicAiModelService dynamicAiModelService;

    public VocabPredictionAI(DynamicAiModelService dynamicAiModelService) {
        this.dynamicAiModelService = dynamicAiModelService;
    }

    public List<VocabWord> ask(String message) {
        log.info("开始生词预测请求");
        ChatClient chatClient = dynamicAiModelService.resolveChatClient(UserContext.getUserId());
        List<VocabWord> result = chatClient
                .prompt()
                .user(message)
                .call()
                .entity(new ParameterizedTypeReference<List<VocabWord>>() {});
        log.info("生词预测请求完成，返回 {} 条结果", result != null ? result.size() : 0);
        return result;
    }

}
