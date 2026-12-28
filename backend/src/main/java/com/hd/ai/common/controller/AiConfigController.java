package com.hd.ai.common.controller;

import com.hd.ai.common.dto.AiConfigRequest;
import com.hd.ai.common.dto.AiConfigResponse;
import com.hd.ai.common.dto.AiConfigTestResponse;
import com.hd.ai.common.interceptor.UserContext;
import com.hd.ai.common.service.AiConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
@Tag(name = "AI 配置接口", description = "查询、保存、删除当前用户的个人 AI 模型与 api-key 配置")
public class AiConfigController {

    private final AiConfigService aiConfigService;

    @Operation(summary = "查询 AI 配置", description = "返回当前用户生效的配置（个人优先，否则全局），api-key 脱敏")
    @GetMapping("/ai-config")
    public ResponseEntity<AiConfigResponse> getConfig() {
        try {
            String userId = UserContext.getUserId();
            return ResponseEntity.ok(aiConfigService.getConfig(userId));
        } catch (Exception e) {
            log.error("getConfig error: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @Operation(summary = "测试当前 AI 模型", description = "用当前生效的 api-key/model 发一条测试消息，验证模型是否可用")
    @GetMapping("/ai-config/test")
    public ResponseEntity<AiConfigTestResponse> testConfig() {
        try {
            String userId = UserContext.getUserId();
            return ResponseEntity.ok(aiConfigService.testModel(userId));
        } catch (Exception e) {
            log.error("testConfig error: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @Operation(summary = "保存 AI 配置", description = "保存当前用户的个人 api-key 与 model，空字段表示保持不变")
    @PutMapping("/ai-config")
    public ResponseEntity<Map<String, Object>> saveConfig(@RequestBody AiConfigRequest request) {
        try {
            String userId = UserContext.getUserId();
            aiConfigService.saveConfig(userId, request.getApiKey(), request.getModel());
            return ResponseEntity.ok(Map.of("success", true, "message", "配置已保存"));
        } catch (Exception e) {
            log.error("saveConfig error: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError()
                    .body(Map.of("success", false, "message", e.getMessage()));
        }
    }

    @Operation(summary = "删除 AI 配置", description = "删除当前用户的个人配置，回落到全局默认")
    @DeleteMapping("/ai-config")
    public ResponseEntity<Map<String, Object>> deleteConfig() {
        try {
            String userId = UserContext.getUserId();
            aiConfigService.deleteConfig(userId);
            return ResponseEntity.ok(Map.of("success", true, "message", "已恢复默认配置"));
        } catch (Exception e) {
            log.error("deleteConfig error: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError()
                    .body(Map.of("success", false, "message", e.getMessage()));
        }
    }
}
