package com.hd.ai.tools;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hd.ai.common.interceptor.UserContext;
import com.hd.ai.maiMemo.service.MaiMemoService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 推送墨墨背单词工具：支持仅推送单词，或连同例句/译文一起推送。
 * <p>适用于：用户要求把生词推送到墨墨背单词云词本。
 * 前置条件：用户必须已在系统中上传过墨墨 API Token（通过 set-token 接口），否则会提示先设置 Token。
 * userId 取自 {@code UserContext}（由请求拦截器在同一 HTTP 线程中设置）。
 */
@Slf4j
@Component
public class MaiMemoTool {

    private final MaiMemoService maiMemoService;
    private final ObjectMapper objectMapper;

    public MaiMemoTool(MaiMemoService maiMemoService, ObjectMapper objectMapper) {
        this.maiMemoService = maiMemoService;
        this.objectMapper = objectMapper;
    }

    @Tool(description = "将生词推送到墨墨背单词云词本（仅添加单词，不含例句/译文）。" +
            "适用于：用户要求把单词加入墨墨记忆、生词本。" +
            "需要用户已上传墨墨 Token，若提示未设置 Token 请引导用户先到设置页上传。" +
            "参数 wordsText 为单词列表，可用逗号或换行分隔，例如 \"abandon, ability, abandon\"。", returnDirect = false)
    public String pushMaiMemo(
            @ToolParam(description = "要推送的单词列表，逗号或换行分隔，例如 \"abandon, ability, abandon\"") String wordsText) {
        try {
            List<String> words = parseWords(wordsText);
            if (words.isEmpty()) {
                throw new RuntimeException("未解析到任何有效的单词");
            }
            var result = maiMemoService.addWords(
                    com.hd.ai.common.interceptor.UserContext.getUserId(),
                    words
            );
            return "已推送 " + words.size() + " 个单词到墨墨（新增：" + result.get("uniqueWords")
                    + "，重复跳过：" + result.get("duplicateWords") + "）";
        } catch (Exception e) {
            log.error("推送墨墨失败", e);
            throw new RuntimeException("推送墨墨失败: " + e.getMessage());
        }
    }

    @Tool(description = "将单词连同例句及其中文译文一起推送到墨墨背单词：先把单词加入生词本（云词本），" +
            "再为每个单词添加例句。适用于：用户要求把生词及例句/译文一起加入墨墨。" +
            "需要用户已上传墨墨 Token，若提示未设置 Token 请引导用户先到设置页上传。" +
            "参数 itemsJson 为 JSON 数组字符串，每个元素包含 word（单词）、sentence（例句）、translation（中文译文）。", returnDirect = false)
    public String pushMaiMemoWithSentences(
            @ToolParam(description = "JSON 数组字符串，每个元素含 word/sentence/translation，" +
                    "例如 [{\"word\":\"abandon\",\"sentence\":\"He abandoned the plan.\",\"translation\":\"他放弃了计划。\"}]")
            String itemsJson) {
        try {
            List<Map<String, String>> items = objectMapper.readValue(
                    itemsJson, new TypeReference<List<Map<String, String>>>() {});
            if (items == null || items.isEmpty()) {
                throw new RuntimeException("未解析到任何有效的单词条目");
            }
            for (Map<String, String> item : items) {
                if (item == null || item.get("word") == null || item.get("word").isBlank()) {
                    throw new RuntimeException("每个条目必须包含非空的 word 字段");
                }
            }
            var result = maiMemoService.pushToMaiMemo(UserContext.getUserId(), items);
            @SuppressWarnings("unchecked")
            Map<String, Object> addWordsResult = (Map<String, Object>) result.get("addWordsResult");
            @SuppressWarnings("unchecked")
            Map<String, Object> sentenceSummary = (Map<String, Object>) result.get("sentenceSummary");
            return "已推送到墨墨：加词结果=" + addWordsResult
                    + "；例句 总数=" + sentenceSummary.get("total")
                    + "，成功=" + sentenceSummary.get("success")
                    + "，失败=" + sentenceSummary.get("fail");
        } catch (Exception e) {
            log.error("推送墨墨(含例句)失败", e);
            throw new RuntimeException("推送墨墨(含例句)失败: " + e.getMessage());
        }
    }

    /**
     * 解析逗号/换行分隔的单词文本为去重后的单词列表。
     */
    private List<String> parseWords(String wordsText) {
        List<String> words = new ArrayList<>();
        if (wordsText == null || wordsText.isBlank()) {
            return words;
        }
        for (String raw : wordsText.split("[,\\n\\r]")) {
            String w = raw.trim();
            if (!w.isEmpty() && !words.contains(w)) {
                words.add(w);
            }
        }
        return words;
    }

}
