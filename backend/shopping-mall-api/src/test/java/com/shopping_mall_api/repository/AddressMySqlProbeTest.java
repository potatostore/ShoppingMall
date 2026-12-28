package com.shopping_mall_api.repository;

import com.shopping_mall_api.dto.address.AddressCreateDTO;
import com.shopping_mall_api.dto.address.AddressResponseDTO;
import com.shopping_mall_api.entity.user.User;
import com.shopping_mall_api.global.exception.ErrorCode;
import com.shopping_mall_api.global.exception.GlobalShoppingMallException;
import com.shopping_mall_api.repository.user.UserRepository;
import com.shopping_mall_api.service.address.AddressService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

// 임시 확인용 (PR에 넣지 않음): 실제 MySQL 8.0에서 V1~V3 적용과 배송지 동시 등록
@EnabledIfEnvironmentVariable(named = "SCHEMA_CHECK_DB_URL", matches = ".+")
@SpringBootTest(properties = {
        "spring.datasource.url=${SCHEMA_CHECK_DB_URL}",
        "spring.datasource.username=${SCHEMA_CHECK_DB_USERNAME}",
        "spring.datasource.password=${SCHEMA_CHECK_DB_PASSWORD}",
        "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.show-sql=false"
})
class AddressMySqlProbeTest {
    private static final int ROUNDS = 30;

    @Autowired private Flyway flyway;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private AddressService addressService;
    @Autowired private UserRepository userRepository;
    @Autowired private PlatformTransactionManager transactionManager;

    private Long saveUser(String email){
        return userRepository.save(User.builder()
                .email(email)
                .logInPassword("encoded")
                .name("probe")
                .role("USER")
                .phoneNumber("01011111111")
                .birthday(LocalDate.of(2000, 1, 1))
                .build()).getUserId();
    }

    private static AddressCreateDTO request(){
        return new AddressCreateDTO("집", "홍길동", "01000000000", "00000", "테스트로 1", "101호", false);
    }

    private long count(Long userId, String condition){
        return jdbcTemplate.queryForObject(
                "select count(*) from address where user_id = ?" + condition, Long.class, userId);
    }

    // 두 스레드가 동시에 출발해 배송지를 하나씩 등록. 실패한 쪽은 예외를 돌려줌
    private List<Throwable> createTwiceAtOnce(Long userId) throws Exception{
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CyclicBarrier barrier = new CyclicBarrier(2);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for(int i = 0; i < 2; i++){
                futures.add(pool.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    return addressService.createAddress(userId, request());
                }));
            }
            List<Throwable> failures = new ArrayList<>();
            for(Future<?> future : futures){
                try {
                    future.get(20, TimeUnit.SECONDS);
                } catch (java.util.concurrent.ExecutionException e) {
                    failures.add(e.getCause());
                }
            }
            return failures;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void migrationsV1ToV3AreApplied(){
        List<String> versions = Arrays.stream(flyway.info().applied())
                .map(info -> info.getVersion().getVersion())
                .toList();
        System.out.println("PROBE mysql=" + jdbcTemplate.queryForObject("select version()", String.class)
                + " applied=" + versions);
        assertThat(versions).containsExactly("1", "2", "3");
    }

    // 첫 트랜잭션이 열려 있는 동안 두 번째 등록은 회원 행 잠금에서 기다려야 함
    @Test
    void secondCreateWaitsForTheFirstTransaction() throws Exception{
        Long userId = saveUser("probe-wait@example.com");
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        CountDownLatch secondDone = new CountDownLatch(1);

        CompletableFuture<Void> second = transaction.execute(status -> {
            addressService.createAddress(userId, request());

            CompletableFuture<Void> other = CompletableFuture.runAsync(() -> {
                try {
                    addressService.createAddress(userId, request());
                } finally {
                    secondDone.countDown();
                }
            });
            try {
                assertThat(secondDone.await(2, TimeUnit.SECONDS)).isFalse();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            return other;
        });
        second.get(10, TimeUnit.SECONDS);

        assertThat(count(userId, "")).isEqualTo(2);
        assertThat(count(userId, " and is_default = true")).isEqualTo(1);
        System.out.println("PROBE waited=true total=2 defaults=1");
    }

    @Test
    void concurrentFirstAddresses_keepOneDefault() throws Exception{
        for(int round = 0; round < ROUNDS; round++){
            Long userId = saveUser("probe-first" + round + "@example.com");

            assertThat(createTwiceAtOnce(userId)).isEmpty();
            assertThat(count(userId, "")).isEqualTo(2);
            assertThat(count(userId, " and is_default = true")).isEqualTo(1);
        }
        System.out.println("PROBE first-address rounds=" + ROUNDS + " each total=2 defaults=1");
    }

    @Test
    void concurrentCreateAtNine_stopsAtTen() throws Exception{
        for(int round = 0; round < ROUNDS; round++){
            Long userId = saveUser("probe-limit" + round + "@example.com");
            for(int i = 0; i < 9; i++){
                addressService.createAddress(userId, request());
            }

            List<Throwable> failures = createTwiceAtOnce(userId);

            assertThat(failures).singleElement()
                    .isInstanceOfSatisfying(GlobalShoppingMallException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ADDRESS_LIMIT_EXCEEDED));
            assertThat(count(userId, "")).isEqualTo(10);
            assertThat(count(userId, " and is_default = true")).isEqualTo(1);
        }
        System.out.println("PROBE limit rounds=" + ROUNDS + " each total=10 defaults=1 rejected=1");
    }
}
