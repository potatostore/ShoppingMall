package com.shopping_mall_api.entity.order;

import com.shopping_mall_api.entity.address.Address;
import com.shopping_mall_api.global.config.CheckConfig;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 주문 시점 배송지 복사본 (주소록을 나중에 고치거나 지워도 주문의 배송지는 그대로)
// 배송지 없이 만든 주문은 모든 칸이 NULL이라 Order.shippingInfo가 null로 읽힘. 개인정보라 toString을 만들지 않음
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ShippingInfo {
    @Column(name = "shipping_recipient_name", length = 50)
    private String recipientName;

    @Column(name = "shipping_phone_number", length = 20)
    private String phoneNumber;

    @Column(name = "shipping_zip_code", length = 5)
    private String zipCode;

    @Column(name = "shipping_address1", length = 200)
    private String address1;

    @Column(name = "shipping_address2", length = 100)
    private String address2;

    @Column(name = "shipping_delivery_request", length = 100)
    private String deliveryRequest;  // 배송 요청사항 (문 앞에 놓아주세요 등)

    public static ShippingInfo from(Address address, String deliveryRequest){
        CheckConfig.npeCheck(address, "address");

        ShippingInfo shippingInfo = new ShippingInfo();
        shippingInfo.recipientName = address.getRecipientName();
        shippingInfo.phoneNumber = address.getPhoneNumber();
        shippingInfo.zipCode = address.getZipCode();
        shippingInfo.address1 = address.getAddress1();
        shippingInfo.address2 = address.getAddress2();
        shippingInfo.deliveryRequest = (deliveryRequest == null || deliveryRequest.isBlank())
                ? null : deliveryRequest.strip();
        return shippingInfo;
    }
}
