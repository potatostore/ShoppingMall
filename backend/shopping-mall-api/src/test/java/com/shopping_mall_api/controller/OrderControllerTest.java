package com.shopping_mall_api.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopping_mall_api.dto.order.OrderCreateDTO;
import com.shopping_mall_api.dto.order.OrderResponseDTO;
import com.shopping_mall_api.dto.order.OrderUpdateDTO;
import com.shopping_mall_api.dto.order.ShippingInfoResponseDTO;
import com.shopping_mall_api.dto.order.orderItem.OrderItemCreateDTO;
import com.shopping_mall_api.dto.order.orderItem.OrderItemResponseDTO;
import com.shopping_mall_api.dto.order.orderItem.OrderItemUpdateDTO;
import com.shopping_mall_api.dto.payment.toss.TossPaymentRequestDTO;
import com.shopping_mall_api.entity.order.OrderStatus;
import com.shopping_mall_api.global.constant.ApiURLNames;
import com.shopping_mall_api.global.exception.ErrorCode;
import com.shopping_mall_api.global.exception.NotFoundException;
import com.shopping_mall_api.global.exception.PaymentException;
import com.shopping_mall_api.service.order.OrderService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(OrderController.class)
@AutoConfigureMockMvc(addFilters = false)
public class OrderControllerTest {
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockBean private OrderService orderService;

    @Test
    void createOrder_successTest() throws Exception{
        Long userId = 1L;
        Long productId = 1L;
        Long orderId = 1L;
        Authentication auth = new UsernamePasswordAuthenticationToken(
                userId, null, List.of(new SimpleGrantedAuthority("USER"))
        );

        OrderItemCreateDTO orderItemCreateDTO = OrderItemCreateDTO.builder()
                .productId(productId)
                .quantity(1L)
                .build();

        OrderCreateDTO orderCreateDTO = OrderCreateDTO.builder()
                .orderItemCreateDTOList(List.of(orderItemCreateDTO))
                .addressId(1L)
                .build();

        OrderItemResponseDTO orderItemResponseDTO = new OrderItemResponseDTO(
                productId,
                20260908L,
                1L,
                20260908L,
                "water"
        );

        OrderResponseDTO orderResponseDTO = new OrderResponseDTO(
                orderId,
                orderId,
                List.of(orderItemResponseDTO),
                20260908L,
                OrderStatus.PENDING,
                LocalDateTime.of(2026, 9, 8, 12, 0),
                null
        );

        when(orderService.createOrder(any(Long.class), any(OrderCreateDTO.class))).thenReturn(orderResponseDTO);

        SecurityContextHolder.getContext().setAuthentication(auth);

        mockMvc.perform(post(ApiURLNames.orderURL + ApiURLNames.createOrderURL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(orderCreateDTO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("success"))
                .andExpect(jsonPath("$.message").value("Success : create order"))
                .andExpect(jsonPath("$.data.orderItemResponseDTOList[0].curOrderItemPrice").value(20260908L))
                .andExpect(jsonPath("$.data.orderItemResponseDTOList[0].quantity").value(1L))
                .andExpect(jsonPath("$.data.orderItemResponseDTOList[0].totalOrderItemPrice").value(20260908L))
                .andExpect(jsonPath("$.data.totalOrderPrice").value(20260908L))
                .andExpect(jsonPath("$.data.createdAt").value("2026-09-08T12:00:00Z"));
    }

    // 화면(PR #46)이 보내는 모양 그대로: addressId, deliveryRequest → 응답 shippingInfo
    @Test
    void createOrder_passesAddressAndReturnsShippingInfo() throws Exception{
        ShippingInfoResponseDTO shippingInfo = new ShippingInfoResponseDTO(
                "홍길동", "01000000000", "00000", "테스트로 1", null, "문 앞");
        when(orderService.createOrder(eq(1L), any(OrderCreateDTO.class))).thenReturn(new OrderResponseDTO(
                1L, 1L, List.of(), 1000L, OrderStatus.PENDING, LocalDateTime.of(2026, 9, 8, 12, 0), shippingInfo));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                1L, null, List.of(new SimpleGrantedAuthority("USER"))
        ));

        try {
            mockMvc.perform(post(ApiURLNames.orderURL + ApiURLNames.createOrderURL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"orderItemCreateDTOList":[{"productId":1,"quantity":1}],"addressId":7,"deliveryRequest":"문 앞"}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.shippingInfo.recipientName").value("홍길동"))
                    .andExpect(jsonPath("$.data.shippingInfo.phoneNumber").value("01000000000"))
                    .andExpect(jsonPath("$.data.shippingInfo.zipCode").value("00000"))
                    .andExpect(jsonPath("$.data.shippingInfo.address1").value("테스트로 1"))
                    .andExpect(jsonPath("$.data.shippingInfo.address2").value((Object) null))
                    .andExpect(jsonPath("$.data.shippingInfo.deliveryRequest").value("문 앞"));

            ArgumentCaptor<OrderCreateDTO> captor = ArgumentCaptor.forClass(OrderCreateDTO.class);
            verify(orderService).createOrder(eq(1L), captor.capture());
            assertThat(captor.getValue().getAddressId()).isEqualTo(7L);
            assertThat(captor.getValue().getDeliveryRequest()).isEqualTo("문 앞");
            assertThat(shippingInfo.toString()).doesNotContain("홍길동", "01000000000", "테스트로");
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void createOrder_missingAddressId_returns400() throws Exception{
        mockMvc.perform(post(ApiURLNames.orderURL + ApiURLNames.createOrderURL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderItemCreateDTOList":[{"productId":1,"quantity":1}]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("error"))
                .andExpect(jsonPath("$.message").value("addressId must not be null"));

        verifyNoInteractions(orderService);
    }

    @Test
    void createOrder_nullAddressId_returns400() throws Exception{
        mockMvc.perform(post(ApiURLNames.orderURL + ApiURLNames.createOrderURL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderItemCreateDTOList":[{"productId":1,"quantity":1}],"addressId":null}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("error"))
                .andExpect(jsonPath("$.message").value("addressId must not be null"));

        verifyNoInteractions(orderService);
    }

    @Test
    void createOrder_tooLongDeliveryRequest_returns400() throws Exception{
        mockMvc.perform(post(ApiURLNames.orderURL + ApiURLNames.createOrderURL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderItemCreateDTOList\":[{\"productId\":1,\"quantity\":1}],\"addressId\":1,\"deliveryRequest\":\""
                                + "a".repeat(101) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("deliveryRequest must be at most 100 characters"));

        verifyNoInteractions(orderService);
    }

    @Test
    void createOrder_EmptyOrderItemListTest() throws Exception{
        OrderCreateDTO emptyItems = OrderCreateDTO.builder()
                .orderItemCreateDTOList(List.of())
                .addressId(1L)
                .build();

        mockMvc.perform(post(ApiURLNames.orderURL + ApiURLNames.createOrderURL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(emptyItems)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("error"))
                .andExpect(jsonPath("$.message").value("orderItemCreateDTOList must have 1 orderItemCreateDTO at least"));

        verifyNoInteractions(orderService);
    }

    @Test
    void authTossPayment_successTest() throws Exception{
        Long orderId = 1L;
        Long productId = 1L;
        OrderItemResponseDTO orderItemResponseDTO = new OrderItemResponseDTO(
                productId,
                20260908L,
                1L,
                20260908L,
                "water"
        );

        OrderResponseDTO orderResponseDTO = new OrderResponseDTO(
                orderId,
                orderId,
                List.of(orderItemResponseDTO),
                20260908L,
                OrderStatus.PENDING,
                LocalDateTime.of(2026, 9, 8, 12, 0),
                null
        );

        TossPaymentRequestDTO tossPaymentRequestDTO = TossPaymentRequestDTO.builder()
                .paymentKey("test-payment-key")
                .orderId(orderId)
                .amount(20260908L)
                .build();

        when(orderService.authTossPayment(eq(1L), any(TossPaymentRequestDTO.class))).thenReturn(orderResponseDTO);

        // 로그인한 회원의 id가 서비스로 전달됨
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                1L, null, List.of(new SimpleGrantedAuthority("USER"))
        ));

        mockMvc.perform(post(ApiURLNames.orderURL + ApiURLNames.tossPaymentAuthURL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(tossPaymentRequestDTO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("success"))
                .andExpect(jsonPath("$.message").value("Success : paid order with toss"))
                .andExpect(jsonPath("$.data.orderItemResponseDTOList[0].curOrderItemPrice").value(20260908L))
                .andExpect(jsonPath("$.data.orderItemResponseDTOList[0].quantity").value(1L))
                .andExpect(jsonPath("$.data.orderItemResponseDTOList[0].totalOrderItemPrice").value(20260908L))
                .andExpect(jsonPath("$.data.totalOrderPrice").value(20260908L));
    }

    @Test
    void authTossPaymentOrder_otherUsersOrderTest() throws Exception{
        TossPaymentRequestDTO tossPaymentRequestDTO = TossPaymentRequestDTO.builder()
                .paymentKey("test-payment-key")
                .orderId(1L)
                .amount(1000L)
                .build();

        when(orderService.authTossPayment(eq(2L), any(TossPaymentRequestDTO.class)))
                .thenThrow(new NotFoundException(ErrorCode.ORDER_NOT_FOUND));

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                2L, null, List.of(new SimpleGrantedAuthority("USER"))
        ));

        mockMvc.perform(post(ApiURLNames.orderURL + ApiURLNames.tossPaymentAuthURL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(tossPaymentRequestDTO)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value("error"));
    }

    @Test
    void authTossPaymentOrder_InvalidAmountTest() throws Exception{
        TossPaymentRequestDTO tossPaymentRequestDTO = TossPaymentRequestDTO.builder()
                .paymentKey("test-payment-key")
                .orderId(1L)
                .amount(-1L)
                .build();

        mockMvc.perform(post(ApiURLNames.orderURL + ApiURLNames.tossPaymentAuthURL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(tossPaymentRequestDTO)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("error"))
                .andExpect(jsonPath("$.message").value("amount must be at least 0"));

        verifyNoInteractions(orderService);
    }

    @Test
    void getOrders_successTest() throws Exception{
        Long orderId = 1L;
        Long productId = 1L;
        OrderItemResponseDTO orderItemResponseDTO = new OrderItemResponseDTO(
                productId,
                20260908L,
                1L,
                20260908L,
                "water"
        );

        OrderResponseDTO orderResponseDTO = new OrderResponseDTO(
                orderId,
                orderId,
                List.of(orderItemResponseDTO),
                20260908L,
                OrderStatus.PENDING,
                LocalDateTime.of(2026, 9, 8, 12, 0),
                null
        );

        when(orderService.getOrders()).thenReturn(List.of(orderResponseDTO));

        mockMvc.perform(get(ApiURLNames.orderURL + ApiURLNames.findOrdersURL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("success"))
                .andExpect(jsonPath("$.message").value("Success : get all orders"))
                .andExpect(jsonPath("$.data[0].orderItemResponseDTOList[0].curOrderItemPrice").value(20260908L))
                .andExpect(jsonPath("$.data[0].orderItemResponseDTOList[0].quantity").value(1L))
                .andExpect(jsonPath("$.data[0].orderItemResponseDTOList[0].totalOrderItemPrice").value(20260908L))
                .andExpect(jsonPath("$.data[0].totalOrderPrice").value(20260908L));
    }

    @Test
    void getOrdersWithUserId_successTest() throws Exception{
        Long userId = 1L;
        Long orderId = 1L;
        Long productId = 1L;
        Authentication auth = new UsernamePasswordAuthenticationToken(
                userId, null, List.of(new SimpleGrantedAuthority("USER"))
        );

        OrderItemResponseDTO orderItemResponseDTO = new OrderItemResponseDTO(
                productId,
                20260908L,
                1L,
                20260908L,
                "water"
        );

        OrderResponseDTO orderResponseDTO = new OrderResponseDTO(
                orderId,
                orderId,
                List.of(orderItemResponseDTO),
                20260908L,
                OrderStatus.PENDING,
                LocalDateTime.of(2026, 9, 8, 12, 0),
                null
        );

        when(orderService.getOrdersWithUserId(any(Long.class))).thenReturn(List.of(orderResponseDTO));

        SecurityContextHolder.getContext().setAuthentication(auth);

        mockMvc.perform(get(ApiURLNames.orderURL + ApiURLNames.findOrdersWithUserIdURL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("success"))
                .andExpect(jsonPath("$.message").value("Success : get all orders in user (1)"))
                .andExpect(jsonPath("$.data[0].orderItemResponseDTOList[0].curOrderItemPrice").value(20260908L))
                .andExpect(jsonPath("$.data[0].orderItemResponseDTOList[0].quantity").value(1L))
                .andExpect(jsonPath("$.data[0].orderItemResponseDTOList[0].totalOrderItemPrice").value(20260908L))
                .andExpect(jsonPath("$.data[0].totalOrderPrice").value(20260908L));
    }

    @Test
    void getOrderWithUserId_successTest() throws Exception{
        Long userId = 1L;
        Long orderId = 1L;
        Long productId = 1L;

        Authentication auth = new UsernamePasswordAuthenticationToken(
                userId, null, List.of(new SimpleGrantedAuthority("USER"))
        );

        OrderItemResponseDTO orderItemResponseDTO = new OrderItemResponseDTO(
                productId,
                20260908L,
                1L,
                20260908L,
                "water"
        );

        OrderResponseDTO orderResponseDTO = new OrderResponseDTO(
                orderId,
                orderId,
                List.of(orderItemResponseDTO),
                20260908L,
                OrderStatus.PENDING,
                LocalDateTime.of(2026, 9, 8, 12, 0),
                null
        );

        when(orderService.getOrderWithUserId(userId, orderId)).thenReturn(orderResponseDTO);

        SecurityContextHolder.getContext().setAuthentication(auth);

        mockMvc.perform(get(ApiURLNames.orderURL + ApiURLNames.findOrderURL, orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("success"))
                .andExpect(jsonPath("$.message").value("Success : get order (1)"))
                .andExpect(jsonPath("$.data.orderItemResponseDTOList[0].curOrderItemPrice").value(20260908L))
                .andExpect(jsonPath("$.data.orderItemResponseDTOList[0].quantity").value(1L))
                .andExpect(jsonPath("$.data.orderItemResponseDTOList[0].totalOrderItemPrice").value(20260908L))
                .andExpect(jsonPath("$.data.totalOrderPrice").value(20260908L));
    }

    @Test
    void patchOrder_successTest() throws Exception{
        Long userId = 1L;
        Long orderId = 1L;
        Long productId = 1L;

        Authentication auth = new UsernamePasswordAuthenticationToken(
                userId, null, List.of(new SimpleGrantedAuthority("USER"))
        );

        OrderItemResponseDTO orderItemResponseDTO = new OrderItemResponseDTO(
                productId,
                20260908L,
                1L,
                20260908L,
                "water"
        );

        OrderResponseDTO orderResponseDTO = new OrderResponseDTO(
                orderId,
                orderId,
                List.of(orderItemResponseDTO),
                20260908L,
                OrderStatus.PENDING,
                LocalDateTime.of(2026, 9, 8, 12, 0),
                null
        );

        OrderItemUpdateDTO orderItemUpdateDTO = OrderItemUpdateDTO.builder()
                .productId(productId)
                .quantity(1L)
                .build();

        OrderUpdateDTO orderUpdateDTO = OrderUpdateDTO.builder()
                .orderItemResponseDTOList(List.of(orderItemUpdateDTO))
                .build();

        when(orderService.patchOrder(any(Long.class), any(Long.class), any(OrderUpdateDTO.class)))
                .thenReturn(orderResponseDTO);

        SecurityContextHolder.getContext().setAuthentication(auth);

        mockMvc.perform(patch(ApiURLNames.orderURL + ApiURLNames.updateOrderURL, orderId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(orderUpdateDTO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("success"))
                .andExpect(jsonPath("$.message").value("Success : patch order (1)"))
                .andExpect(jsonPath("$.data.orderItemResponseDTOList[0].curOrderItemPrice").value(20260908L))
                .andExpect(jsonPath("$.data.orderItemResponseDTOList[0].quantity").value(1L))
                .andExpect(jsonPath("$.data.orderItemResponseDTOList[0].totalOrderItemPrice").value(20260908L))
                .andExpect(jsonPath("$.data.totalOrderPrice").value(20260908L));
    }

    @Test
    void patchOrder_InvalidQuantityTest() throws Exception{
        OrderItemUpdateDTO orderItemUpdateDTO = OrderItemUpdateDTO.builder()
                .productId(1L)
                .quantity(-1L)
                .build();

        OrderUpdateDTO orderUpdateDTO = OrderUpdateDTO.builder()
                .orderItemResponseDTOList(List.of(orderItemUpdateDTO))
                .build();

        mockMvc.perform(patch(ApiURLNames.orderURL + ApiURLNames.updateOrderURL, 1L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(orderUpdateDTO)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("error"))
                .andExpect(jsonPath("$.message").value("quantity must be at least 1"));

        verifyNoInteractions(orderService);
    }

    @Test
    void deleteOrder_successTest() throws Exception{
        Long orderId = 1L;

        mockMvc.perform(delete(ApiURLNames.orderURL + ApiURLNames.deleteOrderURL, orderId))
                .andExpect(status().isOk())
                .andExpect(content().string(""));

        verify(orderService).deleteOrder(orderId);
    }

    @Test
    void cancelOrder_successTest() throws Exception{
        Long userId = 1L;
        Authentication auth = new UsernamePasswordAuthenticationToken(
                userId, null, List.of(new SimpleGrantedAuthority("USER"))
        );

        OrderResponseDTO canceled = new OrderResponseDTO(1L, 1L, List.of(), 20260908L, OrderStatus.CANCELED, LocalDateTime.of(2026, 9, 8, 12, 0), null);

        when(orderService.cancelOrder(1L, 1L, "단순 변심")).thenReturn(canceled);

        SecurityContextHolder.getContext().setAuthentication(auth);

        try {
            mockMvc.perform(post(ApiURLNames.orderURL + ApiURLNames.cancelOrderURL, 1L)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"cancelReason": "단순 변심"}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.orderStatus").value("CANCELED"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void cancelOrder_withoutBodyTest() throws Exception{
        Authentication auth = new UsernamePasswordAuthenticationToken(
                1L, null, List.of(new SimpleGrantedAuthority("USER"))
        );

        when(orderService.cancelOrder(1L, 1L, null))
                .thenReturn(new OrderResponseDTO(1L, 1L, List.of(), 20260908L, OrderStatus.CANCELED, LocalDateTime.of(2026, 9, 8, 12, 0), null));

        SecurityContextHolder.getContext().setAuthentication(auth);

        try {
            // 바디 없이 호출하면 기본 취소 사유 사용 (서비스에 null 전달)
            mockMvc.perform(post(ApiURLNames.orderURL + ApiURLNames.cancelOrderURL, 1L))
                    .andExpect(status().isOk());

            verify(orderService).cancelOrder(1L, 1L, null);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void cancelOrder_cancelFailedTest() throws Exception{
        Authentication auth = new UsernamePasswordAuthenticationToken(
                1L, null, List.of(new SimpleGrantedAuthority("USER"))
        );

        when(orderService.cancelOrder(1L, 1L, null)).thenThrow(new PaymentException(ErrorCode.PAYMENT_CANCEL_FAILED));

        SecurityContextHolder.getContext().setAuthentication(auth);

        try {
            mockMvc.perform(post(ApiURLNames.orderURL + ApiURLNames.cancelOrderURL, 1L))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Payment cancel failed"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
