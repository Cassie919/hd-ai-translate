package com.hd.ai.translate.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TranslateRequest {
    /** 图片或 PDF 的 data URI，如 data:application/pdf;base64,... 或 data:image/png;base64,... */
    private String fileData;
}
