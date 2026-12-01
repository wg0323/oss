package com.osplatform.platform.file.mapper;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.osplatform.platform.file.entity.OsObject;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import javax.sql.DataSource;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 物理回收查询集成测试（真实 MySQL）：仅回收全部引用都已软删满保留期的对象。
 *
 * @author os-platform
 */
@Testcontainers(disabledWithoutDocker = true)
class ObjectMapperTest {

    private static final int RETENTION_DAYS = 7;

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.0"))
            .withDatabaseName("os_platform")
            .withUsername("os_test")
            .withPassword("os_test")
            .withInitScript("sql/quota-it-schema.sql");

    private static SqlSessionFactory sessionFactory;

    private static JdbcTemplate jdbcTemplate;

    private SqlSession session;

    private ObjectMapper objectMapper;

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
        sessionFactory.getConfiguration().addMapper(ObjectMapper.class);
    }

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM os_file");
        jdbcTemplate.update("DELETE FROM os_object");
        session = sessionFactory.openSession(true);
        objectMapper = session.getMapper(ObjectMapper.class);
    }

    @AfterEach
    void tearDown() {
        session.close();
    }

    @Test
    void findsObjectWhenAllReferencesDeletedPastRetention() {
        insertObject(1L, "1/aa/f1", 0, 1);
        insertFile(11L, "f-1", "1/aa/f1", 5, LocalDateTime.now().minusDays(RETENTION_DAYS + 1));

        List<OsObject> found = objectMapper.findReclaimable(cutoff(), 200);

        assertThat(found).extracting(OsObject::getObjectKey).containsExactly("1/aa/f1");
    }

    @Test
    void findsObjectWithoutAnyReference() {
        insertObject(1L, "1/aa/orphan", 0, 1);

        List<OsObject> found = objectMapper.findReclaimable(cutoff(), 200);

        assertThat(found).extracting(OsObject::getObjectKey).containsExactly("1/aa/orphan");
    }

    @Test
    void skipsObjectReferencedByAvailableFile() {
        insertObject(1L, "1/aa/f1", 0, 1);
        insertFile(11L, "f-1", "1/aa/f1", 4, null);

        assertThat(objectMapper.findReclaimable(cutoff(), 200)).isEmpty();
    }

    @Test
    void skipsObjectWhoseDeletionIsWithinRetention() {
        insertObject(1L, "1/aa/f1", 0, 1);
        insertFile(11L, "f-1", "1/aa/f1", 5, LocalDateTime.now().minusDays(1));

        assertThat(objectMapper.findReclaimable(cutoff(), 200)).isEmpty();
    }

    @Test
    void skipsObjectWithPositiveRefCount() {
        insertObject(1L, "1/aa/f1", 1, 1);
        insertFile(11L, "f-1", "1/aa/f1", 5, LocalDateTime.now().minusDays(RETENTION_DAYS + 1));

        assertThat(objectMapper.findReclaimable(cutoff(), 200)).isEmpty();
    }

    @Test
    void skipsReclaimedObject() {
        insertObject(1L, "1/aa/f1", 0, 2);

        assertThat(objectMapper.findReclaimable(cutoff(), 200)).isEmpty();
    }

    private LocalDateTime cutoff() {
        return LocalDateTime.now().minusDays(RETENTION_DAYS);
    }

    private void insertObject(long id, String objectKey, int refCount, int status) {
        jdbcTemplate.update("INSERT INTO os_object (id, object_key, bucket, size, ref_count, status) "
                + "VALUES (?, ?, 'os-platform', 100, ?, ?)", id, objectKey, refCount, status);
    }

    private void insertFile(long id, String fileId, String objectKey, int status, LocalDateTime deleteTime) {
        jdbcTemplate.update("INSERT INTO os_file (id, file_id, app_id, object_key, file_name, content_type, "
                + "size, status, delete_time) VALUES (?, ?, 1, ?, 'f.bin', 'image/png', 100, ?, ?)",
                id, fileId, objectKey, status, deleteTime);
    }
}
