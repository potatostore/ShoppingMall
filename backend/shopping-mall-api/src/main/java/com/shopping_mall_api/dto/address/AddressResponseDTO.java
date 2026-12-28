package com.shopping_mall_api.dto.address;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopping_mall_api.entity.address.Address;

public record AddressResponseDTO(
        Long addressId,
        String label,
        String recipientName,
        String phoneNumber,
        String zipCode,
        String address1,
        String address2,
        @JsonProperty("isDefault")
        boolean isDefault
) {
    public static AddressResponseDTO from(Address address){
        return new AddressResponseDTO(
                address.getAddressId(),
                address.getLabel(),
                address.getRecipientName(),
                address.getPhoneNumber(),
                address.getZipCode(),
                address.getAddress1(),
                address.getAddress2(),
                address.isDefault()
        );
    }

    @Override
    public String toString(){
        return "AddressResponseDTO[addressId=" + addressId + ", isDefault=" + isDefault + "]";
    }
}
