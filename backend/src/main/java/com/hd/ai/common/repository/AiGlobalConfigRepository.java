package com.hd.ai.common.repository;

import com.hd.ai.common.entity.AiGlobalConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface AiGlobalConfigRepository extends JpaRepository<AiGlobalConfig, Long> {

    /**
     * 全局默认配置约定使用固定 id = 1 的单行数据。
     */
    default Optional<AiGlobalConfig> findDefaultConfig() {
        return findById(1L);
    }
}
