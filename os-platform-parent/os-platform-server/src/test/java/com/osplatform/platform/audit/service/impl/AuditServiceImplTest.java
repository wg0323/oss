package com.osplatform.platform.audit.service.impl;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.osplatform.platform.audit.dto.AuditQueryDTO;
import com.osplatform.platform.audit.mapper.AuditMapper;
import com.osplatform.platform.audit.vo.AuditLogVO;
import com.osplatform.platform.common.PageResult;
import com.osplatform.platform.framework.config.OsProperties;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import javax.sql.DataSource;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 审计查询与超期清理集成测试（真实 MySQL）：筛选、分页、按文件查最近、按保留期删除。
 *
 * @author os-platform
 */
@Testcontainers(disabledWithoutDocker = true)
class AuditServiceImplTest {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.0"))
            .withDatabaseName("os_platform")
            .withUsername("os_test")
            .withPassword("os_test")
            .withInitScript("sql/quota-it-schema.sql");

    private static SqlSessionFactory sessionFactory;

    private static JdbcTemplate jdbcTemplate;

    private SqlSession session;

    private AuditServiceImpl auditService;

    @BeforeAll
    static void initSessionFactory() throws Exception {
        DataSource dataSource = new DriverManagerDataSource(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        jdbcTemplate = new JdbcTemplate(dataSource);
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        configuration.addInterceptor(interceptor);
        MybatisSqlSessionFactoryBean factoryBean = new MybatisSqlSessionFactoryBean();
        factoryBean.setDataSource(dataSource);
        factoryBean.setConfiguration(configuration);
        sessionFactory = factoryBean.getObject();
        sessionFactory.getConfiguration().addMapper(AuditMapper.class);
    }

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM os_audit_log");
        session = sessionFactory.openSession(true);
        auditService = new AuditServiceImpl(() -> null, new OsProperties());
        ReflectionTestUtils.setField(auditService, "baseMapper", session.getMapper(AuditMapper.class));
    }

    @AfterEach
    void tearDown() {
        session.close();
    }

    @Test
    void pageFiltersByAppAndOrdersByTimeDesc() {
        insertLog(1L, 1L, "f-1", "CONFIRM", LocalDateTime.of(2026, 12, 1, 10, 0));
        insertLog(2L, 1L, "f-1", "DOWNLOAD_URL", LocalDateTime.of(2026, 12, 1, 11, 0));
        insertLog(3L, 2L, "f-2", "CONFIRM", LocalDateTime.of(2026, 12, 1, 12, 0));
        AuditQueryDTO query = new AuditQueryDTO();
        query.setAppId(1L);

        PageResult<AuditLogVO> result = auditService.page(query);

        assertThat(result.getTotal()).isEqualTo(2);
        assertThat(result.getList()).extracting(AuditLogVO::getAction)
                .containsExactly("DOWNLOAD_URL", "CONFIRM");
    }

    @Test
    void pageAppliesPagination() {
        for (long id = 1; id <= 3; id++) {
            insertLog(id, 1L, "f-1", "CONFIRM", LocalDateTime.of(2026, 12, 1, 10, (int) id));
        }
        AuditQueryDTO query = new AuditQueryDTO();
        query.setPageNo(1);
        query.setPageSize(2);

        PageResult<AuditLogVO> result = auditService.page(query);

        assertThat(result.getTotal()).isEqualTo(3);
        assertThat(result.getList()).hasSize(2);
        assertThat(result.getPageNo()).isEqualTo(1);
        assertThat(result.getPageSize()).isEqualTo(2);
    }

    @Test
    void listRecentByFileIdLimitsAndOrdersByTimeDesc() {
        insertLog(1L, 1L, "f-9", "PRESIGN_UPLOAD", LocalDateTime.of(2026, 12, 1, 9, 0));
        insertLog(2L, 1L, "f-9", "CONFIRM", LocalDateTime.of(2026, 12, 1, 10, 0));
        insertLog(3L, 1L, "f-9", "DOWNLOAD_URL", LocalDateTime.of(2026, 12, 1, 11, 0));

        List<AuditLogVO> audits = auditService.listRecentByFileId("f-9", 2);

        assertThat(audits).extracting(AuditLogVO::getAction)
                .containsExactly("DOWNLOAD_URL", "CONFIRM");
    }

    @Test
    void purgeExpiredDeletesOnlyRecordsBeyondRetention() {
        insertLog(1L, 1L, "f-1", "CONFIRM", LocalDateTime.now().minusDays(200));
        insertLog(2L, 1L, "f-1", "CONFIRM", LocalDateTime.now().minusDays(10));

        int deleted = auditService.purgeExpired();

        assertThat(deleted).isEqualTo(1);
        Integer remaining = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM os_audit_log", Integer.class);
        assertThat(remaining).isEqualTo(1);
    }

    private void insertLog(long id, long appId, String fileId, String action, LocalDateTime createTime) {
        jdbcTemplate.update("INSERT INTO os_audit_log (id, app_id, file_id, action, source_ip, result, "
                        + "cost_ms, create_time) VALUES (?, ?, ?, ?, '10.0.0.1', 1, 0, ?)",
                id, appId, fileId, action, Timestamp.valueOf(createTime));
    }
}
