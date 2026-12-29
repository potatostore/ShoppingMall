package com.shopping_mall_api.repository;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;

// 실제 MySQL 8.0에 Flyway 마이그레이션을 적용하고 ddl-auto=validate로 애플리케이션이 기동되는지 검증
// FlywaySchemaValidationTest(H2)로는 MySQL의 타입·문법 차이를 알 수 없음
// SCHEMA_CHECK_DB_URL이 없으면 건너뜀 → 빈 MySQL을 띄우는 .github/workflows/mysql-schema.yml에서 실행
@EnabledIfEnvironmentVariable(named = "SCHEMA_CHECK_DB_URL", matches = ".+")
@SpringBootTest(properties = {
        "spring.datasource.url=${SCHEMA_CHECK_DB_URL}",
        "spring.datasource.username=${SCHEMA_CHECK_DB_USERNAME}",
        "spring.datasource.password=${SCHEMA_CHECK_DB_PASSWORD}",
        "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
class MySqlSchemaValidationTest {
    @Autowired private Flyway flyway;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    void flywaySchemaOnMySqlMatchesJpaEntities() throws Exception{
        assertThat(TimeZone.getDefault().getID()).isEqualTo("UTC");
        assertThat(jdbcTemplate.queryForObject("select version()", String.class)).startsWith("8.0.");
        assertThat(flyway.info().applied()).isNotEmpty();
        assertThat(flyway.info().pending()).isEmpty();

        String rawUrl = System.getenv("SCHEMA_CHECK_DB_URL");
        String utcUrl = rawUrl.contains("serverTimezone=")
                ? rawUrl.replaceAll("serverTimezone=[^&]+", "connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true")
                : rawUrl + (rawUrl.contains("?") ? "&" : "?") + "connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true";
        try (Connection conn = DriverManager.getConnection(
                utcUrl,
                System.getenv("SCHEMA_CHECK_DB_USERNAME"),
                System.getenv("SCHEMA_CHECK_DB_PASSWORD"));
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT @@session.time_zone, ABS(TIMESTAMPDIFF(SECOND, UTC_TIMESTAMP(), NOW()))")) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getString(1)).isIn("+00:00", "UTC");
            assertThat(rs.getLong(2)).isLessThanOrEqualTo(1L);
        }
    }
}
