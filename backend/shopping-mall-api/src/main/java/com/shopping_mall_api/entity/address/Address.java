package com.shopping_mall_api.entity.address;

import com.shopping_mall_api.entity.BaseEntity;
import com.shopping_mall_api.entity.user.User;
import com.shopping_mall_api.global.config.CheckConfig;
import com.shopping_mall_api.global.constant.TableNames;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 회원 배송지(주소록). 회원당 기본 배송지는 1개 (AddressService가 회원 행 잠금 아래에서 지킴)
// 개인정보가 담기므로 toString을 만들지 않음
@Entity
@Table(name = TableNames.addressTableName)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Address extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long addressId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(length = 20)
    private String label;           // 집, 회사 등

    @Column(nullable = false, length = 50)
    private String recipientName;   // 받는 사람

    @Column(nullable = false, length = 20)
    private String phoneNumber;     // 010xxxxxxxx (하이픈 없음)

    @Column(nullable = false, length = 5)
    private String zipCode;

    @Column(nullable = false, length = 200)
    private String address1;        // 도로명 주소

    @Column(length = 100)
    private String address2;        // 상세 주소

    @Column(nullable = false)
    private boolean isDefault;

    @Builder
    public Address(User user, String label, String recipientName, String phoneNumber,
                   String zipCode, String address1, String address2){
        CheckConfig.npeCheck(user, "user");

        this.user = user;
        this.label = optionalText(label);
        this.recipientName = requiredText(recipientName, "recipientName");
        this.phoneNumber = requiredText(phoneNumber, "phoneNumber");
        this.zipCode = requiredText(zipCode, "zipCode");
        this.address1 = requiredText(address1, "address1");
        this.address2 = optionalText(address2);
    }

    // null은 "그대로". label·address2의 빈 문자열은 지움
    public void update(String label, String recipientName, String phoneNumber,
                       String zipCode, String address1, String address2){
        if(label != null){
            this.label = optionalText(label);
        }
        if(recipientName != null){
            this.recipientName = requiredText(recipientName, "recipientName");
        }
        if(phoneNumber != null){
            this.phoneNumber = requiredText(phoneNumber, "phoneNumber");
        }
        if(zipCode != null){
            this.zipCode = requiredText(zipCode, "zipCode");
        }
        if(address1 != null){
            this.address1 = requiredText(address1, "address1");
        }
        if(address2 != null){
            this.address2 = optionalText(address2);
        }
    }

    public void markDefault(){
        this.isDefault = true;
    }

    public void unmarkDefault(){
        this.isDefault = false;
    }

    private static String requiredText(String value, String fieldName){
        CheckConfig.npeAndBlankCheck(value, fieldName);
        return value.strip();
    }

    private static String optionalText(String value){
        return (value == null || value.isBlank()) ? null : value.strip();
    }
}
