package com.hd.ai.translate.controller;

import com.hd.ai.common.interceptor.UserContext;
import com.hd.ai.translate.dto.LemmatizeRequest;
import com.hd.ai.translate.dto.TranslateItem;
import com.hd.ai.translate.dto.TranslateRequest;
import com.hd.ai.translate.dto.TranslateTextRequest;
import com.hd.ai.translate.service.TranslateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Slf4j
@CrossOrigin(origins = "*")
@Tag(name = "翻译接口", description = "提供多模态文档/文本翻译与词性还原")
public class TranslateController {

    private final TranslateService translateService;

    @Operation(summary = "翻译图片或PDF", description = "通过多模态大模型识别并翻译图片/PDF中的中文内容为英文")
    @PostMapping("/translate")
    public ResponseEntity<List<TranslateItem>> translateFile(
            @Parameter(description = "翻译请求参数（fileData 为 data URI）") @RequestBody TranslateRequest request) {
        if (request.getFileData() == null || request.getFileData().isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        try {
            return ResponseEntity.ok(translateService.translateFile(request.getFileData()));
        } catch (Exception e) {
            log.error("翻译文件失败", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @Operation(summary = "翻译文本内容", description = "将用户传入的中文文本翻译为英文，无需会话")
    @PostMapping("/translate/text")
    public ResponseEntity<List<TranslateItem>> translateText(
            @Parameter(description = "待翻译的文本内容") @RequestBody TranslateTextRequest request) {
        if (request.getContent() == null || request.getContent().isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        try {
            return ResponseEntity.ok(translateService.translateText(request.getContent()));
        } catch (Exception e) {
            log.error("翻译文本失败", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @Operation(summary = "单词词性还原", description = "将单词列表还原为原型，输出顺序与输入一致")
    @PostMapping("/word/lemmatize")
    public ResponseEntity<Map<String, Object>> lemmatizeWords(
            @Parameter(description = "words: 待还原的单词列表") @RequestBody LemmatizeRequest request) {
        if (request.getWords() == null || request.getWords().isEmpty()) {
            return ResponseEntity.badRequest().build();
        }
        try {
            List<String> lemmas = translateService.lemmatizeWords(request.getWords());
            return ResponseEntity.ok(Map.of("lemmas", lemmas));
        } catch (Exception e) {
            log.error("词性还原失败: words={}", request.getWords(), e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @Operation(summary = "获取当前用户信息", description = "返回后端自动分配的用户标识")
    @GetMapping("/user/info")
    public ResponseEntity<Map<String, String>> getUserInfo() {
        String userId = UserContext.getUserId();
        return ResponseEntity.ok(Map.of("userId", userId != null ? userId : ""));
    }
}
