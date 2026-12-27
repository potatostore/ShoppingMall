package com.shopping_mall_api.probe;

import com.shopping_mall_api.dto.cart.CartUpdateDTO;
import com.shopping_mall_api.dto.cart.cartItem.CartItemCreateDTO;
import com.shopping_mall_api.dto.cart.cartItem.CartItemUpdateDTO;
import com.shopping_mall_api.dto.order.OrderCreateDTO;
import com.shopping_mall_api.dto.order.OrderResponseDTO;
import com.shopping_mall_api.dto.order.orderItem.OrderItemCreateDTO;
import com.shopping_mall_api.dto.payment.toss.TossPaymentRequestDTO;
import com.shopping_mall_api.dto.payment.toss.response.Payment;
import com.shopping_mall_api.dto.product.ProductCreateDTO;
import com.shopping_mall_api.dto.product.ProductSortType;
import com.shopping_mall_api.dto.product.ProductUpdateDTO;
import com.shopping_mall_api.dto.product.productDetail.ProductDetailCreateDTO;
import com.shopping_mall_api.dto.user.UserCreateDTO;
import com.shopping_mall_api.dto.user.UserUpdateDTO;
import com.shopping_mall_api.entity.order.OrderStatus;
import com.shopping_mall_api.global.client.toss.TossClient;
import com.shopping_mall_api.global.exception.GlobalShoppingMallException;
import com.shopping_mall_api.repository.cart.CartRepository;
import com.shopping_mall_api.repository.likes.LikesRepository;
import com.shopping_mall_api.repository.order.OrderRepository;
import com.shopping_mall_api.repository.product.ProductRepository;
import com.shopping_mall_api.repository.user.UserRepository;
import com.shopping_mall_api.service.cart.CartService;
import com.shopping_mall_api.service.likes.LikesService;
import com.shopping_mall_api.service.order.OrderService;
import com.shopping_mall_api.service.product.ProductService;
import com.shopping_mall_api.service.user.UserService;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// [임시] 스키마 검증 보고서의 근거를 만드는 탐침. 결과를 build/schema-probe/report.txt 에 남김. 최종 diff 에서 삭제
@EnabledIfEnvironmentVariable(named = "PROBE_DB_URL", matches = ".+")
@SpringBootTest(properties = {
        "spring.datasource.url=${PROBE_DB_URL}",
        "spring.datasource.username=${PROBE_DB_USERNAME}",
        "spring.datasource.password=${PROBE_DB_PASSWORD}",
        "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "order.pending-expiration.initial-delay-ms=3600000",
        "order.cancel-recovery.initial-delay-ms=3600000",
        "logging.level.root=WARN"
})
class SchemaProbeTest {
    static {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
    }

    private static final Path REPORT = Path.of("build/schema-probe/report.txt");

    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;
    @Autowired Validator validator;
    @Autowired UserService userService;
    @Autowired ProductService productService;
    @Autowired CartService cartService;
    @Autowired OrderService orderService;
    @Autowired LikesService likesService;
    @Autowired UserRepository userRepository;
    @Autowired ProductRepository productRepository;
    @Autowired CartRepository cartRepository;
    @Autowired OrderRepository orderRepository;
    @Autowired LikesRepository likesRepository;
    @MockBean TossClient tossClient;

    private static synchronized void log(String line){
        try {
            Files.createDirectories(REPORT.getParent());
            Files.writeString(REPORT, line + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String describe(Throwable e){
        Throwable root = e;
        while(root.getCause() != null && root.getCause() != root){
            root = root.getCause();
        }
        String code = (e instanceof GlobalShoppingMallException g) ? " code=" + g.getErrorCode() : "";
        return e.getClass().getSimpleName() + code + " | root=" + root.getClass().getSimpleName() + ": " + root.getMessage();
    }

    private void attempt(String label, Runnable action){
        try {
            action.run();
            log(label + " -> 성공");
        } catch (Exception e) {
            log(label + " -> " + describe(e));
        }
    }

    private void dump(String label, String sql, Object... args){
        log("-- " + label);
        for(Map<String, Object> row : jdbc.queryForList(sql, args)){
            log("   " + row);
        }
    }

    private long signUp(String email){
        userService.createUser(UserCreateDTO.builder()
                .signUpName("홍길동").signUpEmail(email).signUpPassword("probe-password1!")
                .signUpPhoneNumber("01012345678").signUpBirthday(LocalDate.of(2000, 1, 1)).build());
        return userRepository.findByEmail(email).orElseThrow().getUserId();
    }

    private long newProduct(long stock){
        return productService.createProduct(ProductCreateDTO.builder()
                .name("probe").price(1000L).stock(stock)
                .productDetailCreateDTOList(List.of(ProductDetailCreateDTO.builder().detail("d").build()))
                .build()).getProductId();
    }

    private OrderResponseDTO order(long userId, long productId, long quantity){
        return orderService.createOrder(userId, OrderCreateDTO.builder()
                .orderItemCreateDTOList(List.of(OrderItemCreateDTO.builder().productId(productId).quantity(quantity).build()))
                .build());
    }

    private void addToCart(long userId, long productId){
        cartService.addCartItemInCart(userId, CartItemCreateDTO.builder().productId(productId).quantity(1L).build());
    }

    // ---------- Q. 리포지토리 쿼리의 실제 SQL 과 실행 계획 ----------

    private void explain(String label, Runnable action){
        log("\n### " + label);
        jdbc.execute("TRUNCATE TABLE mysql.general_log");
        jdbc.execute("SET GLOBAL general_log = 'ON'");
        try {
            tx.executeWithoutResult(status -> {
                action.run();
                status.setRollbackOnly();
            });
        } finally {
            jdbc.execute("SET GLOBAL general_log = 'OFF'");
        }
        List<String> statements = jdbc.queryForList(
                "SELECT CONVERT(argument USING utf8mb4) FROM mysql.general_log WHERE command_type = 'Query' ORDER BY event_time", String.class);
        for(String sql : statements){
            String lower = sql.toLowerCase();
            if(!(lower.startsWith("select ") || lower.startsWith("update ") || lower.startsWith("delete "))
                    || lower.contains("general_log") || lower.startsWith("select @@")){
                continue;
            }
            log("SQL: " + sql);
            for(Map<String, Object> row : jdbc.queryForList("EXPLAIN " + sql)){
                log("  EXPLAIN table=" + row.get("table") + " type=" + row.get("type") + " key=" + row.get("key")
                        + " rows=" + row.get("rows") + " filtered=" + row.get("filtered") + " Extra=" + row.get("Extra"));
            }
            if(lower.startsWith("select ") && !lower.contains(" for update")){
                jdbc.queryForList("EXPLAIN ANALYZE " + sql, String.class).forEach(tree -> log("  ANALYZE\n" + tree.indent(4).stripTrailing()));
            }
        }
    }

    @Test
    void queryPlans(){
        jdbc.execute("SET GLOBAL log_output = 'TABLE'");
        LocalDateTime now = LocalDateTime.now();

        explain("Q1 내 주문 목록 findByUser_UserIdOrderByCreatedAtDesc", () -> orderRepository.findByUser_UserIdOrderByCreatedAtDesc(7L).forEach(o -> o.getOrderItemList().size()));
        explain("Q2 orderUid 중복 확인 existsByOrderUid", () -> orderRepository.existsByOrderUid(1000007L));
        explain("Q3 본인 주문 findByOrderIdAndUser_UserId", () -> orderRepository.findByOrderIdAndUser_UserId(7L, 8L));
        explain("Q4 만료 대상 findOrderIdsByStatusesCreatedBefore", () -> orderRepository.findOrderIdsByStatusesCreatedBefore(List.of(OrderStatus.PENDING, OrderStatus.PAYING), now.minusMinutes(30), PageRequest.of(0, 100)));
        explain("Q5 환불 복구 대상 findOrderIdsByStatusUpdatedBefore", () -> orderRepository.findOrderIdsByStatusUpdatedBefore(OrderStatus.CANCELING, now.minusMinutes(10), PageRequest.of(0, 100)));
        explain("Q6 잠금 조회 findByIdForUpdate", () -> orderRepository.findByIdForUpdate(7L));
        explain("Q7 잠금 조회 findByOrderUidForUpdate", () -> orderRepository.findByOrderUidForUpdate(1000007L));
        explain("Q8 잠금 조회 findByOrderIdAndUserIdForUpdate", () -> orderRepository.findByOrderIdAndUserIdForUpdate(7L, 8L));
        explain("Q9 상품 목록 최신순 1페이지", () -> productService.getProducts(null, null, null, ProductSortType.LATEST, 0, 20));
        explain("Q10 상품 검색 keyword 최신순", () -> productService.getProducts("셔츠", null, null, ProductSortType.LATEST, 0, 20));
        explain("Q11 상품 이름순", () -> productService.getProducts(null, null, null, ProductSortType.NAME, 0, 20));
        explain("Q12 가격 범위 + 가격순", () -> productService.getProducts(null, 5000L, 6000L, ProductSortType.PRICE_ASC, 0, 20));
        explain("Q13 깊은 페이지 (page=400)", () -> productService.getProducts(null, null, null, ProductSortType.PRICE_DESC, 400, 20));
        explain("Q14 재고 차감 decreaseStock", () -> productRepository.decreaseStock(7L, 1L));
        explain("Q15 재고 복구 increaseStock", () -> productRepository.increaseStock(7L, 1L));
        explain("Q16 장바구니 조회", () -> cartService.getCart(7L));
        explain("Q17 찜 여부·개수·목록", () -> {
            likesRepository.existsByUser_UserIdAndProduct_ProductId(7L, 93L);
            likesRepository.countByProduct_ProductId(93L);
            likesRepository.findByUser_UserIdOrderByIdDesc(7L);
        });
        explain("Q18 찜 삭제 3종", () -> {
            likesRepository.deleteByUserIdAndProductId(7L, 93L);
            likesRepository.deleteAllByProductId(93L);
            likesRepository.deleteAllByUserId(7L);
        });
        explain("Q19 이메일 조회·중복 확인", () -> {
            userRepository.findByEmail("user7@example.com");
            userRepository.existsByEmail("user7@example.com");
        });
        explain("Q20 아이디 찾기 findByNameAndPhoneNumber", () -> userRepository.findByNameAndPhoneNumber("이름7", "01000000007"));
        explain("Q21 관리자 전체 주문 findAll", () -> orderRepository.findAll(PageRequest.of(0, 5)));

        jdbc.execute("SET GLOBAL log_output = 'FILE'");
    }

    // ---------- L. 잠그는 행 범위 ----------

    private void locks(String label, Runnable action){
        log("\n### " + label);
        tx.executeWithoutResult(status -> {
            action.run();
            dump("performance_schema.data_locks", "SELECT object_name, index_name, lock_type, lock_mode, lock_data FROM performance_schema.data_locks WHERE object_schema = DATABASE() ORDER BY object_name, lock_type, index_name, lock_data LIMIT 30");
            dump("lock count", "SELECT object_name, COUNT(*) AS locks FROM performance_schema.data_locks WHERE object_schema = DATABASE() GROUP BY object_name");
            status.setRollbackOnly();
        });
    }

    @Test
    void lockRanges(){
        long user = signUp("locks@example.com");
        long product = newProduct(10);
        addToCart(user, newProduct(10));

        locks("L1 findByOrderUidForUpdate (있는 주문)", () -> orderRepository.findByOrderUidForUpdate(1000007L));
        locks("L2 findByOrderUidForUpdate (없는 orderUid)", () -> orderRepository.findByOrderUidForUpdate(777777L));
        locks("L3 findByOrderIdAndUserIdForUpdate", () -> orderRepository.findByOrderIdAndUserIdForUpdate(7L, 8L));
        locks("L4 decreaseStock", () -> productRepository.decreaseStock(product, 1L));
        locks("L5 장바구니 담기 (cart_item INSERT 직후)", () -> addToCart(user, product));
        locks("L6 찜하기 INSERT", () -> likesService.like(user, product));
        locks("L7 주문 생성", () -> order(user, product, 1));
    }

    // ---------- P1. 관리자 상품 수정과 주문의 동시 실행 ----------

    @Test
    void stockLostUpdate() throws Exception {
        log("\n### P1 관리자 상품명 수정 중에 주문이 재고를 차감 (productService.patchProduct + orderService.createOrder)");
        long user = signUp("stock@example.com");
        long product = newProduct(10);
        ExecutorService other = Executors.newSingleThreadExecutor();

        tx.executeWithoutResult(status -> {
            // 관리자 요청: 상품을 읽고(stock=10) 이름만 바꿈. 아직 커밋 전
            productService.patchProduct(product, ProductUpdateDTO.builder().name("probe-renamed").build());
            try {
                // 그 사이 고객 주문 3개가 별도 트랜잭션으로 커밋
                other.submit(() -> order(user, product, 3)).get(20, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            dump("주문 커밋 직후, 관리자 커밋 전 (다른 커넥션에서 본 값은 7)", "SELECT stock FROM product WHERE product_id = ? FOR SHARE", product);
        });
        other.shutdown();

        dump("관리자 커밋 후 최종 재고 (정상이면 7)", "SELECT name, stock FROM product WHERE product_id = ?", product);
        dump("주문된 수량", "SELECT SUM(quantity) AS ordered FROM order_item WHERE product_id = ?", product);
    }

    // ---------- P2. 장바구니 동시 담기 ----------

    @Test
    void cartConcurrency() throws Exception {
        log("\n### P2-a 두 요청이 겹침: B가 장바구니를 읽은 뒤 A가 먼저 커밋");
        long user = signUp("cart-dup@example.com");
        long product = newProduct(100);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        attempt("B 트랜잭션 커밋", () -> tx.executeWithoutResult(status -> {
            cartRepository.findByUserId(user).orElseThrow().getCartItemList().size();
            try {
                pool.submit(() -> addToCart(user, product)).get(20, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            addToCart(user, product);
        }));
        dump("장바구니 행", "SELECT ci.cart_item_id, ci.product_id, ci.quantity, c.total_cart_price FROM cart_item ci JOIN cart c ON c.cart_id = ci.cart_id WHERE c.user_id = ?", user);
        attempt("이후 수량 수정 cartService.patchCart", () -> cartService.patchCart(user,
                CartUpdateDTO.builder().cartItemUpdateDTOList(List.of(new CartItemUpdateDTO(product, 5L))).build()));

        log("\n### P2-b 두 요청이 모두 INSERT 한 뒤 커밋 (바리어)");
        long user2 = signUp("cart-deadlock@example.com");
        long p1 = newProduct(100);
        long p2 = newProduct(100);
        CyclicBarrier barrier = new CyclicBarrier(2);
        List<Future<String>> results = List.of(p1, p2).stream().map(target -> pool.submit(() -> {
            try {
                tx.executeWithoutResult(status -> {
                    addToCart(user2, target);
                    try {
                        barrier.await(10, TimeUnit.SECONDS);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                });
                return "성공";
            } catch (Exception e) {
                return describe(e);
            }
        })).toList();
        for(Future<String> result : results){
            log("  요청 결과: " + result.get(60, TimeUnit.SECONDS));
        }
        logDeadlock();

        log("\n### P2-c 인위적인 조정 없이 같은 상품을 두 번 동시에 담기 50회 (더블 클릭)");
        Map<String, Integer> outcomes = new TreeMap<>();
        CyclicBarrier start = new CyclicBarrier(2);
        for(int i = 0; i < 50; i++){
            long u = signUp("cart-race-" + i + "@example.com");
            List<Future<String>> pair = java.util.stream.IntStream.range(0, 2).mapToObj(n -> pool.submit(() -> {
                try {
                    start.await(10, TimeUnit.SECONDS);
                    addToCart(u, product);
                    return "ok";
                } catch (Exception e) {
                    return e.getClass().getSimpleName();
                }
            })).toList();
            String a = pair.get(0).get(60, TimeUnit.SECONDS);
            String b = pair.get(1).get(60, TimeUnit.SECONDS);
            Integer rows = jdbc.queryForObject("SELECT COUNT(*) FROM cart_item ci JOIN cart c ON c.cart_id = ci.cart_id WHERE c.user_id = ?", Integer.class, u);
            String key = String.join("+", java.util.stream.Stream.of(a, b).sorted().toList()) + " / cart_item 행=" + rows;
            outcomes.merge(key, 1, Integer::sum);
        }
        outcomes.forEach((key, count) -> log("  " + key + " : " + count + "회"));
        pool.shutdown();
    }

    private void logDeadlock(){
        String status = jdbc.query("SHOW ENGINE INNODB STATUS", (ResultSet rs) -> rs.next() ? rs.getString("Status") : "");
        int from = status.indexOf("LATEST DETECTED DEADLOCK");
        int to = status.indexOf("TRANSACTIONS\n------------", Math.max(from, 0));
        log(from < 0 ? "  (감지된 교착 없음)" : status.substring(from, to > from ? to : Math.min(status.length(), from + 4000)));
    }

    // ---------- P3. 결제 반영(TX2)과 장바구니 담기 ----------

    @Test
    void paymentVersusCartAdd() throws Exception {
        log("\n### P3 토스 승인 직후 결제 반영(TX2) 중에 같은 사용자가 장바구니에 담기");
        long user = signUp("pay-cart@example.com");
        long paid = newProduct(10);
        long added = newProduct(10);
        addToCart(user, paid);
        OrderResponseDTO created = order(user, paid, 1);

        ExecutorService pool = Executors.newSingleThreadExecutor();
        CountDownLatch inserted = new CountDownLatch(1);
        Future<String>[] cartResult = new Future[1];
        when(tossClient.confirm(any())).thenAnswer(invocation -> {
            cartResult[0] = pool.submit(() -> {
                try {
                    tx.executeWithoutResult(status -> {
                        addToCart(user, added);
                        inserted.countDown();
                        try {
                            Thread.sleep(2000);
                        } catch (InterruptedException e) {
                            throw new IllegalStateException(e);
                        }
                    });
                    return "성공";
                } catch (Exception e) {
                    return describe(e);
                }
            });
            inserted.await(10, TimeUnit.SECONDS);
            return mock(Payment.class);
        });

        attempt("결제 승인 orderService.authTossPayment", () -> orderService.authTossPayment(
                new TossPaymentRequestDTO("probe-pk-p3", created.getOrderUid(), created.getTotalOrderPrice())));
        log("  장바구니 담기 결과: " + cartResult[0].get(60, TimeUnit.SECONDS));
        dump("주문 상태 (토스 승인은 성공한 상황)", "SELECT order_status, payment_key FROM orders WHERE order_id = ?", created.getOrderId());
        logDeadlock();
        dump("두 요청이 끝난 뒤 장바구니 (합계 컬럼과 실제 항목)", "SELECT c.total_cart_price, COUNT(ci.cart_item_id) AS item_rows, SUM(ci.quantity * p.price) AS real_total FROM cart c LEFT JOIN cart_item ci ON ci.cart_id = c.cart_id LEFT JOIN product p ON p.product_id = ci.product_id WHERE c.user_id = ? GROUP BY c.cart_id, c.total_cart_price", user);
        pool.shutdown();
    }

    // ---------- P8. 같은 상품 찜 동시 요청 ----------

    @Test
    void likesConcurrency() throws Exception {
        log("\n### P8 같은 사용자가 같은 상품 찜을 동시에 두 번 요청 50회 (likesService.like)");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CyclicBarrier start = new CyclicBarrier(2);
        long user = signUp("likes-race@example.com");
        Map<String, Integer> outcomes = new TreeMap<>();
        for(int i = 0; i < 50; i++){
            long product = newProduct(10);
            List<Future<String>> pair = java.util.stream.IntStream.range(0, 2).mapToObj(n -> pool.submit(() -> {
                try {
                    start.await(10, TimeUnit.SECONDS);
                    likesService.like(user, product);
                    return "ok";
                } catch (Exception e) {
                    return e.getClass().getSimpleName();
                }
            })).toList();
            String a = pair.get(0).get(60, TimeUnit.SECONDS);
            String b = pair.get(1).get(60, TimeUnit.SECONDS);
            outcomes.merge(String.join("+", java.util.stream.Stream.of(a, b).sorted().toList()), 1, Integer::sum);
        }
        outcomes.forEach((key, count) -> log("  " + key + " : " + count + "회"));
        pool.shutdown();
    }

    // ---------- P4. 삭제 ----------

    @Test
    void deletions(){
        log("\n### P4-a 주문 없는 회원 탈퇴 후 남는 데이터");
        long user = signUp("leave@example.com");
        long product = newProduct(10);
        addToCart(user, product);
        attempt("userService.deleteUser", () -> userService.deleteUser(user));
        dump("탈퇴한 회원의 장바구니", "SELECT c.cart_id, c.user_id, ci.product_id FROM cart c LEFT JOIN cart_item ci ON ci.cart_id = c.cart_id WHERE c.user_id = ?", user);
        attempt("P4-b 그 장바구니에 담겨 있던 상품 삭제 productService.deleteProduct", () -> productService.deleteProduct(product));

        log("\n### P4-c 주문이 있는 회원 탈퇴");
        long buyer = signUp("buyer@example.com");
        order(buyer, newProduct(10), 1);
        attempt("userService.deleteUser", () -> userService.deleteUser(buyer));

        log("\n### P4-d 관리자가 결제 완료 주문 삭제");
        attempt("orderService.deleteOrder(PAID)", () -> orderService.deleteOrder(11L));
        dump("삭제 후 남은 기록", "SELECT (SELECT COUNT(*) FROM orders WHERE order_id = 11) AS orders_rows, (SELECT COUNT(*) FROM order_item WHERE order_id = 11) AS item_rows");
    }

    // ---------- P5. 대소문자와 길이 ----------

    @Test
    void emailCaseAndLength(){
        log("\n### P5-a 이메일 대소문자");
        long user = signUp("Case.Probe@Example.com");
        log("  findByEmail(대문자) 존재=" + userRepository.findByEmail("CASE.PROBE@EXAMPLE.COM").isPresent());
        attempt("같은 주소를 소문자로 다시 가입", () -> signUp("case.probe@example.com"));
        attempt("본인 이메일을 대소문자만 바꿔 수정 patchUserInfo", () -> userService.patchUserInfo(user,
                UserUpdateDTO.builder().email("case.probe@example.com").build()));

        log("\n### P5-b 길이 검증이 없는 입력");
        String longEmail = "a".repeat(64) + "@" + ("b".repeat(63) + ".").repeat(3) + "com";
        UserCreateDTO dto = UserCreateDTO.builder().signUpName("홍길동").signUpEmail(longEmail).signUpPassword("probe-password1!")
                .signUpPhoneNumber("01012345678").signUpBirthday(LocalDate.of(2000, 1, 1)).build();
        log("  이메일 길이=" + longEmail.length() + " DTO 검증 위반 수=" + validator.validate(dto).size());
        attempt("긴 이메일 가입 createUser", () -> userService.createUser(dto));
        attempt("상세 설명 256자 상품 등록", () -> productService.createProduct(ProductCreateDTO.builder()
                .name("probe").price(1L).stock(1L)
                .productDetailCreateDTOList(List.of(ProductDetailCreateDTO.builder().detail("가".repeat(256)).build()))
                .build()));

        log("\n### P5-c 큰 수량 (상한 없음)");
        long buyer = signUp("big@example.com");
        long product = newProduct(10);
        addToCart(buyer, product);
        attempt("장바구니 수량 100000000000000000 (price 1000 과 곱하면 long 범위 초과)", () -> cartService.patchCart(buyer,
                CartUpdateDTO.builder().cartItemUpdateDTOList(List.of(new CartItemUpdateDTO(product, 100_000_000_000_000_000L))).build()));
        dump("저장된 값", "SELECT ci.quantity, c.total_cart_price FROM cart_item ci JOIN cart c ON c.cart_id = ci.cart_id WHERE c.user_id = ?", buyer);
    }

    // ---------- P6. DB 에 잘못 들어간 값을 읽을 때 ----------

    @Test
    void invalidStatusRead(){
        log("\n### P6 order_status 에 없는 값이 있으면 조회");
        jdbc.update("INSERT INTO orders (order_id, user_id, order_uid, order_status, total_order_price, created_at) VALUES (800001, 1, 800001, 'WRONG', 0, NOW(6))");
        attempt("orderRepository.findById", () -> orderRepository.findById(800001L));
        jdbc.update("DELETE FROM orders WHERE order_id = 800001");
    }

    // ---------- P7. 시간대 ----------

    @Test
    void timeZones() throws Exception {
        log("\n### P7 시간대: JVM=Asia/Seoul, 앱 커넥션 serverTimezone=UTC(로컬 application.yml), 비교 커넥션 serverTimezone=Asia/Seoul(docker-compose.yml)");
        long user = signUp("tz@example.com");
        OrderResponseDTO created = order(user, newProduct(10), 1);

        log("  JVM LocalDateTime.now() = " + LocalDateTime.now());
        log("  응답 DTO createdAt      = " + created.getCreatedAt());
        dump("DB 에 저장된 글자 그대로", "SELECT CAST(o.created_at AS CHAR) AS created_at, CAST(NOW(6) AS CHAR) AS db_now, CAST(u.birthday AS CHAR) AS birthday FROM orders o JOIN users u ON u.user_id = o.user_id WHERE o.order_id = ?", created.getOrderId());

        String seoulUrl = System.getenv("PROBE_DB_URL").replace("serverTimezone=UTC", "serverTimezone=Asia/Seoul");
        try (Connection connection = DriverManager.getConnection(seoulUrl, System.getenv("PROBE_DB_USERNAME"), System.getenv("PROBE_DB_PASSWORD"))) {
            try (PreparedStatement statement = connection.prepareStatement("SELECT created_at FROM orders WHERE order_id = ?")) {
                statement.setLong(1, created.getOrderId());
                try (ResultSet rs = statement.executeQuery()) {
                    rs.next();
                    log("  serverTimezone=Asia/Seoul 커넥션이 읽은 createdAt = " + rs.getTimestamp(1).toLocalDateTime());
                }
            }
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT COUNT(*) FROM orders WHERE order_id = ? AND order_status IN ('PENDING','PAYING') AND created_at < ?")) {
                statement.setLong(1, created.getOrderId());
                statement.setTimestamp(2, Timestamp.valueOf(LocalDateTime.now().minusMinutes(30)));
                try (ResultSet rs = statement.executeQuery()) {
                    rs.next();
                    log("  같은 커넥션의 '30분 지난 주문' 조건에 방금 만든 주문이 잡힌 수 = " + rs.getInt(1));
                }
            }
        }
    }
}
