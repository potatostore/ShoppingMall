package com.shopping_mall_api.draftprobe;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

// [임시] MySQL: V1~V3 뒤 지금 엔티티 + 배송지 매핑이 validate 를 통과하는지
@EnabledIfEnvironmentVariable(named = "DRAFT_V3_URL", matches = ".+")
@SpringBootTest(properties = {
        "spring.datasource.url=${DRAFT_V3_URL}",
        "spring.datasource.username=root",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
        "spring.flyway.enabled=true",
        "spring.flyway.locations=classpath:db/migration,filesystem:../../.github/schema-dryrun/migration",
        "spring.flyway.target=3",
        "spring.jpa.hibernate.ddl-auto=validate"
})
class DraftValidateV3Test {
    @Autowired private Flyway flyway;

    @Test
    void v3SchemaMatchesEntities(){
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("3");
    }
}
