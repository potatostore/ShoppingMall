package com.shopping_mall_api.dto.address;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// 부분 수정: null은 "그대로". label·address2의 빈 문자열은 지우고, 나머지 칸의 빈 문자열은 400
public record AddressUpdateDTO(
        @Size(max = 20, message = "label must be at most 20 characters")
        String label,

        @Pattern(regexp = AddressCreateDTO.NOT_BLANK, message = "recipientName must not be blank")
        @Size(max = 50, message = "recipientName must be at most 50 characters")
        String recipientName,

        @Pattern(regexp = "010[0-9]{8}", message = "Phone number must be 010xxxxxxxx format")
        String phoneNumber,

        @Pattern(regexp = "[0-9]{5}", message = "zipCode must be 5 digits")
        String zipCode,

        @Pattern(regexp = AddressCreateDTO.NOT_BLANK, message = "address1 must not be blank")
        @Size(max = 200, message = "address1 must be at most 200 characters")
        String address1,

        @Size(max = 100, message = "address2 must be at most 100 characters")
        String address2
) {
    @Override
    public String toString(){
        return "AddressUpdateDTO[]";
    }
}
