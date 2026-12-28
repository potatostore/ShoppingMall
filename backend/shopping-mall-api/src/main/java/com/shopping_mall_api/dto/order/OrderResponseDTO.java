package com.shopping_mall_api.dto.order;

import com.shopping_mall_api.dto.order.orderItem.OrderItemResponseDTO;
import com.shopping_mall_api.entity.order.Order;
import com.shopping_mall_api.entity.order.OrderStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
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
    private LocalDateTime createdAt;
    private ShippingInfoResponseDTO shippingInfo;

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
        this.createdAt = order.getCreatedAt();
        this.shippingInfo = ShippingInfoResponseDTO.from(order.getShippingInfo());
    }
}
