package com.shopping_mall_api.repository.order;

import com.shopping_mall_api.entity.order.Order;
import com.shopping_mall_api.entity.order.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {
    public List<Order> findByUser_UserIdOrderByCreatedAtDesc(Long userId);
    public Optional<Order> findByOrderUid(Long orderUid);
    public boolean existsByOrderUid(Long orderUid);
    public Optional<Order> findByOrderIdAndUser_UserId(Long orderId, Long userId);

    @Query("select o.orderId from Order o where o.orderStatus = :status and o.createdAt < :threshold order by o.orderId")
    public List<Long> findOrderIdsByStatusCreatedBefore(@Param("status") OrderStatus status,
                                                         @Param("threshold") LocalDateTime threshold,
                                                         Pageable pageable);

    @Query("select o.orderId from Order o where o.orderStatus in :statuses and o.createdAt < :threshold order by o.orderId")
    public List<Long> findOrderIdsByStatusesCreatedBefore(@Param("statuses") Collection<OrderStatus> statuses,
                                                          @Param("threshold") LocalDateTime threshold,
                                                          Pageable pageable);

    // 환불 중 멈춘 주문 복구용: 주문 시각이 아니라 상태가 바뀐 시각(updatedAt) 기준 → 오래전 주문의 방금 시작한 환불은 제외
    @Query("select o.orderId from Order o where o.orderStatus = :status and o.updatedAt < :threshold order by o.orderId")
    public List<Long> findOrderIdsByStatusUpdatedBefore(@Param("status") OrderStatus status,
                                                        @Param("threshold") LocalDateTime threshold,
                                                        Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.orderId = :orderId")
    public Optional<Order> findByIdForUpdate(@Param("orderId") Long orderId);

    // 결제 승인용: 같은 주문에 승인 요청이 동시에 들어와도 한 요청씩 상태를 보고 처리하도록 행 잠금 (SELECT ... FOR UPDATE)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.orderUid = :orderUid")
    public Optional<Order> findByOrderUidForUpdate(@Param("orderUid") Long orderUid);

    // 주문 수정·취소용: 본인 주문만, 승인·만료 처리와 동시에 일어나지 않도록 행 잠금
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.orderId = :orderId and o.user.userId = :userId")
    public Optional<Order> findByOrderIdAndUserIdForUpdate(@Param("orderId") Long orderId, @Param("userId") Long userId);
}
