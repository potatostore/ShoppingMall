package com.shopping_mall_api.dto.address;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AddressCreateDTO(
        @Size(max = 20, message = "label must be at most 20 characters")
        String label,

        @NotBlank(message = "recipientName must not be blank")
        @Pattern(regexp = AddressCreateDTO.NOT_BLANK, message = "recipientName must not be blank")
        @Size(max = 50, message = "recipientName must be at most 50 characters")
        String recipientName,

        @NotBlank(message = "phoneNumber must not be blank")
        @Pattern(regexp = "^$|010[0-9]{8}", message = "Phone number must be 010xxxxxxxx format")
        String phoneNumber,

        @NotBlank(message = "zipCode must not be blank")
        @Pattern(regexp = "^$|[0-9]{5}", message = "zipCode must be 5 digits")
        String zipCode,

        @NotBlank(message = "address1 must not be blank")
        @Pattern(regexp = AddressCreateDTO.NOT_BLANK, message = "address1 must not be blank")
        @Size(max = 200, message = "address1 must be at most 200 characters")
        String address1,

        @Size(max = 100, message = "address2 must be at most 100 characters")
        String address2,

        @JsonProperty("isDefault")
        boolean isDefault
) {
    // @NotBlank(trim)와 \S는 전각 공백(U+3000)을 글자로 봐서 엔티티의 isBlank 검사에 걸려 500이 됨. 같은 기준으로 맞춤
    static final String NOT_BLANK = "(?s).*\\P{javaWhitespace}.*";

    // record 기본 toString은 모든 값을 찍으므로 개인정보를 가림
    @Override
    public String toString(){
        return "AddressCreateDTO[isDefault=" + isDefault + "]";
    }
}
