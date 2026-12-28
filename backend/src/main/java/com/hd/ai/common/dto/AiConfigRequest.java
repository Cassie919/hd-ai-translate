package com.hd.ai.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * AI 配置保存请求。
 * <p>
 * apiKey 为空时表示「不修改现有 key」；model 为空时表示「不修改现有 model」。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AiConfigRequest {
    private String apiKey;
    private String model;
}
