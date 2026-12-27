package com.shopping_mall_api.probe;

import com.shopping_mall_api.dto.order.OrderCreateDTO;
import com.shopping_mall_api.dto.order.orderItem.OrderItemCreateDTO;
import com.shopping_mall_api.dto.product.ProductUpdateDTO;
import com.shopping_mall_api.dto.product.productDetail.ProductDetailCreateDTO;
import com.shopping_mall_api.dto.product.productDetail.ProductDetailUpdateDTO;
import com.shopping_mall_api.entity.product.Product;
import com.shopping_mall_api.entity.user.User;
import com.shopping_mall_api.global.client.toss.TossClient;
import com.shopping_mall_api.global.config.JpaAuditingConfig;
import com.shopping_mall_api.repository.product.ProductRepository;
import com.shopping_mall_api.repository.user.UserRepository;
import com.shopping_mall_api.service.order.OrderService;
import com.shopping_mall_api.service.product.ProductService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

// [임시] 영속성 컨텍스트의 옛 값과, 주문·관리자 수정을 섞어 돌릴 때의 교착·재고를 확인. 결과를 build/probe.txt 에 남김
@DataJpaTest
@Import({JpaAuditingConfig.class, ProductService.class, OrderService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ProductLockProbeTest {
    @Autowired private ProductRepository productRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private ProductService productService;
    @Autowired private OrderService orderService;
    @Autowired private PlatformTransactionManager transactionManager;
    @MockBean private TossClient tossClient;

    private static synchronized void log(String line){
        try {
            Files.createDirectories(Path.of("build"));
            Files.writeString(Path.of("build/probe.txt"), line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private Long saveProduct(String name, long stock){
        return productRepository.save(Product.builder().name(name).price(1000L).stock(stock)
                .productDetailCreateDTOList(List.of(new ProductDetailCreateDTO("detail"))).build()).getProductId();
    }

    @Test
    void lockQueryAfterPlainRead() throws Exception{
        Long id = saveProduct("probe", 10L);
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        ExecutorService other = Executors.newSingleThreadExecutor();
        tx.executeWithoutResult(status -> {
            long first = productRepository.findById(id).orElseThrow().getStock();
            try {
                other.submit(() -> tx.execute(s -> productRepository.decreaseStock(id, 3L))).get(10, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            long locked = productRepository.findByIdForUpdate(id).orElseThrow().getStock();
            log("PC: 먼저 읽은 값=" + first + ", 다른 트랜잭션이 3 차감 후 FOR UPDATE 로 다시 읽은 값=" + locked);
        });
        other.shutdown();
    }

    @Test
    void ordersAndAdminUpdatesTogether() throws Exception{
        User user = userRepository.save(User.builder().email("probe@example.com").logInPassword("x").name("김민준")
                .role("USER").phoneNumber("01011111111").birthday(LocalDate.of(2000, 1, 1)).build());
        Long p1 = saveProduct("p1", 1000L);
        Long p2 = saveProduct("p2", 1000L);

        ExecutorService pool = Executors.newFixedThreadPool(6);
        Map<String, AtomicInteger> failures = new ConcurrentHashMap<>();
        AtomicInteger orders = new AtomicInteger();
        AtomicInteger adminOk = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        for(int t = 0; t < 4; t++){
            futures.add(pool.submit(() -> {
                for(int i = 0; i < 40; i++){
                    try {
                        orderService.createOrder(user.getUserId(), OrderCreateDTO.builder().orderItemCreateDTOList(List.of(
                                OrderItemCreateDTO.builder().productId(p2).quantity(1L).build(),
                                OrderItemCreateDTO.builder().productId(p1).quantity(1L).build())).build());
                        orders.incrementAndGet();
                    } catch (Exception e) {
                        failures.computeIfAbsent("order " + e.getClass().getSimpleName(), k -> new AtomicInteger()).incrementAndGet();
                    }
                }
            }));
        }
        for(int t = 0; t < 2; t++){
            Long target = (t == 0) ? p2 : p1;
            Long same = p1;
            futures.add(pool.submit(() -> {
                for(int i = 0; i < 40; i++){
                    for(Long id : List.of(target, same)){
                        try {
                            productService.patchProduct(id, ProductUpdateDTO.builder().name("n" + i)
                                    .productDetailUpdateDTOList(List.of(new ProductDetailUpdateDTO("d" + i))).build());
                            adminOk.incrementAndGet();
                        } catch (Exception e) {
                            failures.computeIfAbsent("admin " + e.getClass().getSimpleName(), k -> new AtomicInteger()).incrementAndGet();
                        }
                    }
                }
            }));
        }
        for(Future<?> future : futures){
            future.get(120, TimeUnit.SECONDS);
        }
        pool.shutdown();

        long s1 = productRepository.findById(p1).orElseThrow().getStock();
        long s2 = productRepository.findById(p2).orElseThrow().getStock();
        log("부하: 주문 성공=" + orders.get() + ", 관리자 수정 성공=" + adminOk.get() + ", 실패=" + failures
                + ", 재고 p1=" + s1 + " p2=" + s2 + " (덮어쓰기가 없으면 둘 다 " + (1000 - orders.get()) + ")");
    }
}
