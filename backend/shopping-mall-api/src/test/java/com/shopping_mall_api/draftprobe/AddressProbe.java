package com.shopping_mall_api.draftprobe;

import com.shopping_mall_api.entity.BaseEntity;
import com.shopping_mall_api.entity.user.User;
import jakarta.persistence.*;

// [임시] 배송지 설계의 Address 매핑이 V2 초안과 validate 되는지 확인. 머지하지 않음
@Entity(name = "AddressProbe")
@Table(name = "address")
class AddressProbe extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long addressId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(length = 20)
    private String label;

    @Column(nullable = false, length = 50)
    private String recipientName;

    @Column(nullable = false, length = 20)
    private String phoneNumber;

    @Column(nullable = false, length = 5)
    private String zipCode;

    @Column(nullable = false, length = 200)
    private String address1;

    @Column(length = 100)
    private String address2;

    @Column(nullable = false)
    private boolean isDefault;
}
