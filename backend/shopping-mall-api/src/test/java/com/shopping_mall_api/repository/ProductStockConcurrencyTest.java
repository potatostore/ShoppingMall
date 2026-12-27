package com.shopping_mall_api.repository;

import com.shopping_mall_api.dto.product.ProductUpdateDTO;
import com.shopping_mall_api.dto.product.productDetail.ProductDetailCreateDTO;
import com.shopping_mall_api.dto.product.productDetail.ProductDetailUpdateDTO;
import com.shopping_mall_api.entity.product.Product;
import com.shopping_mall_api.global.config.JpaAuditingConfig;
import com.shopping_mall_api.repository.product.ProductRepository;
import com.shopping_mall_api.service.product.ProductService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

// 동시 주문 시 조건부 UPDATE가 초과 판매를 막는지, 관리자 수정이 재고 차감을 덮어쓰지 않는지 확인 (요청마다 별도 트랜잭션)
@DataJpaTest
@Import({JpaAuditingConfig.class, ProductService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ProductStockConcurrencyTest {
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductService productService;
    @Autowired private PlatformTransactionManager transactionManager;

    @AfterEach
    void cleanUp(){
        productRepository.deleteAll();
    }

    @Test
    void patchProductName_keepsStockDecreasedByConcurrentOrder() throws Exception{
        assertOrderDuringAdminUpdateIsKept(productId -> productService.patchProduct(productId,
                ProductUpdateDTO.builder().name("새 감자").build()));
    }

    @Test
    void putProduct_keepsStockDecreasedByConcurrentOrder() throws Exception{
        assertOrderDuringAdminUpdateIsKept(productId -> productService.putProduct(productId,
                ProductUpdateDTO.builder()
                        .name("새 감자")
                        .price(2000L)
                        .stock(10L)
                        .productDetailUpdateDTOList(List.of(new ProductDetailUpdateDTO("새 설명")))
                        .build()));
    }

    // 관리자 트랜잭션이 상품을 읽고 고친 뒤 커밋하기 전에, 주문 트랜잭션이 재고 3개를 차감
    private void assertOrderDuringAdminUpdateIsKept(Consumer<Long> adminUpdate) throws Exception{
        Long productId = productRepository.save(Product.builder()
                .name("감자")
                .price(1000L)
                .stock(10L)
                .productDetailCreateDTOList(List.of(new ProductDetailCreateDTO("detail")))
                .build()).getProductId();

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        ExecutorService orderThread = Executors.newSingleThreadExecutor();
        CountDownLatch orderCommitted = new CountDownLatch(1);
        AtomicBoolean committedWhileAdminOpen = new AtomicBoolean();

        Future<Integer> order = tx.execute(status -> {
            adminUpdate.accept(productId);

            Future<Integer> submitted = orderThread.submit(() -> {
                Integer updated = tx.execute(s -> productRepository.decreaseStock(productId, 3L));
                orderCommitted.countDown();
                return updated;
            });
            // 행 잠금이 있으면 주문은 관리자 커밋까지 기다림(시간 초과), 없으면 바로 커밋됨
            try {
                committedWhileAdminOpen.set(orderCommitted.await(1, TimeUnit.SECONDS));
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            return submitted;
        });

        assertThat(order.get(10, TimeUnit.SECONDS)).isEqualTo(1);
        orderThread.shutdown();

        Product result = productRepository.findById(productId).orElseThrow();
        assertThat(result.getStock()).isEqualTo(7L);
        assertThat(result.getName()).isEqualTo("새 감자");
        assertThat(committedWhileAdminOpen).isFalse();
    }

    @Test
    void concurrentDecrease_neverOversells() throws Exception{
        Product product = productRepository.save(Product.builder()
                .name("한정판 감자")
                .price(1000L)
                .stock(5L)
                .productDetailCreateDTOList(List.of(new ProductDetailCreateDTO("detail")))
                .build());
        Long productId = product.getProductId();

        int threadCount = 20;
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch ready = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threadCount);
        AtomicInteger success = new AtomicInteger();

        for(int i = 0; i < threadCount; i++){
            executor.submit(() -> {
                try {
                    ready.await();
                    Integer updated = tx.execute(status -> productRepository.decreaseStock(productId, 1L));
                    if(updated != null && updated == 1){
                        success.incrementAndGet();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }

        ready.countDown();
        assertThat(done.await(30, TimeUnit.SECONDS)).isTrue();
        executor.shutdown();

        assertThat(success.get()).isEqualTo(5);
        assertThat(productRepository.findById(productId).orElseThrow().getStock()).isZero();
    }
}
