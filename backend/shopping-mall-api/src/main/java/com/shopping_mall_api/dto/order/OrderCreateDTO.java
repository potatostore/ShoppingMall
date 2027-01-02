package com.shopping_mall_api.dto.order;

import com.shopping_mall_api.dto.order.orderItem.OrderItemCreateDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderCreateDTO {
    @Valid
    @NotEmpty(message = "orderItemCreateDTOList must have 1 orderItemCreateDTO at least")
    private List<OrderItemCreateDTO> orderItemCreateDTOList;

    @NotNull(message = "addressId must not be null")
    private Long addressId;

    @Size(max = 100, message = "deliveryRequest must be at most 100 characters")
    private String deliveryRequest;
}
