package com.hd.ai.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * AI 配置查询响应。
 * <p>
 * apiKey 为脱敏后的值（如 sk-28****），避免明文回显。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiConfigResponse {

    /**
     * 生效的 api-key（脱敏）。
     */
    private String apiKey;

    /**
     * 生效的 model。
     */
    private String model;

    /**
     * 配置来源：USER（个人配置）/ GLOBAL（全局默认）。
     */
    private String source;

    /**
     * 是否已设置个人配置。
     */
    private boolean personal;
}
