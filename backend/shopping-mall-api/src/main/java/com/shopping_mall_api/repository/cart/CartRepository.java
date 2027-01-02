package com.shopping_mall_api.repository.cart;

import com.shopping_mall_api.entity.cart.Cart;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CartRepository extends JpaRepository<Cart, Long> {
    public Optional<Cart> findByUserId(Long userId);

    // 장바구니 변경(담기·수량 수정·상품 삭제·비우기)용: 장바구니 행을 커밋까지 잠금 (SELECT ... FOR UPDATE). 트랜잭션의 첫 조회여야 잠근 뒤의 최신 항목을 읽음
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Cart c where c.userId = :userId")
    public Optional<Cart> findByUserIdForUpdate(@Param("userId") Long userId);
    public void deleteByUserId(Long userId);
}
