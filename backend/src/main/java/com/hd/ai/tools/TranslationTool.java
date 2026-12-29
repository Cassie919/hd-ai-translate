package com.hd.ai.tools;

import com.hd.ai.translate.dto.TranslateItem;
import com.hd.ai.translate.dto.TranslateRequest;
import com.hd.ai.translate.service.TranslateService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Component
public class TranslationTool {

    private final TranslateService translateService;

    public TranslationTool(TranslateService translateService) {
        this.translateService = translateService;
    }

    /**
     * 翻译任意文本内容，无需会话（无状态、不落 Redis）。
     */
    @Tool(description = "Translate arbitrary Chinese text content into English, paragraph by paragraph. Use this for one-off translation without a session. Input is plain text; output is the translated text.", returnDirect = false)
    public String translateText(
            @ToolParam(description = "Chinese text content to translate") String content) {
        List<TranslateItem> items = translateService.translateText(content);
        if (items == null || items.isEmpty()) {
            return "";
        }
        return items.stream()
                .map(TranslateItem::getEn)
                .collect(Collectors.joining("\n"));
    }

    /**
     * 翻译任意中文文本内容，返回中英文逐段对照（英文译文在中文原文下方），无需会话。
     */
    @Tool(description = "Translate arbitrary Chinese text content into English and return a side-by-side paragraph comparison: the original Chinese text on top and its English translation directly below it. Use this for one-off translation without a session. Input is plain text.", returnDirect = false)
    public String translateWithComparison(
            @ToolParam(description = "Chinese text content to translate") String content) {
        List<TranslateItem> items = translateService.translateText(content);
        if (items == null || items.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            TranslateItem item = items.get(i);
            if (i > 0) {
                sb.append("\n\n");
            }
            sb.append(item.getCn() == null ? "" : item.getCn());
            sb.append("\n");
            sb.append(item.getEn() == null ? "" : item.getEn());
        }
        return sb.toString();
    }


}
