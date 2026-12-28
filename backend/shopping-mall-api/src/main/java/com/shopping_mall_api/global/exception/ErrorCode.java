package com.shopping_mall_api.global.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    // Common
    INVALID_INPUT_VALUE(HttpStatus.BAD_REQUEST, "CM000", "Invalid input value"),
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "CM001", "Server error"),

    // User
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "U001", "User not found"),
    USER_ALREADY_EXIST(HttpStatus.BAD_REQUEST, "U002", "User already exist"),
    USER_UPDATE_FAILED(HttpStatus.BAD_REQUEST, "U003", "User info cannot update"),
    USER_PASSWORD_UNMATCHED(HttpStatus.BAD_REQUEST, "U004", "User password unmatched"),
    EMAIL_NOT_FOUND(HttpStatus.BAD_REQUEST, "U005", "Email not found"),
    LOGIN_FAILED(HttpStatus.UNAUTHORIZED, "U006", "Invalid email or password"),

    //Address
    ADDRESS_NOT_FOUND(HttpStatus.NOT_FOUND, "AD001", "Cannot found address"),
    ADDRESS_LIMIT_EXCEEDED(HttpStatus.BAD_REQUEST, "AD002", "Address limit exceeded"),

    //Product
    PRODUCT_NOT_FOUND(HttpStatus.NOT_FOUND, "P001", "Cannot found product"),
    PRODUCT_ALREADY_EXIST(HttpStatus.BAD_REQUEST, "P002", "Product Already Exist"),
    PRODUCT_OUT_OF_STOCK(HttpStatus.BAD_REQUEST, "P003", "Product is out of stock"),

    //Cart
    CART_NOT_FOUND(HttpStatus.NOT_FOUND, "C001", "Cannot found cart"),
    CART_ALREADY_EXIST(HttpStatus.BAD_REQUEST, "C002", "Cart Already Exist"),
    CART_EMPTY(HttpStatus.BAD_REQUEST, "C003", "There are no CartItem in Cart"),

    //CartItem
    CART_ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "CT001", "Cannot found cart item"),

    //Order
    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "O001", "Cannot found Order"),
    ORDER_PRICE_UNMATCHED(HttpStatus.BAD_REQUEST, "O002", "Unmatched Price Info"),
    ORDER_STATUS_INVALID(HttpStatus.BAD_REQUEST, "O003", "Order status does not allow this request"),

    //Auth
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "A001", "Invalid or expired refresh token"),

    //Redis
    REFRESH_TOKEN_NOT_FOUND(HttpStatus.BAD_REQUEST, "RD001", "Cannot found refresh token"),

    //Payment
    PAYMENT_FAILED(HttpStatus.BAD_REQUEST, "PA001", "Payment Failed"),
    PAYMENT_CANCEL_FAILED(HttpStatus.BAD_REQUEST, "PA002", "Payment cancel failed"),

    //Toss Client
    TOSS_SERVER_ERROR(HttpStatus.BAD_GATEWAY, "TS001", "Cannot confirm payment status with Toss. Please try again");

    private final HttpStatus httpStatus;
    private final String errorCode;
    private final String message;
}
