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
import com.shopping_mall_api.dto.product.productDetail.ProductDetailCreateDTO;
import com.shopping_mall_api.dto.user.UserCreateDTO;
import com.shopping_mall_api.global.client.toss.TossClient;
import com.shopping_mall_api.repository.cart.CartRepository;
import com.shopping_mall_api.repository.user.UserRepository;
import com.shopping_mall_api.service.cart.CartService;
import com.shopping_mall_api.service.order.OrderService;
import com.shopping_mall_api.service.product.ProductService;
import com.shopping_mall_api.service.user.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// [임시] DB 검증 때의 SchemaProbeTest P2-c + 결제 반영·수정·삭제 경로 확인. 결과는 build/probe.txt
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_URL", matches = ".+")
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "order.pending-expiration.initial-delay-ms=3600000",
        "order.cancel-recovery.initial-delay-ms=3600000",
        "logging.level.root=WARN"
})
class CartConcurrencyProbeTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;
    @Autowired UserService userService;
    @Autowired ProductService productService;
    @Autowired CartService cartService;
    @Autowired OrderService orderService;
    @Autowired UserRepository userRepository;
    @Autowired CartRepository cartRepository;
    @MockBean TossClient tossClient;

    private static synchronized void log(String line){
        try {
            Files.createDirectories(Path.of("build"));
            Files.writeString(Path.of("build/probe.txt"), line + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String describe(Throwable e){
        Throwable root = e;
        while(root.getCause() != null && root.getCause() != root){
            root = root.getCause();
        }
        return e.getClass().getSimpleName() + " | root=" + root.getClass().getSimpleName() + ": " + root.getMessage();
    }

    private long signUp(String email){
        userService.createUser(UserCreateDTO.builder()
                .signUpName("홍길동").signUpEmail(email).signUpPassword("x")
                .signUpPhoneNumber("01012345678").signUpBirthday(LocalDate.of(2000, 1, 1)).build());
        return userRepository.findByEmail(email).orElseThrow().getUserId();
    }

    private long newProduct(long stock){
        return productService.createProduct(ProductCreateDTO.builder()
                .name("probe").price(1000L).stock(stock)
                .productDetailCreateDTOList(List.of(ProductDetailCreateDTO.builder().detail("d").build()))
                .build()).getProductId();
    }

    private void addToCart(long userId, long productId){
        cartService.addCartItemInCart(userId, CartItemCreateDTO.builder().productId(productId).quantity(1L).build());
    }

    private OrderResponseDTO order(long userId, long productId){
        return orderService.createOrder(userId, OrderCreateDTO.builder()
                .orderItemCreateDTOList(List.of(OrderItemCreateDTO.builder().productId(productId).quantity(1L).build()))
                .build());
    }

    private String cartState(long userId){
        return jdbc.queryForList("SELECT c.total_cart_price, ci.product_id, ci.quantity FROM cart c LEFT JOIN cart_item ci ON ci.cart_id = c.cart_id WHERE c.user_id = ? ORDER BY ci.product_id", userId).toString();
    }

    private String lastDeadlock(){
        String status = jdbc.query("SHOW ENGINE INNODB STATUS", (ResultSet rs) -> rs.next() ? rs.getString("Status") : "");
        int from = status.indexOf("LATEST DETECTED DEADLOCK");
        int to = status.indexOf("WE ROLL BACK", Math.max(from, 0));
        return from < 0 || to < 0 ? "(감지된 교착 없음)" : status.substring(from, Math.min(status.length(), to + 40));
    }

    // ---------- SchemaProbeTest P2-c ----------

    @Test
    void doubleClick() throws Exception {
        log("\n### P2-c 같은 상품을 두 번 동시에 담기 50회 (더블 클릭)");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        long product = newProduct(100);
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
            Long quantity = jdbc.queryForObject("SELECT COALESCE(SUM(ci.quantity), 0) FROM cart_item ci JOIN cart c ON c.cart_id = ci.cart_id WHERE c.user_id = ?", Long.class, u);
            Long total = jdbc.queryForObject("SELECT total_cart_price FROM cart WHERE user_id = ?", Long.class, u);
            String key = String.join("+", java.util.stream.Stream.of(a, b).sorted().toList()) + " / 행=" + rows + " 수량=" + quantity + " 합계=" + total;
            outcomes.merge(key, 1, Integer::sum);
        }
        outcomes.forEach((key, count) -> log("  " + key + " : " + count + "회"));
        pool.shutdown();
    }

    // ---------- 결제 반영(TX2)과 같은 상품 다시 담기 ----------

    @Test
    void reAddDuringPayment() throws Exception {
        log("\n### R1 결제 반영과 '결제 중인 상품 다시 담기'를 동시에 50회");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        AtomicReference<CyclicBarrier> barrier = new AtomicReference<>();
        when(tossClient.confirm(any())).thenAnswer(invocation -> {
            barrier.get().await(10, TimeUnit.SECONDS);
            return mock(Payment.class);
        });
        Map<String, Integer> outcomes = new TreeMap<>();
        for(int i = 0; i < 50; i++){
            long user = signUp("pay-readd-" + i + "@example.com");
            long product = newProduct(100);
            addToCart(user, product);
            OrderResponseDTO created = order(user, product);
            barrier.set(new CyclicBarrier(2));
            Future<String> pay = pool.submit(() -> {
                try {
                    orderService.authTossPayment(new TossPaymentRequestDTO("pk-" + created.getOrderUid(), created.getOrderUid(), created.getTotalOrderPrice()));
                    return "ok";
                } catch (Exception e) {
                    return e.getClass().getSimpleName();
                }
            });
            Future<String> add = pool.submit(() -> {
                try {
                    barrier.get().await(10, TimeUnit.SECONDS);
                    addToCart(user, product);
                    return "ok";
                } catch (Exception e) {
                    return e.getClass().getSimpleName();
                }
            });
            String status = "결제=" + pay.get(60, TimeUnit.SECONDS) + " 담기=" + add.get(60, TimeUnit.SECONDS)
                    + " 주문=" + jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id = ?", String.class, created.getOrderId());
            outcomes.merge(status, 1, Integer::sum);
        }
        outcomes.forEach((key, count) -> log("  " + key + " : " + count + "회"));

        log("\n### R2 담기가 장바구니 행을 먼저 잠근 상태에서 결제 반영이 항목을 지운 뒤 (잠금 순서를 강제)");
        long user = signUp("pay-readd-forced@example.com");
        long product = newProduct(100);
        addToCart(user, product);
        OrderResponseDTO created = order(user, product);
        CountDownLatch cartLocked = new CountDownLatch(1);
        AtomicReference<Future<String>> add = new AtomicReference<>();
        // when(...)은 앞에서 설정한 answer(barrier 대기)를 실행하므로 doAnswer 로 바꿈
        doAnswer(invocation -> {
            add.set(pool.submit(() -> {
                try {
                    tx.executeWithoutResult(status -> {
                        jdbc.queryForList("SELECT cart_id FROM cart WHERE user_id = ? FOR UPDATE", user);
                        cartLocked.countDown();
                        try {
                            Thread.sleep(2000);
                        } catch (InterruptedException e) {
                            throw new IllegalStateException(e);
                        }
                        addToCart(user, product);
                    });
                    return "성공";
                } catch (Exception e) {
                    return describe(e);
                }
            }));
            cartLocked.await(10, TimeUnit.SECONDS);
            return mock(Payment.class);
        }).when(tossClient).confirm(any());
        String payResult;
        try {
            orderService.authTossPayment(new TossPaymentRequestDTO("pk-forced", created.getOrderUid(), created.getTotalOrderPrice()));
            payResult = "성공";
        } catch (Exception e) {
            payResult = describe(e);
        }
        log("  결제: " + payResult);
        log("  담기: " + add.get().get(60, TimeUnit.SECONDS));
        log("  주문 상태: " + jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id = ?", String.class, created.getOrderId()));
        log("  장바구니: " + cartState(user));
        log(lastDeadlock());
        pool.shutdown();
    }

    // ---------- 수량 수정·삭제 경로 ----------

    private void whileLoaded(String label, long user, long other, Runnable action){
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            tx.executeWithoutResult(status -> {
                cartRepository.findByUserId(user).orElseThrow().getCartItemList().size();
                try {
                    pool.submit(() -> addToCart(user, other)).get(20, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
                action.run();
            });
            log("  " + label + " -> 성공, 장바구니: " + cartState(user));
        } catch (Exception e) {
            log("  " + label + " -> " + describe(e) + ", 장바구니: " + cartState(user));
        } finally {
            pool.shutdown();
        }
    }

    @Test
    void updateAndDeletePaths(){
        log("\n### U 수정·삭제가 장바구니를 읽은 사이에 다른 상품 담기가 커밋 (상품 가격 1000)");
        long p1 = newProduct(100);
        long p2 = newProduct(100);

        long patchUser = signUp("patch-race@example.com");
        addToCart(patchUser, p1);
        whileLoaded("patchCart(p1 수량 5)", patchUser, p2, () -> cartService.patchCart(patchUser,
                CartUpdateDTO.builder().cartItemUpdateDTOList(List.of(new CartItemUpdateDTO(p1, 5L))).build()));

        long removeUser = signUp("remove-race@example.com");
        addToCart(removeUser, p1);
        whileLoaded("deleteCartItem(p1)", removeUser, p2, () -> cartService.deleteCartItem(removeUser, p1));

        long dropUser = signUp("drop-race@example.com");
        addToCart(dropUser, p1);
        whileLoaded("deleteCart", dropUser, p2, () -> cartService.deleteCart(dropUser));
    }
}
