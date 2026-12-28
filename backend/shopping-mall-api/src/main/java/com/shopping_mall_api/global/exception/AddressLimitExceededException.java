package com.shopping_mall_api.global.exception;

public class AddressLimitExceededException extends GlobalShoppingMallException {
    public AddressLimitExceededException(ErrorCode errorCode) {
        super(errorCode);
    }
}
