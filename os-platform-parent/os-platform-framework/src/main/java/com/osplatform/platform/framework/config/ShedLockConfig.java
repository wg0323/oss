package com.osplatform.platform.framework.config;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

import javax.sql.DataSource;

/**
 * ShedLock 配置：JDBC provider，保证双实例任务单实例执行。
 *
 * <p>使用应用时钟而非数据库时间（usingDbTime）：数据库时间需自动识别数据库产品，
 * 识别失败时任务直接报 UnsupportedOperationException（双实例联调实测）；改由应用时钟后
 * 仅依赖 ANSI SQL，各实例需 NTP 同步（详细设计 §7 坑点 11 已列为运维项）。</p>
 *
 * @author os-platform
 */
@Configuration
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "PT10M", defaultLockAtLeastFor = "PT30S")
public class ShedLockConfig {

    @Bean
    public LockProvider lockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(dataSource))
                .build());
    }
}
