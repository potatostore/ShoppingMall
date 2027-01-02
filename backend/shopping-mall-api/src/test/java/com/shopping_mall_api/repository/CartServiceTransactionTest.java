package com.shopping_mall_api.repository;

import com.shopping_mall_api.dto.cart.CartUpdateDTO;
import com.shopping_mall_api.dto.cart.cartItem.CartItemCreateDTO;
import com.shopping_mall_api.dto.cart.cartItem.CartItemUpdateDTO;
import com.shopping_mall_api.dto.product.productDetail.ProductDetailCreateDTO;
import com.shopping_mall_api.entity.cart.Cart;
import com.shopping_mall_api.entity.product.Product;
import com.shopping_mall_api.global.config.JpaAuditingConfig;
import com.shopping_mall_api.global.exception.ErrorCode;
import com.shopping_mall_api.global.exception.NotFoundException;
import com.shopping_mall_api.repository.cart.CartItemRepository;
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
import java.util.concurrent.ExecutionException;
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
    @Autowired private CartItemRepository cartItemRepository;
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

    @Test
    void addAndPatch_concurrent_waitsForLockAndKeepsAccurateTotal() throws Exception{
        cartRepository.save(Cart.builder().userId(1L).build());
        Long existing = saveProduct(1000L);
        Long added = saveProduct(3000L);
        cartService.addCartItemInCart(1L, new CartItemCreateDTO(existing, 1L));

        boolean committedWhileFirstOpen = runSecondWhileFirstIsOpen(
                () -> cartService.addCartItemInCart(1L, new CartItemCreateDTO(added, 1L)),
                () -> cartService.patchCart(1L, new CartUpdateDTO(List.of(new CartItemUpdateDTO(existing, 5L))))
        );

        assertThat(committedWhileFirstOpen).isFalse();
        assertThat(cartLines(1L)).containsExactlyInAnyOrder(tuple(existing, 5L), tuple(added, 1L));
        assertThat(cartRepository.findByUserId(1L).orElseThrow().getTotalCartPrice()).isEqualTo(8000L);
    }

    @Test
    void patchAndPatch_concurrentDifferentItems_waitsForLockAndKeepsAccurateTotal() throws Exception{
        cartRepository.save(Cart.builder().userId(1L).build());
        Long first = saveProduct(1000L);
        Long second = saveProduct(3000L);
        cartService.addCartItemInCart(1L, new CartItemCreateDTO(first, 1L));
        cartService.addCartItemInCart(1L, new CartItemCreateDTO(second, 1L));

        boolean committedWhileFirstOpen = runSecondWhileFirstIsOpen(
                () -> cartService.patchCart(1L, new CartUpdateDTO(List.of(new CartItemUpdateDTO(first, 4L)))),
                () -> cartService.patchCart(1L, new CartUpdateDTO(List.of(new CartItemUpdateDTO(second, 2L))))
        );

        assertThat(committedWhileFirstOpen).isFalse();
        assertThat(cartLines(1L)).containsExactlyInAnyOrder(tuple(first, 4L), tuple(second, 2L));
        assertThat(cartRepository.findByUserId(1L).orElseThrow().getTotalCartPrice()).isEqualTo(10000L);
    }

    @Test
    void addAndDeleteItem_concurrent_waitsForLockAndKeepsAccurateTotal() throws Exception{
        cartRepository.save(Cart.builder().userId(1L).build());
        Long toDelete = saveProduct(2000L);
        Long added = saveProduct(1000L);
        cartService.addCartItemInCart(1L, new CartItemCreateDTO(toDelete, 1L));

        boolean committedWhileFirstOpen = runSecondWhileFirstIsOpen(
                () -> cartService.addCartItemInCart(1L, new CartItemCreateDTO(added, 1L)),
                () -> cartService.deleteCartItem(1L, toDelete)
        );

        assertThat(committedWhileFirstOpen).isFalse();
        assertThat(cartLines(1L)).containsExactly(tuple(added, 1L));
        assertThat(cartRepository.findByUserId(1L).orElseThrow().getTotalCartPrice()).isEqualTo(1000L);
    }

    @Test
    void addAndDeleteCart_concurrent_waitsForLockAndDeletesAllItemsWithoutFkError() throws Exception{
        cartRepository.save(Cart.builder().userId(1L).build());
        Long existing = saveProduct(1000L);
        Long added = saveProduct(3000L);
        cartService.addCartItemInCart(1L, new CartItemCreateDTO(existing, 1L));

        boolean committedWhileFirstOpen = runSecondWhileFirstIsOpen(
                () -> cartService.addCartItemInCart(1L, new CartItemCreateDTO(added, 1L)),
                () -> cartService.deleteCart(1L)
        );

        assertThat(committedWhileFirstOpen).isFalse();
        assertThat(cartRepository.findByUserId(1L)).isEmpty();
        assertThat(cartItemRepository.findAll()).isEmpty();
    }

    @Test
    void deleteCartAndAdd_concurrent_waitsForLockAndRejectsAddWithNotFound() throws Exception{
        cartRepository.save(Cart.builder().userId(1L).build());
        Long existing = saveProduct(1000L);
        Long added = saveProduct(3000L);
        cartService.addCartItemInCart(1L, new CartItemCreateDTO(existing, 1L));

        ExecutorService other = Executors.newSingleThreadExecutor();
        CountDownLatch secondFinished = new CountDownLatch(1);
        AtomicBoolean finishedWhileFirstOpen = new AtomicBoolean();

        try {
            Future<?> second = new TransactionTemplate(transactionManager).execute(status -> {
                cartService.deleteCart(1L);

                Future<?> submitted = other.submit(() -> {
                    try {
                        cartService.addCartItemInCart(1L, new CartItemCreateDTO(added, 1L));
                    } finally {
                        secondFinished.countDown();
                    }
                });
                try {
                    finishedWhileFirstOpen.set(secondFinished.await(1, TimeUnit.SECONDS));
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
                return submitted;
            });

            ExecutionException ex = assertThrows(ExecutionException.class, () -> second.get(10, TimeUnit.SECONDS));
            assertThat(ex.getCause()).isInstanceOf(NotFoundException.class);
            assertThat(((NotFoundException) ex.getCause()).getErrorCode()).isEqualTo(ErrorCode.CART_NOT_FOUND);
        } finally {
            other.shutdownNow();
        }

        assertThat(finishedWhileFirstOpen.get()).isFalse();
        assertThat(cartRepository.findByUserId(1L)).isEmpty();
        assertThat(cartItemRepository.findAll()).isEmpty();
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
        return runSecondWhileFirstIsOpen(
                () -> cartService.addCartItemInCart(userId, new CartItemCreateDTO(firstProductId, 1L)),
                () -> cartService.addCartItemInCart(userId, new CartItemCreateDTO(secondProductId, 1L))
        );
    }

    // 첫 번째 변경 트랜잭션을 열어 둔 채 다른 스레드에서 두 번째 변경을 시작. 잠금이 없으면 두 번째가 1초 안에 끝나 true를 반환
    private boolean runSecondWhileFirstIsOpen(Runnable first, Runnable second) throws Exception{
        ExecutorService other = Executors.newSingleThreadExecutor();
        CountDownLatch secondCommitted = new CountDownLatch(1);
        AtomicBoolean committedWhileFirstOpen = new AtomicBoolean();

        try {
            Future<?> submittedSecond = new TransactionTemplate(transactionManager).execute(status -> {
                first.run();

                Future<?> submitted = other.submit(() -> {
                    second.run();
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

            submittedSecond.get(10, TimeUnit.SECONDS);
            return committedWhileFirstOpen.get();
        } finally {
            other.shutdownNow();
        }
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
