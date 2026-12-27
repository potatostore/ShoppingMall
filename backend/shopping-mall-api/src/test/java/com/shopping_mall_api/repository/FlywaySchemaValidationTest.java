package com.shopping_mall_api.repository;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import static org.assertj.core.api.Assertions.assertThat;

// Flyway V1__init.sql 마이그레이션으로 생성된 스키마가 Hibernate ddl-auto=validate를 100% 통과하는지 검증
@DataJpaTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.url=jdbc:h2:mem:flyway_validate_db;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class FlywaySchemaValidationTest {
    @Autowired private Flyway flyway;

    @Test
    void flywayMigrationMatchesJpaEntities(){
        assertThat(flyway.info().applied()).isNotEmpty();
    }
}
