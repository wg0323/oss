package com.osplatform.platform.quota.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.osplatform.platform.common.BizException;
import com.osplatform.platform.common.ErrorCode;
import com.osplatform.platform.quota.mapper.QuotaMapper;
import com.osplatform.platform.quota.service.QuotaService;
import com.osplatform.platform.quota.vo.QuotaOverviewVO;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 配额原子性集成测试（真实 MySQL 容器）：并发预占不超卖、转正/释放、直接占用与校准。
 *
 * @author os-platform
 */
@Testcontainers(disabledWithoutDocker = true)
class QuotaServiceImplTest {

    private static final long MIB = 1024L * 1024;

    private static final long APP_ID = 1L;

    private static final long QUOTA_BYTES = 10 * MIB;

    private static final long QUOTA_FILES = 100L;

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.0"))
            .withDatabaseName("os_platform")
            .withUsername("os_test")
            .withPassword("os_test")
            .withInitScript("sql/quota-it-schema.sql");

    private static SqlSessionFactory sessionFactory;

    private static JdbcTemplate jdbcTemplate;

    private SqlSession session;

    private QuotaService quotaService;

    @BeforeAll
    static void initSessionFactory() throws Exception {
        DataSource dataSource = new DriverManagerDataSource(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        jdbcTemplate = new JdbcTemplate(dataSource);
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        MybatisSqlSessionFactoryBean factoryBean = new MybatisSqlSessionFactoryBean();
        factoryBean.setDataSource(dataSource);
        factoryBean.setConfiguration(configuration);
        sessionFactory = factoryBean.getObject();
        sessionFactory.getConfiguration().addMapper(QuotaMapper.class);
    }

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM os_file");
        jdbcTemplate.update("DELETE FROM os_quota_usage");
        jdbcTemplate.update("DELETE FROM os_app");
        jdbcTemplate.update("INSERT INTO os_app (id, app_name, app_key, app_secret_enc, status, "
                        + "quota_bytes, quota_files, max_file_size, allowed_types, multipart_threshold, "
                        + "is_instant_upload_enabled) "
                        + "VALUES (1, 'it-app', 'ak_it', 'v1:x', 1, ?, ?, 107374182400, '[\"image/*\"]', 8388608, 0)",
                QUOTA_BYTES, QUOTA_FILES);
        jdbcTemplate.update("INSERT INTO os_quota_usage (id, app_id, used_bytes, used_files, "
                + "reserved_bytes, reserved_files) VALUES (1, 1, 0, 0, 0, 0)");
        session = sessionFactory.openSession(true);
        quotaService = newService(session.getMapper(QuotaMapper.class));
    }

    @AfterEach
    void tearDown() {
        session.close();
    }

    @Test
    void concurrentReserveNeverOversells() throws Exception {
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                int success = 0;
                for (int attempt = 0; attempt < 20; attempt++) {
                    try {
                        reserveInOwnSession(MIB, 1);
                        success++;
                    } catch (BizException ex) {
                        break;
                    }
                }
                return success;
            }));
        }
        assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
        start.countDown();
        int totalSuccess = 0;
        for (Future<Integer> future : futures) {
            totalSuccess += future.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(totalSuccess).isEqualTo(10);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT used_bytes, used_files, reserved_bytes, reserved_files FROM os_quota_usage WHERE app_id = 1");
        assertThat(((Number) row.get("reserved_bytes")).longValue()).isEqualTo(QUOTA_BYTES);
        assertThat(((Number) row.get("reserved_files")).longValue()).isEqualTo(10L);
        assertThat(((Number) row.get("used_bytes")).longValue()).isZero();
    }

    @Test
    void reserveReportsBytesExceeded() {
        assertThatThrownBy(() -> quotaService.reserve(APP_ID, QUOTA_BYTES + 1, 1))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.QUOTA_BYTES_EXCEEDED);
    }

    @Test
    void reserveReportsFilesExceeded() {
        jdbcTemplate.update("UPDATE os_quota_usage SET used_files = 100 WHERE app_id = 1");

        assertThatThrownBy(() -> quotaService.reserve(APP_ID, 1, 1))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.QUOTA_FILES_EXCEEDED);
    }

    @Test
    void convertReservedMovesReserveToUsed() {
        quotaService.reserve(APP_ID, 2 * MIB, 2);

        quotaService.convertReserved(APP_ID, MIB, 1);

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT used_bytes, used_files, reserved_bytes, reserved_files FROM os_quota_usage WHERE app_id = 1");
        assertThat(((Number) row.get("used_bytes")).longValue()).isEqualTo(MIB);
        assertThat(((Number) row.get("used_files")).longValue()).isEqualTo(1L);
        assertThat(((Number) row.get("reserved_bytes")).longValue()).isEqualTo(MIB);
        assertThat(((Number) row.get("reserved_files")).longValue()).isEqualTo(1L);
    }

    @Test
    void releaseReservedFreesReserve() {
        quotaService.reserve(APP_ID, 2 * MIB, 2);

        quotaService.releaseReserved(APP_ID, 2 * MIB, 2);

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT reserved_bytes, reserved_files FROM os_quota_usage WHERE app_id = 1");
        assertThat(((Number) row.get("reserved_bytes")).longValue()).isZero();
        assertThat(((Number) row.get("reserved_files")).longValue()).isZero();
    }

    @Test
    void occupyDirectRejectsWhenExceeded() {
        quotaService.occupyDirect(APP_ID, 4 * MIB, 1);

        assertThatThrownBy(() -> quotaService.occupyDirect(APP_ID, 7 * MIB, 1))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.QUOTA_BYTES_EXCEEDED);

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT used_bytes, used_files FROM os_quota_usage WHERE app_id = 1");
        assertThat(((Number) row.get("used_bytes")).longValue()).isEqualTo(4 * MIB);
        assertThat(((Number) row.get("used_files")).longValue()).isEqualTo(1L);
    }

    @Test
    void recalibrateRecomputesUsedFromAvailableFiles() {
        jdbcTemplate.update("UPDATE os_quota_usage SET used_bytes = 1, used_files = 9 WHERE app_id = 1");
        insertFile(101L, "file-a", 3 * MIB, 4);
        insertFile(102L, "file-b", 5 * MIB, 4);
        insertFile(103L, "file-c", 7 * MIB, 1);

        quotaService.recalibrate(APP_ID);

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT used_bytes, used_files, reserved_bytes, reserved_files, calibrated_at "
                        + "FROM os_quota_usage WHERE app_id = 1");
        assertThat(((Number) row.get("used_bytes")).longValue()).isEqualTo(8 * MIB);
        assertThat(((Number) row.get("used_files")).longValue()).isEqualTo(2L);
        assertThat(((Number) row.get("reserved_bytes")).longValue()).isEqualTo(7 * MIB);
        assertThat(((Number) row.get("reserved_files")).longValue()).isEqualTo(1L);
        assertThat(row.get("calibrated_at")).isNotNull();
    }

    @Test
    void overviewReturnsAppWithUsageAndQuota() {
        quotaService.occupyDirect(APP_ID, MIB, 1);

        List<QuotaOverviewVO> rows = quotaService.overview();

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getAppId()).isEqualTo(APP_ID);
        assertThat(rows.get(0).getAppName()).isEqualTo("it-app");
        assertThat(rows.get(0).getQuotaBytes()).isEqualTo(QUOTA_BYTES);
        assertThat(rows.get(0).getUsedBytes()).isEqualTo(MIB);
        assertThat(rows.get(0).getUsedFiles()).isEqualTo(1L);
    }

    private void reserveInOwnSession(long bytes, long files) {
        try (SqlSession own = sessionFactory.openSession(true)) {
            newService(own.getMapper(QuotaMapper.class)).reserve(APP_ID, bytes, files);
        }
    }

    private QuotaServiceImpl newService(QuotaMapper mapper) {
        QuotaServiceImpl service = new QuotaServiceImpl();
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
        return service;
    }

    private void insertFile(long id, String fileId, long size, int status) {
        jdbcTemplate.update("INSERT INTO os_file (id, file_id, app_id, object_key, file_name, "
                        + "content_type, size, status) VALUES (?, ?, 1, ?, 'f.bin', 'image/png', ?, ?)",
                id, fileId, "1/" + fileId.substring(0, 2) + "/" + fileId, size, status);
    }
}
