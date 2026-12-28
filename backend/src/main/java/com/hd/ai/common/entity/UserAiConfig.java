package com.hd.ai.common.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 用户个人 AI 配置实体。
 * <p>
 * 每个用户（按 {@code user.id} 唯一）可配置专属的 api-key 与 model，
 * 仅对该用户生效；未配置时回落到全局默认配置 {@link AiGlobalConfig}。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "user_ai_config", uniqueConstraints = {
        @UniqueConstraint(name = "uk_user_ai_config_user", columnNames = "user_id")
})
public class UserAiConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "api_key", length = 200)
    private String apiKey;

    @Column(name = "model", length = 100)
    private String model;

    @Column(name = "create_time")
    private LocalDateTime createTime;

    @Column(name = "update_time")
    private LocalDateTime updateTime;

    @PrePersist
    protected void onCreate() {
        createTime = LocalDateTime.now();
        updateTime = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updateTime = LocalDateTime.now();
    }
}
