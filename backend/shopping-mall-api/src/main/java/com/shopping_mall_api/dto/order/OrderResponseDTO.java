package com.shopping_mall_api.dto.order;

import com.shopping_mall_api.dto.order.orderItem.OrderItemResponseDTO;
import com.shopping_mall_api.entity.order.Order;
import com.shopping_mall_api.entity.order.OrderStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Getter
@NoArgsConstructor
@AllArgsConstructor
public class OrderResponseDTO {
    private Long orderId;
    private Long orderUid;
    private List<OrderItemResponseDTO> orderItemResponseDTOList;
    private Long totalOrderPrice;
    private OrderStatus orderStatus;
    private Instant createdAt;
    private ShippingInfoResponseDTO shippingInfo;

    public OrderResponseDTO(Long orderId,
                            Long orderUid,
                            List<OrderItemResponseDTO> orderItemResponseDTOList,
                            Long totalOrderPrice,
                            OrderStatus orderStatus,
                            LocalDateTime createdAt,
                            ShippingInfoResponseDTO shippingInfo){
        this(orderId, orderUid, orderItemResponseDTOList, totalOrderPrice, orderStatus,
                toUtcInstant(createdAt), shippingInfo);
    }

    @Builder
    public OrderResponseDTO(Order order){
        this.orderId = order.getOrderId();
        this.orderUid = order.getOrderUid();
        this.orderItemResponseDTOList = (order.getOrderItemList() != null)
                ? order.getOrderItemList().stream()
                .map(OrderItemResponseDTO::new)
                .toList()
                : List.of();
        this.totalOrderPrice = order.getTotalOrderPrice();
        this.orderStatus = order.getOrderStatus();
        this.createdAt = toUtcInstant(order.getCreatedAt());
        this.shippingInfo = ShippingInfoResponseDTO.from(order.getShippingInfo());
    }

    private static Instant toUtcInstant(LocalDateTime dateTime){
        return dateTime != null ? dateTime.toInstant(ZoneOffset.UTC) : null;
    }
}
