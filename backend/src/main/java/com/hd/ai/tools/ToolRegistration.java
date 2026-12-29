package com.hd.ai.tools;

import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Arrays;

/**
 * 集中注册所有 AI Tool 工具类
 */
@Configuration
public class ToolRegistration {

    @Bean
    public ToolCallback[] allTools(TranslationTool translationTool,
                                   MaiMemoTool maiMemoTool) {
        ToolCallback[] callbacks = ToolCallbacks.from(
                translationTool,
                maiMemoTool
        );
        return Arrays.stream(callbacks)
                .map(LoggingToolCallback::new)
                .toArray(ToolCallback[]::new);
    }

    @Bean
    public ToolCallback[] enSkillTools(TranslationTool translationTool,
                                   MaiMemoTool maiMemoTool) {
        ToolCallback[] callbacks = ToolCallbacks.from(
                translationTool,
                maiMemoTool
        );
        return Arrays.stream(callbacks)
                .map(LoggingToolCallback::new)
                .toArray(ToolCallback[]::new);
    }
}
