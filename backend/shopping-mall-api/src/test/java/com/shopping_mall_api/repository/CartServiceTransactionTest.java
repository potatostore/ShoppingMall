package com.shopping_mall_api.repository;

import com.shopping_mall_api.dto.cart.cartItem.CartItemCreateDTO;
import com.shopping_mall_api.dto.product.productDetail.ProductDetailCreateDTO;
import com.shopping_mall_api.entity.cart.Cart;
import com.shopping_mall_api.entity.product.Product;
import com.shopping_mall_api.global.config.JpaAuditingConfig;
import com.shopping_mall_api.repository.cart.CartRepository;
import com.shopping_mall_api.repository.product.ProductRepository;
import com.shopping_mall_api.service.cart.CartService;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.api.Assertions.assertThrows;

// 서비스 메서드의 실제 트랜잭션 설정(readOnly 여부)을 확인하려고 테스트 자체 트랜잭션은 끔
@DataJpaTest
@Import({JpaAuditingConfig.class, CartService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CartServiceTransactionTest {
    @Autowired private CartService cartService;
    @Autowired private CartRepository cartRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private PlatformTransactionManager transactionManager;

    @AfterEach
    void cleanUp(){
        cartRepository.deleteAll();
        productRepository.deleteAll();
    }

    @Test
    void addCartItem_concurrentSameProduct_keepsOneRowWithSummedQuantity() throws Exception{
        cartRepository.save(Cart.builder().userId(1L).build());
        Long productId = saveProduct(1000L);

        boolean committedWhileFirstOpen = addWhileAnotherAddIsOpen(1L, productId, productId);

        assertThat(cartLines(1L)).containsExactly(tuple(productId, 2L));
        assertThat(cartRepository.findByUserId(1L).orElseThrow().getTotalCartPrice()).isEqualTo(2000L);
        assertThat(committedWhileFirstOpen).isFalse();
    }

    @Test
    void addCartItem_concurrentDifferentProducts_keepsBothAndTotal() throws Exception{
        cartRepository.save(Cart.builder().userId(1L).build());
        Long first = saveProduct(1000L);
        Long second = saveProduct(3000L);

        addWhileAnotherAddIsOpen(1L, first, second);

        assertThat(cartLines(1L)).containsExactlyInAnyOrder(tuple(first, 1L), tuple(second, 1L));
        assertThat(cartRepository.findByUserId(1L).orElseThrow().getTotalCartPrice()).isEqualTo(4000L);
    }

    private Long saveProduct(long price){
        return productRepository.save(Product.builder()
                .name("감자")
                .price(price)
                .stock(10L)
                .productDetailCreateDTOList(List.of(new ProductDetailCreateDTO("detail")))
                .build()).getProductId();
    }

    private List<Tuple> cartLines(Long userId){
        return new TransactionTemplate(transactionManager).execute(status ->
                cartRepository.findByUserId(userId).orElseThrow().getCartItemList().stream()
                        .map(item -> tuple(item.getProduct().getProductId(), item.getQuantity()))
                        .toList());
    }

    // 첫 번째 담기 트랜잭션이 커밋하기 전에 두 번째 담기를 시작. 두 번째가 그 사이에 커밋했는지를 반환
    private boolean addWhileAnotherAddIsOpen(Long userId, Long firstProductId, Long secondProductId) throws Exception{
        ExecutorService other = Executors.newSingleThreadExecutor();
        CountDownLatch secondCommitted = new CountDownLatch(1);
        AtomicBoolean committedWhileFirstOpen = new AtomicBoolean();

        Future<?> second = new TransactionTemplate(transactionManager).execute(status -> {
            cartService.addCartItemInCart(userId, new CartItemCreateDTO(firstProductId, 1L));

            Future<?> submitted = other.submit(() -> {
                cartService.addCartItemInCart(userId, new CartItemCreateDTO(secondProductId, 1L));
                secondCommitted.countDown();
            });
            // 장바구니 행 잠금이 있으면 첫 번째가 커밋할 때까지 기다림(시간 초과), 없으면 바로 커밋됨
            try {
                committedWhileFirstOpen.set(secondCommitted.await(1, TimeUnit.SECONDS));
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            return submitted;
        });

        second.get(10, TimeUnit.SECONDS);
        other.shutdown();
        return committedWhileFirstOpen.get();
    }

    @Test
    void deleteCart_actuallyDeletesRow(){
        cartRepository.save(Cart.builder().userId(1L).build());

        cartService.deleteCart(1L);

        assertThat(cartRepository.findByUserId(1L)).isEmpty();
    }

    @Test
    void duplicateUserId_violatesUniqueConstraint(){
        cartRepository.save(Cart.builder().userId(1L).build());

        assertThrows(DataIntegrityViolationException.class,
                () -> cartRepository.save(Cart.builder().userId(1L).build()));
    }
}
