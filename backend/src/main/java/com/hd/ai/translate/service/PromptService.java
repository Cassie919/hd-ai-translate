package com.hd.ai.translate.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * 本地提示词模板加载服务：从 classpath:prompts/{key}.txt 读取模板并替换占位符。
 */
@Slf4j
@Service
public class PromptService {

    public String renderPrompt(String key, Map<String, Object> params) {
        if (key == null || !key.matches("[a-zA-Z0-9_-]+")) {
            throw new IllegalArgumentException("非法的提示词模板 key: " + key);
        }
        ClassPathResource resource = new ClassPathResource("prompts/" + key + ".txt");
        String template;
        try (var in = resource.getInputStream()) {
            template = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            log.error("读取提示词模板失败: {}", key, e);
            throw new RuntimeException("读取提示词模板失败: " + key, e);
        }
        String result = template;
        if (params != null) {
            for (Map.Entry<String, Object> entry : params.entrySet()) {
                result = result.replace("{" + entry.getKey() + "}", String.valueOf(entry.getValue()));
            }
        }
        return result;
    }
}
