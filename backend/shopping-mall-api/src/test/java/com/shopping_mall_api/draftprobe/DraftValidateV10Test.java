package com.shopping_mall_api.draftprobe;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

// [임시] MySQL: 추가 단계(V10)까지 적용해도 지금 main 엔티티가 validate 를 통과하는지
@EnabledIfEnvironmentVariable(named = "DRAFT_V10_URL", matches = ".+")
@SpringBootTest(properties = {
        "spring.datasource.url=${DRAFT_V10_URL}",
        "spring.datasource.username=root",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
        "spring.flyway.enabled=true",
        "spring.flyway.locations=classpath:db/migration,filesystem:../../.github/schema-dryrun/migration",
        "spring.flyway.target=10",
        "spring.jpa.hibernate.ddl-auto=validate"
})
class DraftValidateV10Test {
    @Autowired private Flyway flyway;

    @Test
    void v10SchemaMatchesCurrentEntities(){
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("10");
    }
}
