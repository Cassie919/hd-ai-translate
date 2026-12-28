package com.hd.ai.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * AI 模型连通性测试响应。
 * <p>
 * 使用当前用户真实生效的 api-key / model 发起一次极简对话，
 * 用于快速验证模型是否可用。api-key 不回显。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiConfigTestResponse {

    /**
     * 本次测试实际使用的 model。
     */
    private String model;

    /**
     * 配置来源：USER（个人配置）/ GLOBAL（全局默认）。
     */
    private String source;

    /**
     * 调用是否成功。
     */
    private boolean success;

    /**
     * 模型返回内容（截断）；失败时为异常简要信息。
     */
    private String message;

    /**
     * 调用耗时（毫秒）。
     */
    private long elapsedMs;
}
