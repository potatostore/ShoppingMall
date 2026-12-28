package com.shopping_mall_api.draftprobe;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// [임시] 초안 마이그레이션이 H2(MySQL 모드)에서도 실행되는지 확인. 머지하지 않음
class DraftMigrationH2Test {
    @Test
    void draftMigrationsRunOnH2(){
        Flyway flyway = Flyway.configure()
                .dataSource("jdbc:h2:mem:draft_db;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "")
                .locations("classpath:db/migration", "filesystem:../../.github/schema-dryrun/migration")
                .load();

        assertThat(flyway.migrate().success).isTrue();
    }
}
