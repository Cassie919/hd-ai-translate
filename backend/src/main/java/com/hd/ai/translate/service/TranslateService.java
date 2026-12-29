package com.hd.ai.translate.service;

import com.hd.ai.common.interceptor.UserContext;
import com.hd.ai.common.service.MaasChatService;
import com.hd.ai.translate.dto.TranslateItem;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 翻译服务：把文本或图片/PDF 文件交给多模态大模型，输出结构由提示词约束。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TranslateService {

    private final MaasChatService maasChatService;
    private final PromptService promptService;

    /**
     * 翻译图片或 PDF 文件（data URI）。
     */
    public List<TranslateItem> translateFile(String fileData) {
        if (fileData == null || fileData.isBlank()) {
            return new ArrayList<>();
        }
        String prompt = promptService.renderPrompt("translate", Map.of("content", ""));
        Map<String, Object> mediaPart = fileData.contains("application/pdf")
                ? MaasChatService.pdfFilePart(fileData)
                : MaasChatService.imagePart(fileData);
        return ask(List.of(MaasChatService.textPart(prompt), mediaPart));
    }

    /**
     * 翻译纯文本。
     */
    public List<TranslateItem> translateText(String content) {
        if (content == null || content.isBlank()) {
            return new ArrayList<>();
        }
        String prompt = promptService.renderPrompt("translate", Map.of("content", content));
        return ask(List.of(MaasChatService.textPart(prompt)));
    }

    /**
     * 词形还原：把单词列表还原为原型，顺序与输入一致。
     */
    public List<String> lemmatizeWords(List<String> words) {
        if (words == null || words.isEmpty()) {
            return new ArrayList<>();
        }
        String prompt = promptService.renderPrompt("lemmatize", Map.of("words", String.join(", ", words)));
        List<String> result = maasChatService.call(
                UserContext.getUserId(),
                List.of(MaasChatService.textPart(prompt)),
                new ParameterizedTypeReference<List<String>>() {});
        return result != null ? result : new ArrayList<>();
    }

    private List<TranslateItem> ask(List<Map<String, Object>> contentParts) {
        log.info("翻译请求开始, parts={}", contentParts.size());
        List<TranslateItem> result = maasChatService.call(
                UserContext.getUserId(), contentParts,
                new ParameterizedTypeReference<List<TranslateItem>>() {});
        log.info("翻译请求完成, items={}", result == null ? 0 : result.size());
        return result != null ? result : new ArrayList<>();
    }
}
