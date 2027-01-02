package com.shopping_mall_api.global.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

import java.util.TimeZone;

// @DataJpaTest·@WebMvcTest 등 main()을 거치지 않는 슬라이스 테스트에서도
// DataSource(H2 DateTimeUtils·HikariCP)와 Hibernate가 초기화되기 전에 JVM 기본 시간대를 UTC로 고정
public class UtcTimeZoneEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
