package com.shopping_mall_api.entity.order;

import com.shopping_mall_api.dto.order.OrderUpdateDTO;
import com.shopping_mall_api.dto.order.orderItem.OrderItemUpdateDTO;
import com.shopping_mall_api.entity.BaseEntity;
import com.shopping_mall_api.entity.user.User;
import com.shopping_mall_api.global.config.CheckConfig;
import com.shopping_mall_api.global.constant.TableNames;
import com.shopping_mall_api.global.exception.ErrorCode;
import com.shopping_mall_api.global.exception.InvalidOrderStatusException;
import com.shopping_mall_api.global.exception.NotFoundException;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.hibernate.annotations.BatchSize;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

@Entity
@Table(name = TableNames.orderTableName)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long orderId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(unique = true, nullable = false)
    private Long orderUid;

    // 목록 조회 시 컬렉션을 엔티티마다 따로 조회하지 않고 IN 쿼리로 묶음 (N+1 → 1+1)
    @BatchSize(size = 100)
    @OneToMany(mappedBy = "order", orphanRemoval = true, cascade = CascadeType.ALL)
    private List<OrderItem> orderItemList;

    // ORDINAL(기본값)은 enum 순서가 바뀌면 기존 데이터 의미가 바뀌므로 문자열로 저장
    // Hibernate 6.2+는 MySQL에서 STRING enum을 enum('PENDING',...) 타입 컬럼으로 만들어, 상태를 추가하면 기존 컬럼에 저장이 실패함
    // → VARCHAR로 고정해 상태 추가 시 스키마 변경이 필요 없게 함
    @NotNull
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private OrderStatus orderStatus;

    // 토스 승인 시 받은 결제 키. 결제 취소(환불) API 호출에 필요
    @Column(length = 200)
    private String paymentKey;

    @NotNull(message = "totalOrderPrice must not be null")
    @Column(nullable = false)
    @Min(value = 0, message = "totalOrderPrice must not be negative")
    private Long totalOrderPrice;

    // 주문 시점 배송지 복사본. 배송지를 받기 전에 만든 주문은 null
    @Embedded
    private ShippingInfo shippingInfo;

    // OrderItem은 서비스가 Product 가격을 조회해 만든 뒤 전달 (클라이언트 가격 입력 금지)
    @Builder
    public Order(User user, List<OrderItem> orderItemList, OrderStatus orderStatus, ShippingInfo shippingInfo) {
        CheckConfig.npeCheck(user, "user");
        CheckConfig.npeAndEmptyCheck(orderItemList, "orderItemList");
        CheckConfig.npeCheck(orderStatus, "orderStatus");

        this.orderItemList = new ArrayList<>();
        orderItemList.forEach(this::addOrderItem);
        this.user = user;
        this.orderUid = generateOrderUid();
        this.orderStatus = orderStatus;
        this.shippingInfo = shippingInfo;
    }

    private static Long generateOrderUid(){
        return ThreadLocalRandom.current().nextLong(100_000L, 1_000_000_000_000L);
    }

    // 저장 전 orderUid가 이미 쓰이고 있으면 서비스가 다시 뽑음 (OrderService.assignUniqueOrderUid)
    public void regenerateOrderUid(){
        this.orderUid = generateOrderUid();
    }

    public void addOrderItem(OrderItem orderItem){
        CheckConfig.npeCheck(orderItem, "orderItem");

        orderItem.assignOrder(this);

        orderItemList.add(orderItem);

        updateTotalOrderPrice();
    }

    public void updateTotalOrderPrice(){
        CheckConfig.npeAndEmptyCheck(this.orderItemList, "orderItemList");

        this.totalOrderPrice = orderItemList.stream()
                .mapToLong(OrderItem::getTotalOrderItemPrice).sum();
    }

    // 결제 전(PENDING) 주문의 수량만 수정. 가격은 주문 시점 가격 유지
    public void patchOrder(OrderUpdateDTO orderUpdateDTO){
        CheckConfig.npeCheck(orderUpdateDTO, "orderUpdateDTO");

        checkPending();

        List<OrderItemUpdateDTO> patchOrderItem = orderUpdateDTO.getOrderItemResponseDTOList();

        CheckConfig.npeAndEmptyCheck(patchOrderItem, "patchOrderItem");

        Map<Long, OrderItem> existingOrderItemMap = this.orderItemList.stream()
                .collect(Collectors.toMap(
                        OrderItem::getProductId,
                        item -> item
                ));

        for(OrderItemUpdateDTO dto : patchOrderItem){
            OrderItem orderItem = existingOrderItemMap.get(dto.getProductId());

            if(orderItem == null){
                throw new NotFoundException(ErrorCode.ORDER_NOT_FOUND);
            }

            orderItem.updateQuantity(dto.getQuantity());
        }

        updateTotalOrderPrice();
    }

    // 결제 승인 외부 호출 직전 진행 중 상태로 전이 (중복 승인·수량 수정·취소 방지)
    public void startPayment(){
        checkPending();
        this.orderStatus = OrderStatus.PAYING;
    }

    // 토스 통신 장애 등으로 실제 결제 상태를 확정할 수 없을 때 재시도 가능하도록 PENDING 복구
    public void revertToPending(){
        if(this.orderStatus != OrderStatus.PAYING){
            throw new InvalidOrderStatusException(ErrorCode.ORDER_STATUS_INVALID,
                    "Order is not PAYING (current : " + this.orderStatus + ")");
        }
        this.orderStatus = OrderStatus.PENDING;
    }

    public void completePayment(String paymentKey){
        checkPayable();
        CheckConfig.npeAndBlankCheck(paymentKey, "paymentKey");
        this.paymentKey = paymentKey;
        this.orderStatus = OrderStatus.PAID;
    }

    // 결제창 이탈 또는 결제 승인 중 비정상 중단(PAYING)으로 오래 머문 주문 만료 (OrderExpirationScheduler)
    public void expire(){
        checkPayable();
        this.orderStatus = OrderStatus.EXPIRED;
    }

    // 유료(PAID) 주문 환불 외부 호출 직전 진행 중 상태로 전이 (중복 환불 요청 방지)
    public void startCancel(){
        if(this.orderStatus != OrderStatus.PAID){
            throw new InvalidOrderStatusException(ErrorCode.ORDER_STATUS_INVALID,
                    "Order is not PAID (current : " + this.orderStatus + ")");
        }
        this.orderStatus = OrderStatus.CANCELING;
    }

    // 토스가 환불을 거절했거나 복구 조회에서 환불 안 됨(DONE)이 확인되면, 같은 Idempotency-Key로 다시 취소할 수 있도록 PAID 복구
    public void revertToPaid(){
        if(this.orderStatus != OrderStatus.CANCELING){
            throw new InvalidOrderStatusException(ErrorCode.ORDER_STATUS_INVALID,
                    "Order is not CANCELING (current : " + this.orderStatus + ")");
        }
        this.orderStatus = OrderStatus.PAID;
    }

    // 결제 전(PENDING) 바로 취소 또는 결제 완료(PAID/CANCELING) 환불 성공 후 취소
    public void cancel(){
        if(this.orderStatus != OrderStatus.PENDING
                && this.orderStatus != OrderStatus.PAID
                && this.orderStatus != OrderStatus.CANCELING){
            throw new InvalidOrderStatusException(ErrorCode.ORDER_STATUS_INVALID,
                    "Order cannot be canceled (current : " + this.orderStatus + ")");
        }
        this.orderStatus = OrderStatus.CANCELED;
    }

    public void failPayment(){
        checkPayable();
        this.orderStatus = OrderStatus.FAILED;
        //주문 재고 복구
        //쿠폰 및 포인트 복구(미사용 처리)
        //실패 사유(로그 저장)
    }

    private void checkPending(){
        if(this.orderStatus != OrderStatus.PENDING){
            throw new InvalidOrderStatusException(ErrorCode.ORDER_STATUS_INVALID,
                    "Order is not PENDING (current : " + this.orderStatus + ")");
        }
    }

    private void checkPayable(){
        if(this.orderStatus != OrderStatus.PENDING && this.orderStatus != OrderStatus.PAYING){
            throw new InvalidOrderStatusException(ErrorCode.ORDER_STATUS_INVALID,
                    "Order is not PENDING or PAYING (current : " + this.orderStatus + ")");
        }
    }
}
