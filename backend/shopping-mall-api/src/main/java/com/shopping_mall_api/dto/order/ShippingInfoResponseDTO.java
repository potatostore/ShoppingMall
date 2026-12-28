package com.shopping_mall_api.dto.order;

import com.shopping_mall_api.entity.order.ShippingInfo;

public record ShippingInfoResponseDTO(
        String recipientName,
        String phoneNumber,
        String zipCode,
        String address1,
        String address2,
        String deliveryRequest
) {
    // 배송지 없는 주문은 null
    public static ShippingInfoResponseDTO from(ShippingInfo shippingInfo){
        if(shippingInfo == null){
            return null;
        }
        return new ShippingInfoResponseDTO(
                shippingInfo.getRecipientName(),
                shippingInfo.getPhoneNumber(),
                shippingInfo.getZipCode(),
                shippingInfo.getAddress1(),
                shippingInfo.getAddress2(),
                shippingInfo.getDeliveryRequest()
        );
    }

    // record 기본 toString은 모든 값을 찍으므로 개인정보를 가림
    @Override
    public String toString(){
        return "ShippingInfoResponseDTO[]";
    }
}
