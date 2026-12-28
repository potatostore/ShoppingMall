package com.shopping_mall_api.controller;

import com.shopping_mall_api.dto.address.AddressCreateDTO;
import com.shopping_mall_api.dto.address.AddressResponseDTO;
import com.shopping_mall_api.dto.address.AddressUpdateDTO;
import com.shopping_mall_api.global.api.ApiResponse;
import com.shopping_mall_api.global.constant.ApiURLNames;
import com.shopping_mall_api.service.address.AddressService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// 로그인한 회원 본인의 주소록
@RestController
@RequestMapping(ApiURLNames.addressURL)
@RequiredArgsConstructor
public class AddressController {
    private final AddressService addressService;

    @PostMapping(ApiURLNames.createAddressURL)
    public ResponseEntity<ApiResponse<AddressResponseDTO>> createAddress(
            @AuthenticationPrincipal Long userId, @RequestBody @Valid AddressCreateDTO addressCreateDTO){
        return ResponseEntity.ok(ApiResponse.success(
                "Success : create address",
                addressService.createAddress(userId, addressCreateDTO)
        ));
    }

    @GetMapping(ApiURLNames.findAddressesURL)
    public ResponseEntity<ApiResponse<List<AddressResponseDTO>>> getMyAddresses(@AuthenticationPrincipal Long userId){
        return ResponseEntity.ok(ApiResponse.success(
                "Success : get my addresses",
                addressService.getMyAddresses(userId)
        ));
    }

    @PatchMapping(ApiURLNames.updateAddressURL)
    public ResponseEntity<ApiResponse<AddressResponseDTO>> updateAddress(
            @AuthenticationPrincipal Long userId,
            @PathVariable Long addressId,
            @RequestBody @Valid AddressUpdateDTO addressUpdateDTO){
        return ResponseEntity.ok(ApiResponse.success(
                "Success : update address (" + addressId + ")",
                addressService.updateAddress(userId, addressId, addressUpdateDTO)
        ));
    }

    @DeleteMapping(ApiURLNames.deleteAddressURL)
    public void deleteAddress(@AuthenticationPrincipal Long userId, @PathVariable Long addressId){
        addressService.deleteAddress(userId, addressId);
    }

    @PatchMapping(ApiURLNames.defaultAddressURL)
    public ResponseEntity<ApiResponse<AddressResponseDTO>> setDefaultAddress(
            @AuthenticationPrincipal Long userId, @PathVariable Long addressId){
        return ResponseEntity.ok(ApiResponse.success(
                "Success : set default address (" + addressId + ")",
                addressService.setDefaultAddress(userId, addressId)
        ));
    }
}
