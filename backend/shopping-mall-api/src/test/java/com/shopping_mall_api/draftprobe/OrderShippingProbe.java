package com.shopping_mall_api.draftprobe;

import jakarta.persistence.*;

// [임시] orders.shipping_* 컬럼 매핑 확인
@Entity(name = "OrderShippingProbe")
@Table(name = "orders")
class OrderShippingProbe {
    @Id
    private Long orderId;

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
    private String deliveryRequest;
}
