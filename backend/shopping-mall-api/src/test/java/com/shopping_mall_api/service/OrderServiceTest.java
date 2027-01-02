package com.shopping_mall_api.service;

import com.shopping_mall_api.dto.order.OrderCreateDTO;
import com.shopping_mall_api.dto.order.OrderResponseDTO;
import com.shopping_mall_api.dto.order.OrderUpdateDTO;
import com.shopping_mall_api.dto.order.orderItem.OrderItemCreateDTO;
import com.shopping_mall_api.dto.order.orderItem.OrderItemUpdateDTO;
import com.shopping_mall_api.dto.payment.toss.TossPaymentRequestDTO;
import com.shopping_mall_api.dto.payment.toss.response.Payment;
import com.shopping_mall_api.dto.payment.toss.response.TossError;
import com.shopping_mall_api.dto.payment.toss.response.TossResponse;
import com.shopping_mall_api.dto.product.productDetail.ProductDetailCreateDTO;
import com.shopping_mall_api.entity.address.Address;
import com.shopping_mall_api.entity.cart.Cart;
import com.shopping_mall_api.entity.order.Order;
import com.shopping_mall_api.entity.order.OrderItem;
import com.shopping_mall_api.entity.order.OrderStatus;
import com.shopping_mall_api.entity.product.Product;
import com.shopping_mall_api.entity.user.User;
import com.shopping_mall_api.global.client.toss.TossClient;
import com.shopping_mall_api.global.exception.ErrorCode;
import com.shopping_mall_api.global.exception.GlobalShoppingMallException;
import com.shopping_mall_api.global.exception.InvalidOrderStatusException;
import com.shopping_mall_api.global.exception.NotFoundException;
import com.shopping_mall_api.global.exception.OutOfStockException;
import com.shopping_mall_api.global.exception.PaymentException;
import com.shopping_mall_api.global.exception.UnmatchedPriceException;
import com.shopping_mall_api.repository.address.AddressRepository;
import com.shopping_mall_api.repository.cart.CartRepository;
import com.shopping_mall_api.repository.order.OrderRepository;
import com.shopping_mall_api.repository.product.ProductRepository;
import com.shopping_mall_api.repository.user.UserRepository;
import com.shopping_mall_api.service.order.OrderService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.web.client.ResourceAccessException;

import java.net.SocketTimeoutException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;


@ExtendWith(MockitoExtension.class)
public class OrderServiceTest {
    @Mock private OrderRepository orderRepository;
    @Mock private UserRepository userRepository;
    @Mock private ProductRepository productRepository;
    @Mock private CartRepository cartRepository;
    @Mock private AddressRepository addressRepository;
    @Mock private TossClient tossClient;
    @Spy private TransactionOperations transactionOperations = TransactionOperations.withoutTransaction();

    @InjectMocks private OrderService orderService;

    private User createUser(){
        User user = User.builder()
                .email("qwer1234@gmail.com")
                .logInPassword("encodedPassword")
                .name("김민준")
                .role("USER")
                .phoneNumber("01011111111")
                .birthday(LocalDate.of(2026, 8, 27))
                .build();

        ReflectionTestUtils.setField(user, "userId", 1L);

        return user;
    }

    private Product createProduct(Long productId, Long price){
        Product product = Product.builder()
                .name("상품" + productId)
                .price(price)
                .stock(100L)
                .productDetailCreateDTOList(List.of(new ProductDetailCreateDTO("detail")))
                .build();

        ReflectionTestUtils.setField(product, "productId", productId);

        return product;
    }

    private Address createAddress(User user){
        Address address = Address.builder()
                .user(user)
                .label("집")
                .recipientName("홍길동")
                .phoneNumber("01000000000")
                .zipCode("00000")
                .address1("테스트로 1")
                .address2(null)
                .build();
        ReflectionTestUtils.setField(address, "addressId", 7L);
        return address;
    }

    @Test
    void createOrder_successTest(){
        User user = createUser();
        OrderCreateDTO orderCreateDTO = new OrderCreateDTO(List.of(
                OrderItemCreateDTO.builder().productId(1L).quantity(2L).build(),
                OrderItemCreateDTO.builder().productId(2L).quantity(1L).build()
        ), 7L, "문 앞");

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(addressRepository.findByAddressIdAndUser_UserId(7L, 1L)).thenReturn(Optional.of(createAddress(user)));
        when(productRepository.findAllById(any())).thenReturn(List.of(
                createProduct(1L, 1000L),
                createProduct(2L, 3000L)
        ));
        when(productRepository.decreaseStock(anyLong(), anyLong())).thenReturn(1);

        OrderResponseDTO result = orderService.createOrder(1L, orderCreateDTO);

        // 가격은 Product.price 기준: 1000 * 2 + 3000 * 1
        assertThat(result.getTotalOrderPrice()).isEqualTo(5000L);
        assertThat(result.getShippingInfo()).isNotNull();
        assertThat(result.getShippingInfo().recipientName()).isEqualTo("홍길동");
        assertThat(result.getShippingInfo().deliveryRequest()).isEqualTo("문 앞");
        assertThat(result.getOrderItemResponseDTOList())
                .extracting("productId", "curOrderItemPrice", "quantity")
                .containsExactly(tuple(1L, 1000L, 2L), tuple(2L, 3000L, 1L));
        verify(orderRepository).save(any(Order.class));
        // productId 오름차순으로 재고 차감
        InOrder inOrder = inOrder(productRepository);
        inOrder.verify(productRepository).decreaseStock(1L, 2L);
        inOrder.verify(productRepository).decreaseStock(2L, 1L);
    }

    @Test
    void createOrder_regeneratesOrderUidOnCollisionTest(){
        User user = createUser();
        OrderCreateDTO orderCreateDTO = new OrderCreateDTO(List.of(
                OrderItemCreateDTO.builder().productId(1L).quantity(1L).build()
        ), 7L, null);

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(addressRepository.findByAddressIdAndUser_UserId(7L, 1L)).thenReturn(Optional.of(createAddress(user)));
        when(productRepository.findAllById(any())).thenReturn(List.of(createProduct(1L, 1000L)));
        when(productRepository.decreaseStock(1L, 1L)).thenReturn(1);
        // 첫 번째 orderUid는 이미 사용 중, 두 번째는 사용 가능
        when(orderRepository.existsByOrderUid(anyLong())).thenReturn(true, false);

        OrderResponseDTO result = orderService.createOrder(1L, orderCreateDTO);

        ArgumentCaptor<Long> uidCaptor = ArgumentCaptor.forClass(Long.class);
        verify(orderRepository, times(2)).existsByOrderUid(uidCaptor.capture());
        assertThat(result.getOrderUid()).isEqualTo(uidCaptor.getAllValues().get(1));
    }

    @Test
    void createOrder_outOfStockExceptionTest(){
        User user = createUser();
        OrderCreateDTO orderCreateDTO = new OrderCreateDTO(List.of(
                OrderItemCreateDTO.builder().productId(1L).quantity(5L).build()
        ), 7L, null);

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(addressRepository.findByAddressIdAndUser_UserId(7L, 1L)).thenReturn(Optional.of(createAddress(user)));
        when(productRepository.findAllById(any())).thenReturn(List.of(createProduct(1L, 1000L)));
        when(productRepository.decreaseStock(1L, 5L)).thenReturn(0);

        assertThrows(OutOfStockException.class, () -> orderService.createOrder(1L, orderCreateDTO));
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void createOrder_mergeSameProductTest(){
        User user = createUser();
        OrderCreateDTO orderCreateDTO = new OrderCreateDTO(List.of(
                OrderItemCreateDTO.builder().productId(1L).quantity(1L).build(),
                OrderItemCreateDTO.builder().productId(1L).quantity(2L).build()
        ), 7L, null);

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(addressRepository.findByAddressIdAndUser_UserId(7L, 1L)).thenReturn(Optional.of(createAddress(user)));
        when(productRepository.findAllById(any())).thenReturn(List.of(createProduct(1L, 1000L)));
        when(productRepository.decreaseStock(1L, 3L)).thenReturn(1);

        OrderResponseDTO result = orderService.createOrder(1L, orderCreateDTO);

        assertThat(result.getOrderItemResponseDTOList()).hasSize(1);
        assertThat(result.getOrderItemResponseDTOList().getFirst().getQuantity()).isEqualTo(3L);
        assertThat(result.getTotalOrderPrice()).isEqualTo(3000L);
    }

    @Test
    void createOrder_productNotFoundExceptionTest(){
        User user = createUser();
        OrderCreateDTO orderCreateDTO = new OrderCreateDTO(List.of(
                OrderItemCreateDTO.builder().productId(999L).quantity(1L).build()
        ), 7L, null);

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(addressRepository.findByAddressIdAndUser_UserId(7L, 1L)).thenReturn(Optional.of(createAddress(user)));
        when(productRepository.findAllById(any())).thenReturn(List.of());

        assertThrows(NotFoundException.class, () -> orderService.createOrder(1L, orderCreateDTO));
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void createOrder_nullAddressId_throwsBadRequestWithoutTouchingStockTest(){
        OrderCreateDTO orderCreateDTO = new OrderCreateDTO(List.of(
                OrderItemCreateDTO.builder().productId(1L).quantity(1L).build()
        ), null, "문 앞");

        when(userRepository.findById(1L)).thenReturn(Optional.of(createUser()));

        GlobalShoppingMallException e = assertThrows(GlobalShoppingMallException.class,
                () -> orderService.createOrder(1L, orderCreateDTO));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT_VALUE);
        assertThat(e.getMessage()).isEqualTo("addressId must not be null");
        verifyNoInteractions(addressRepository, productRepository);
        verify(orderRepository, never()).save(any(Order.class));
    }

    // 남의 배송지 id나 지운 배송지면 404이고 재고를 건드리지 않음
    @Test
    void createOrder_addressNotMineTest(){
        OrderCreateDTO orderCreateDTO = new OrderCreateDTO(List.of(
                OrderItemCreateDTO.builder().productId(1L).quantity(1L).build()
        ), 7L, "문 앞");

        when(userRepository.findById(1L)).thenReturn(Optional.of(createUser()));
        when(addressRepository.findByAddressIdAndUser_UserId(7L, 1L)).thenReturn(Optional.empty());

        NotFoundException e = assertThrows(NotFoundException.class,
                () -> orderService.createOrder(1L, orderCreateDTO));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ADDRESS_NOT_FOUND);
        verifyNoInteractions(productRepository);
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void authTossPayment_successTest(){
        TossPaymentRequestDTO tossPaymentRequestDTO = new TossPaymentRequestDTO(
                "toss-test-payment-key",
                1L,
                20260901L
        );

        TossResponse tossResponse = paymentOfAmount(20260901L);

        OrderItem orderItem = OrderItem.builder()
                .productId(1L)
                .curOrderItemPrice(20260901L)
                .quantity(1L)
                .build();

        User existUser = User.builder()
                .email("qwer1234@gmail.com")
                .logInPassword("encodedPassword")
                .name("김민준")
                .role("USER")
                .phoneNumber("01011111111")
                .birthday(LocalDate.of(2026, 8, 27))
                .build();

        Order existOrder = Order.builder()
                .user(existUser)
                .orderStatus(OrderStatus.PENDING)
                .orderItemList(List.of(orderItem))
                .build();

        ReflectionTestUtils.setField(existUser, "userId", 1L);
        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.confirm(tossPaymentRequestDTO)).thenReturn(tossResponse);

        OrderResponseDTO result = orderService.authTossPayment(1L, tossPaymentRequestDTO);

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAID);
        assertThat(result.getOrderItemResponseDTOList().getFirst().getCurOrderItemPrice()).isEqualTo(20260901L);
        assertThat(result.getOrderItemResponseDTOList().getFirst().getQuantity()).isEqualTo(1L);
        assertThat(result.getOrderItemResponseDTOList().getFirst().getCurOrderItemPrice()).isEqualTo(20260901L);
    }

    @Test
    void authTossPayment_removesPaidItemsFromCartTest(){
        Cart cart = Cart.builder().userId(1L).build();
        cart.addCartItemInCart(createProduct(1L, 1000L), 1L);
        cart.addCartItemInCart(createProduct(2L, 3000L), 2L);

        Order existOrder = Order.builder()
                .user(createUser())
                .orderItemList(List.of(new OrderItem(1L, 1000L, 1L)))
                .orderStatus(OrderStatus.PENDING)
                .build();

        TossPaymentRequestDTO tossPaymentRequestDTO = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 1000L);

        Payment approved = paymentOfAmount(1000L);
        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.confirm(tossPaymentRequestDTO)).thenReturn(approved);
        when(cartRepository.findByUserId(1L)).thenReturn(Optional.of(cart));

        orderService.authTossPayment(1L, tossPaymentRequestDTO);

        // 결제한 1번 상품만 빠지고, 주문하지 않은 2번 상품은 남음
        assertThat(cart.getCartItemList())
                .extracting(cartItem -> cartItem.getProduct().getProductId())
                .containsExactly(2L);
        assertThat(cart.getTotalCartPrice()).isEqualTo(6000L);
    }

    @Test
    void authTossPayment_tossErrorKeepsCartTest(){
        Order existOrder = Order.builder()
                .user(createUser())
                .orderItemList(List.of(new OrderItem(1L, 1000L, 1L)))
                .orderStatus(OrderStatus.PENDING)
                .build();

        TossPaymentRequestDTO tossPaymentRequestDTO = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 1000L);

        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.confirm(tossPaymentRequestDTO)).thenReturn(mock(TossError.class));

        assertThrows(PaymentException.class, () -> orderService.authTossPayment(1L, tossPaymentRequestDTO));
        verify(cartRepository, never()).findByUserId(any());
    }

    private Order pendingOrder(){
        return Order.builder()
                .user(createUser())
                .orderItemList(List.of(new OrderItem(1L, 1000L, 1L)))
                .orderStatus(OrderStatus.PENDING)
                .build();
    }

    private Payment tossPayment(String status){
        Payment payment = mock(Payment.class);
        when(payment.status()).thenReturn(status);
        return payment;
    }

    @Test
    void authTossPayment_networkErrorButTossApproved_completesTest(){
        Order existOrder = pendingOrder();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 1000L);
        Payment done = tossPayment("DONE");
        when(done.paymentKey()).thenReturn("pk-1");
        when(done.totalAmount()).thenReturn(1000L);

        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.confirm(request)).thenThrow(new ResourceAccessException("Read timed out"));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(done);

        orderService.authTossPayment(1L, request);

        // 응답은 유실됐지만 토스에서 승인 완료(DONE) → 결제 완료 처리(조회 결과의 paymentKey 저장), 재고는 그대로
        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAID);
        assertThat(existOrder.getPaymentKey()).isEqualTo("pk-1");
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void authTossPayment_networkErrorAndLookupFails_keepsPayingTest(){
        Order existOrder = pendingOrder();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 1000L);

        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.confirm(request)).thenThrow(new ResourceAccessException("Read timed out"));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenThrow(new ResourceAccessException("Connect timed out"));

        PaymentException e = assertThrows(PaymentException.class, () -> orderService.authTossPayment(1L, request));

        // 실제 상태를 모르므로 PENDING으로 풀지 않고 PAYING 유지(환불 없는 취소·삭제 차단), 재고 유지, 502
        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TOSS_SERVER_ERROR);
        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAYING);
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void authTossPayment_networkErrorAndPaymentNotFound_keepsPayingTest(){
        Order existOrder = pendingOrder();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 1000L);

        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.confirm(request)).thenThrow(new ResourceAccessException("Connect timed out"));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid()))
                .thenReturn(new TossError("NOT_FOUND_PAYMENT", "존재하지 않는 결제 정보 입니다."));

        PaymentException e = assertThrows(PaymentException.class, () -> orderService.authTossPayment(1L, request));

        // 조회 시점에 아직 토스 승인이 반영되지 않았을 수 있으므로 PAYING 유지 후 복구 스케줄러에 위임
        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TOSS_SERVER_ERROR);
        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAYING);
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void authTossPayment_networkErrorAndPaymentInProgress_keepsPayingTest(){
        Order existOrder = pendingOrder();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 1000L);
        Payment inProgress = tossPayment("IN_PROGRESS");

        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.confirm(request)).thenThrow(new ResourceAccessException("Read timed out"));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(inProgress);

        PaymentException e = assertThrows(PaymentException.class, () -> orderService.authTossPayment(1L, request));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TOSS_SERVER_ERROR);
        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAYING);
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void authTossPayment_networkErrorAndPaymentAborted_failsAndRestoresStockTest(){
        Order existOrder = pendingOrder();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 1000L);
        Payment aborted = tossPayment("ABORTED");

        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.confirm(request)).thenThrow(new ResourceAccessException("Read timed out"));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(aborted);

        PaymentException e = assertThrows(PaymentException.class, () -> orderService.authTossPayment(1L, request));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PAYMENT_FAILED);
        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.FAILED);
        verify(productRepository).increaseStock(1L, 1L);
    }

    private TossError alreadyProcessed(){
        return new TossError("ALREADY_PROCESSED_PAYMENT", "이미 처리된 결제 입니다.");
    }

    @Test
    void authTossPayment_alreadyProcessedAndLookupDone_completesTest(){
        Order existOrder = pendingOrder();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 1000L);
        Payment done = tossPayment("DONE");
        when(done.paymentKey()).thenReturn("toss-test-payment-key");
        when(done.totalAmount()).thenReturn(1000L);

        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.confirm(request)).thenReturn(alreadyProcessed());
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(done);

        OrderResponseDTO result = orderService.authTossPayment(1L, request);

        assertThat(result.getOrderStatus()).isEqualTo(OrderStatus.PAID);
        assertThat(existOrder.getPaymentKey()).isEqualTo("toss-test-payment-key");
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void authTossPayment_uncertainBlocksRetryUntilRecoveryCompletesTest(){
        Order existOrder = pendingOrder();
        ReflectionTestUtils.setField(existOrder, "orderId", 1L);
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 1000L);
        Payment done = tossPayment("DONE");
        when(done.paymentKey()).thenReturn("toss-test-payment-key");
        when(done.totalAmount()).thenReturn(1000L);

        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.confirm(request)).thenThrow(new ResourceAccessException("Read timed out"));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid()))
                .thenThrow(new ResourceAccessException("Connect timed out"))
                .thenReturn(done);

        assertThrows(PaymentException.class, () -> orderService.authTossPayment(1L, request));
        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAYING);
        assertThrows(InvalidOrderStatusException.class, () -> orderService.authTossPayment(1L, request));

        orderService.recoverStalePaying(1L);

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAID);
        assertThat(existOrder.getPaymentKey()).isEqualTo("toss-test-payment-key");
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void authTossPayment_alreadyProcessedAndLookupFails_keepsPayingTest(){
        Order existOrder = pendingOrder();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 1000L);

        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.confirm(request)).thenReturn(alreadyProcessed());
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenThrow(new ResourceAccessException("Connect timed out"));

        PaymentException e = assertThrows(PaymentException.class, () -> orderService.authTossPayment(1L, request));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TOSS_SERVER_ERROR);
        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAYING);
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void authTossPayment_alreadyProcessedAndLookupAborted_failsAndRestoresStockTest(){
        Order existOrder = pendingOrder();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 1000L);
        Payment aborted = tossPayment("ABORTED");

        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.confirm(request)).thenReturn(alreadyProcessed());
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(aborted);

        PaymentException e = assertThrows(PaymentException.class, () -> orderService.authTossPayment(1L, request));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PAYMENT_FAILED);
        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.FAILED);
        verify(productRepository).increaseStock(1L, 1L);
    }

    @Test
    void authTossPayment_otherTossError_failsWithoutLookupTest(){
        Order existOrder = pendingOrder();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 1000L);

        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.confirm(request)).thenReturn(new TossError("REJECT_CARD_PAYMENT", "한도초과 혹은 잔액부족으로 결제에 실패했습니다."));

        PaymentException e = assertThrows(PaymentException.class, () -> orderService.authTossPayment(1L, request));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PAYMENT_FAILED);
        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.FAILED);
        verify(productRepository).increaseStock(1L, 1L);
        verify(tossClient, never()).getPaymentByOrderId(any());
    }

    // 주문 금액은 3000인데 토스에는 다른 금액이 결제된 상황 (첫 승인 결과를 못 받은 뒤 수량을 늘린 경우)
    private Order orderOf3000(){
        Order order = Order.builder()
                .user(createUser())
                .orderItemList(List.of(new OrderItem(1L, 1000L, 3L)))
                .orderStatus(OrderStatus.PENDING)
                .build();
        ReflectionTestUtils.setField(order, "orderId", 1L);

        return order;
    }

    private Payment paymentOfAmount(Long totalAmount){
        Payment payment = mock(Payment.class);
        lenient().when(payment.status()).thenReturn("DONE");
        lenient().when(payment.paymentKey()).thenReturn("toss-test-payment-key");
        lenient().when(payment.totalAmount()).thenReturn(totalAmount);
        return payment;
    }

    // PAID로 바꾸지 않고, 재고·장바구니를 건드리지 않은 채 PAYING에 둠
    private void assertHeldForAmountMismatch(Order order){
        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.PAYING);
        assertThat(order.getPaymentKey()).isNull();
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
        verify(cartRepository, never()).findByUserId(any());
    }

    private void assertApprovalRejectedForAmount(TossPaymentRequestDTO request, Order order){
        UnmatchedPriceException e = assertThrows(UnmatchedPriceException.class,
                () -> orderService.authTossPayment(1L, request));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ORDER_PRICE_UNMATCHED);
        assertHeldForAmountMismatch(order);
    }

    @Test
    void authTossPayment_lookupAmountDiffersAfterNoResponse_doesNotCompleteTest(){
        Order existOrder = orderOf3000();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 3000L);
        Payment done = paymentOfAmount(1000L);

        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.confirm(request)).thenThrow(new ResourceAccessException("Read timed out"));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(done);

        assertApprovalRejectedForAmount(request, existOrder);
    }

    @Test
    void authTossPayment_lookupAmountDiffersAfterAlreadyProcessed_doesNotCompleteTest(){
        Order existOrder = orderOf3000();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 3000L);
        Payment done = paymentOfAmount(1000L);

        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.confirm(request)).thenReturn(alreadyProcessed());
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(done);

        assertApprovalRejectedForAmount(request, existOrder);
    }

    @Test
    void authTossPayment_confirmResponseAmountDiffers_doesNotCompleteTest(){
        Order existOrder = orderOf3000();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 3000L);
        Payment approved = paymentOfAmount(1000L);

        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.confirm(request)).thenReturn(approved);

        assertApprovalRejectedForAmount(request, existOrder);
    }

    @Test
    void authTossPayment_confirmResponseWithoutAmount_doesNotCompleteTest(){
        Order existOrder = orderOf3000();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 3000L);
        Payment approved = paymentOfAmount(null);

        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.confirm(request)).thenReturn(approved);

        assertApprovalRejectedForAmount(request, existOrder);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void expireAndRecover_amountDiffers_keepsPayingAndLogsOnceTest(CapturedOutput output){
        Order existOrder = orderOf3000();
        Payment done = paymentOfAmount(1000L);

        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(done);

        // 첫 만료 점검에서 PENDING → PAYING으로 붙잡은 뒤, 다음 주기부터는 PAYING 복구 스케줄러가 매분 다시 봄
        orderService.expireIfStale(1L);
        orderService.recoverStalePaying(1L);
        orderService.recoverStalePaying(1L);

        assertHeldForAmountMismatch(existOrder);
        assertThat(output.getAll().lines().filter(line -> line.contains("Toss paid amount differs")))
                .singleElement()
                .satisfies(line -> assertThat(line).contains("ERROR", "orderId=1", "orderUid=" + existOrder.getOrderUid(),
                        "paidAmount=1000", "orderAmount=3000", "***nt-key"));
        assertThat(output.getAll()).doesNotContain("toss-test-payment-key");
    }

    // 승인 요청이 진행 중일 때 스케줄러가 금액 불일치를 발견 → 뒤늦게 온 거절·불명 결과로 FAILED·PENDING이 되면 안 됨
    @Test
    void authTossPayment_rejectedAfterSchedulerFoundAmountMismatch_keepsPayingTest(){
        Order existOrder = orderOf3000();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 3000L);
        Payment done = paymentOfAmount(1000L);

        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(done);
        when(tossClient.confirm(request)).thenAnswer(invocation -> {
            orderService.recoverStalePaying(1L);
            return new TossError("REJECT_CARD_PAYMENT", "한도초과 혹은 잔액부족으로 결제에 실패했습니다.");
        });

        PaymentException e = assertThrows(PaymentException.class, () -> orderService.authTossPayment(1L, request));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PAYMENT_FAILED);
        assertHeldForAmountMismatch(existOrder);
    }

    @Test
    void authTossPayment_uncertainAfterSchedulerFoundAmountMismatch_keepsPayingTest(){
        Order existOrder = orderOf3000();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 3000L);
        Payment done = paymentOfAmount(1000L);

        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid()))
                .thenReturn(done)
                .thenThrow(new ResourceAccessException("Connect timed out"));
        when(tossClient.confirm(request)).thenAnswer(invocation -> {
            orderService.recoverStalePaying(1L);
            throw new ResourceAccessException("Read timed out");
        });

        PaymentException e = assertThrows(PaymentException.class, () -> orderService.authTossPayment(1L, request));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TOSS_SERVER_ERROR);
        assertHeldForAmountMismatch(existOrder);
    }

    // 사람이 토스에서 환불한 뒤에는 PAYING 복구 스케줄러가 CANCELED를 조회해 만료 + 재고 복구
    @Test
    void recoverStalePaying_heldOrderRefundedAtToss_expiresAndRestoresStockTest(){
        Order existOrder = orderOf3000();
        Payment done = paymentOfAmount(1000L);
        Payment refunded = tossPayment("CANCELED");

        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(done, refunded);

        orderService.expireIfStale(1L);
        assertHeldForAmountMismatch(existOrder);

        orderService.recoverStalePaying(1L);

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.EXPIRED);
        verify(productRepository, times(1)).increaseStock(1L, 3L);
    }

    // 부분 취소는 전액 환불이 아니므로 자동으로 풀지 않음
    @Test
    void recoverStalePaying_heldOrderPartiallyRefundedAtToss_keepsPayingTest(){
        Order existOrder = orderOf3000();
        existOrder.startPayment();
        Payment partiallyRefunded = tossPayment("PARTIAL_CANCELED");

        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(partiallyRefunded);

        orderService.recoverStalePaying(1L);

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAYING);
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void authTossPayment_alreadyPaidOrderTest(){
        Order existOrder = Order.builder()
                .user(createUser())
                .orderItemList(List.of(new OrderItem(1L, 20260901L, 1L)))
                .orderStatus(OrderStatus.PENDING)
                .build();
        existOrder.completePayment("test-payment-key");

        TossPaymentRequestDTO tossPaymentRequestDTO = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 20260901L);

        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));

        OrderResponseDTO result = orderService.authTossPayment(1L, tossPaymentRequestDTO);

        // 재승인 요청은 토스를 다시 호출하지 않고 PAID 상태를 유지한 채 현재 주문을 반환
        assertThat(result.getTotalOrderPrice()).isEqualTo(20260901L);
        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAID);
        verify(tossClient, never()).confirm(any());
    }

    // 승인 요청이 처리 중(PAYING)인 주문. 토스 응답을 기다리는 사이 recoverStalePaying(1L)이 끼어들 수 있도록 orderId를 지정
    private Order orderForExpirationRace(){
        Order order = pendingOrder();
        ReflectionTestUtils.setField(order, "orderId", 1L);

        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(order));
        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));

        return order;
    }

    private Payment donePayment(String paymentKey){
        Payment payment = tossPayment("DONE");
        when(payment.paymentKey()).thenReturn(paymentKey);
        when(payment.totalAmount()).thenReturn(1000L);
        return payment;
    }

    @Test
    void authTossPayment_paidByRecoveryBeforeApproved_returnsSuccessTest(){
        Order existOrder = orderForExpirationRace();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 1000L);
        Payment done = donePayment("toss-test-payment-key");

        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(done);
        when(tossClient.confirm(request)).thenAnswer(invocation -> {
            orderService.recoverStalePaying(1L);
            return mock(Payment.class);
        });

        OrderResponseDTO result = orderService.authTossPayment(1L, request);

        assertThat(result.getOrderUid()).isEqualTo(existOrder.getOrderUid());
        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAID);
        // 장바구니 정리는 스케줄러가 한 번만, 재고는 건드리지 않음
        verify(cartRepository, times(1)).findByUserId(1L);
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void authTossPayment_paidByRecoveryBeforeFailed_returnsSuccessTest(){
        Order existOrder = orderForExpirationRace();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 1000L);
        Payment done = donePayment("toss-test-payment-key");

        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(done);
        when(tossClient.confirm(request)).thenAnswer(invocation -> {
            orderService.recoverStalePaying(1L);
            return new TossError("REJECT_CARD_PAYMENT", "한도초과 혹은 잔액부족으로 결제에 실패했습니다.");
        });

        OrderResponseDTO result = orderService.authTossPayment(1L, request);

        assertThat(result.getOrderUid()).isEqualTo(existOrder.getOrderUid());
        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAID);
        // 조회는 스케줄러의 1번뿐 → 승인 요청은 조회 없이 Failed 경로를 지남
        verify(tossClient, times(1)).getPaymentByOrderId(existOrder.getOrderUid());
        verify(cartRepository, times(1)).findByUserId(1L);
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void authTossPayment_paidByRecoveryBeforeUncertain_returnsSuccessTest(){
        Order existOrder = orderForExpirationRace();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 1000L);
        Payment done = donePayment("toss-test-payment-key");

        // 첫 조회(스케줄러)는 성공, 두 번째 조회(승인 요청의 확인)는 실패 → Uncertain
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid()))
                .thenReturn(done)
                .thenThrow(new ResourceAccessException("Connect timed out"));
        when(tossClient.confirm(request)).thenAnswer(invocation -> {
            orderService.recoverStalePaying(1L);
            throw new ResourceAccessException("Read timed out");
        });

        OrderResponseDTO result = orderService.authTossPayment(1L, request);

        assertThat(result.getOrderUid()).isEqualTo(existOrder.getOrderUid());
        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAID);
        verify(cartRepository, times(1)).findByUserId(1L);
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void authTossPayment_paidWithDifferentKey_rejectsAndLogsErrorTest(CapturedOutput output){
        Order existOrder = orderForExpirationRace();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("requested-payment-key-AAA111", 1L, 1000L);
        Payment done = donePayment("stored-payment-key-BBB222");

        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(done);
        when(tossClient.confirm(request)).thenAnswer(invocation -> {
            orderService.recoverStalePaying(1L);
            return mock(Payment.class);
        });

        InvalidOrderStatusException e = assertThrows(InvalidOrderStatusException.class,
                () -> orderService.authTossPayment(1L, request));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ORDER_STATUS_INVALID);
        assertThat(existOrder.getPaymentKey()).isEqualTo("stored-payment-key-BBB222");
        assertThat(output.getAll().lines()).anySatisfy(line -> assertThat(line)
                .contains("ERROR", "Payment key mismatch", "orderUid=" + existOrder.getOrderUid(), "outcome=Approved"));
        assertThat(output.getAll())
                .doesNotContain("requested-payment-key-AAA111", "stored-payment-key-BBB222");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void authTossPayment_expiredBeforeApproved_rejectsAndLogsErrorTest(CapturedOutput output){
        Order existOrder = orderForExpirationRace();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("requested-payment-key-AAA111", 1L, 1000L);

        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid()))
                .thenReturn(new TossError("NOT_FOUND_PAYMENT", "존재하지 않는 결제 정보 입니다."));
        when(tossClient.confirm(request)).thenAnswer(invocation -> {
            orderService.recoverStalePaying(1L);
            return mock(Payment.class);
        });

        assertThrows(InvalidOrderStatusException.class, () -> orderService.authTossPayment(1L, request));

        // 만료 때 복구한 재고를 다시 건드리지 않고, 수동 환불이 필요하다는 오류 로그를 남김
        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.EXPIRED);
        verify(productRepository, times(1)).increaseStock(1L, 1L);
        verify(cartRepository, never()).findByUserId(any());
        assertThat(output.getAll().lines()).anySatisfy(line -> assertThat(line)
                .contains("ERROR", "manual refund required", "orderUid=" + existOrder.getOrderUid()));
        assertThat(output.getAll()).doesNotContain("requested-payment-key-AAA111");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void authTossPayment_expiredBeforeUncertain_rejectsWithoutSecondRestoreTest(CapturedOutput output){
        Order existOrder = orderForExpirationRace();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("requested-payment-key-AAA111", 1L, 1000L);

        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid()))
                .thenReturn(new TossError("NOT_FOUND_PAYMENT", "존재하지 않는 결제 정보 입니다."))
                .thenThrow(new ResourceAccessException("Connect timed out"));
        when(tossClient.confirm(request)).thenAnswer(invocation -> {
            orderService.recoverStalePaying(1L);
            throw new ResourceAccessException("Read timed out");
        });

        assertThrows(InvalidOrderStatusException.class, () -> orderService.authTossPayment(1L, request));

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.EXPIRED);
        verify(productRepository, times(1)).increaseStock(1L, 1L);
        assertThat(output.getAll().lines()).anySatisfy(line -> assertThat(line)
                .contains("WARN", "uncertain after order EXPIRED", "orderUid=" + existOrder.getOrderUid()));
        assertThat(output.getAll()).doesNotContain("requested-payment-key-AAA111");
    }

    @Test
    void authTossPayment_failedOrderExceptionTest(){
        Order existOrder = Order.builder()
                .user(createUser())
                .orderItemList(List.of(new OrderItem(1L, 20260901L, 1L)))
                .orderStatus(OrderStatus.FAILED)
                .build();

        TossPaymentRequestDTO tossPaymentRequestDTO = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 20260901L);

        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));

        assertThrows(InvalidOrderStatusException.class, () -> orderService.authTossPayment(1L, tossPaymentRequestDTO));
        verify(tossClient, never()).confirm(any());
    }

    @Test
    void authTossPayment_orderNotFoundExceptionTest(){
        TossPaymentRequestDTO tossPaymentRequestDTO = new TossPaymentRequestDTO(
                "toss-test-payment-key",
                999L,
                20260901L
        );

        when(orderRepository.findByOrderUidForUpdate(999L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> orderService.authTossPayment(1L, tossPaymentRequestDTO));
    }

    // 주문 주인(userId 1)이 아닌 회원(2)의 승인 요청은 없는 주문과 같은 404
    @Test
    void authTossPayment_otherUsersOrder_notFoundWithoutCallingTossTest(){
        Order existOrder = pendingOrder();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 1000L);
        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));

        NotFoundException e = assertThrows(NotFoundException.class, () -> orderService.authTossPayment(2L, request));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ORDER_NOT_FOUND);
        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PENDING);
        verifyNoInteractions(tossClient, productRepository);
    }

    @Test
    void authTossPayment_otherUsersPaidOrder_doesNotReturnOrderTest(){
        Order existOrder = paidOrder();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 1000L);
        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));

        NotFoundException e = assertThrows(NotFoundException.class, () -> orderService.authTossPayment(2L, request));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ORDER_NOT_FOUND);
        verifyNoInteractions(tossClient);
    }

    @Test
    void authTossPayment_otherUsersOrderWithWrongAmount_hidesExistenceTest(){
        Order existOrder = pendingOrder();
        // 금액 불일치(400)보다 주인 확인이 먼저 → 금액을 바꿔 보내도 주문이 있는지 알 수 없음
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("toss-test-payment-key", 1L, 999L);
        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));

        NotFoundException e = assertThrows(NotFoundException.class, () -> orderService.authTossPayment(2L, request));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ORDER_NOT_FOUND);
    }

    @Test
    void authTossPayment_tossErrorObjectExceptionTest(){
        TossPaymentRequestDTO tossPaymentRequestDTO = new TossPaymentRequestDTO(
                "toss-test-payment-key",
                1L,
                20260901L
        );
        
        TossResponse tossResponse = mock(TossError.class);

        User existUser = User.builder()
                .email("qwer1234@gmail.com")
                .logInPassword("encodedPassword")
                .name("김민준")
                .role("USER")
                .phoneNumber("01011111111")
                .birthday(LocalDate.of(2026, 8, 27))
                .build();

        OrderItem orderItem = OrderItem.builder()
                .productId(1L)
                .curOrderItemPrice(20260901L)
                .quantity(1L)
                .build();

        Order existOrder = Order.builder()
                        .user(existUser)
                        .orderStatus(OrderStatus.PENDING)
                        .orderItemList(List.of(orderItem))
                        .build();

        ReflectionTestUtils.setField(existUser, "userId", 1L);
        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.confirm(tossPaymentRequestDTO)).thenReturn(tossResponse);

        assertThrows(PaymentException.class, () -> orderService.authTossPayment(1L, tossPaymentRequestDTO));
        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.FAILED);
        verify(productRepository).increaseStock(1L, 1L);
    }

    @Test
    void authTossPayment_amountUnmatchedExceptionTest(){
        TossPaymentRequestDTO tossPaymentRequestDTO = new TossPaymentRequestDTO(
                "toss-test-payment-key",
                1L,
                2026090101L
        );
        
        User existUser = User.builder()
                .email("qwer1234@gmail.com")
                .logInPassword("encodedPassword")
                .name("김민준")
                .role("USER")
                .phoneNumber("01011111111")
                .birthday(LocalDate.of(2026, 8, 27))
                .build();

        OrderItem orderItem = OrderItem.builder()
                .productId(1L)
                .curOrderItemPrice(20260901L)
                .quantity(1L)
                .build();

        Order existOrder = Order.builder()
                .user(existUser)
                .orderStatus(OrderStatus.PENDING)
                .orderItemList(List.of(orderItem))
                .build();
        
        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));
        
        ReflectionTestUtils.setField(existUser, "userId", 1L);
        assertThrows(UnmatchedPriceException.class, () -> orderService.authTossPayment(1L, tossPaymentRequestDTO));
    }

    @Test
    void getOrders_successTest(){
        User existUser = User.builder()
                .email("qwer1234@gmail.com")
                .logInPassword("encodedPassword")
                .name("김민준")
                .role("USER")
                .phoneNumber("01011111111")
                .birthday(LocalDate.of(2026, 8, 27))
                .build();

        OrderItem orderItem = new OrderItem(
                1L,
                20260901L,
                1L
        );

        Order existOrder = Order.builder()
                        .user(existUser)
                        .orderItemList(List.of(orderItem))
                        .orderStatus(OrderStatus.PENDING)
                        .build();

        when(orderRepository.findAll()).thenReturn(List.of(existOrder));

        List<OrderResponseDTO> resultList = orderService.getOrders();
        OrderResponseDTO result = resultList.getFirst();

        assertThat(result.getTotalOrderPrice()).isEqualTo(20260901L);
        assertThat(result.getOrderItemResponseDTOList().getFirst().getCurOrderItemPrice()).isEqualTo(20260901L);
        assertThat(result.getOrderItemResponseDTOList().getFirst().getTotalOrderItemPrice()).isEqualTo(20260901L);
        assertThat(result.getOrderItemResponseDTOList().getFirst().getQuantity()).isEqualTo(1L);
    }

    @Test
    void getOrdersWithUserId_successTest(){
        User existUser = User.builder()
                .email("qwer1234@gmail.com")
                .logInPassword("encodedPassword")
                .name("김민준")
                .role("USER")
                .phoneNumber("01011111111")
                .birthday(LocalDate.of(2026, 8, 27))
                .build();

        OrderItem orderItem = new OrderItem(
                1L,
                20260901L,
                1L
        );

        Order existOrder = Order.builder()
                .user(existUser)
                .orderItemList(List.of(orderItem))
                .orderStatus(OrderStatus.PENDING)
                .build();
        LocalDateTime orderedAt = LocalDateTime.of(2026, 9, 1, 12, 0);
        ReflectionTestUtils.setField(existOrder, "createdAt", orderedAt);

        when(userRepository.findById(1L)).thenReturn(Optional.of(existUser));
        when(orderRepository.findByUser_UserIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(existOrder));

        List<OrderResponseDTO> resultList = orderService.getOrdersWithUserId(1L);
        OrderResponseDTO result = resultList.getFirst();
        
        assertThat(result.getTotalOrderPrice()).isEqualTo(20260901L);
        assertThat(result.getCreatedAt()).isEqualTo(orderedAt.toInstant(ZoneOffset.UTC));
        assertThat(result.getOrderItemResponseDTOList().getFirst().getCurOrderItemPrice()).isEqualTo(20260901L);
        assertThat(result.getOrderItemResponseDTOList().getFirst().getTotalOrderItemPrice()).isEqualTo(20260901L);
        assertThat(result.getOrderItemResponseDTOList().getFirst().getQuantity()).isEqualTo(1L);
    }

    @Test
    void getOrdersWithUserId_userNotFoundExceptionTest(){
        when(userRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> orderService.getOrdersWithUserId(999L));
    }
    
    @Test
    void getOrderWithUserId_successTest(){
        User existUser = User.builder()
                .email("qwer1234@gmail.com")
                .logInPassword("encodedPassword")
                .name("김민준")
                .role("USER")
                .phoneNumber("01011111111")
                .birthday(LocalDate.of(2026, 8, 27))
                .build();

        OrderItem orderItem = new OrderItem(
                1L,
                20260901L,
                1L
        );

        Order existOrder = Order.builder()
                .user(existUser)
                .orderItemList(List.of(orderItem))
                .orderStatus(OrderStatus.PENDING)
                .build();

        ReflectionTestUtils.setField(existOrder, "orderId", 1L);

        when(orderRepository.findByOrderIdAndUser_UserId(1L, 1L)).thenReturn(Optional.of(existOrder));

        OrderResponseDTO result = orderService.getOrderWithUserId(1L, 1L);

        assertThat(result.getTotalOrderPrice()).isEqualTo(20260901L);
        assertThat(result.getOrderItemResponseDTOList().getFirst().getCurOrderItemPrice()).isEqualTo(20260901L);
        assertThat(result.getOrderItemResponseDTOList().getFirst().getTotalOrderItemPrice()).isEqualTo(20260901L);
        assertThat(result.getOrderItemResponseDTOList().getFirst().getQuantity()).isEqualTo(1L);
    }
    
    @Test
    void getOrderWithUserId_orderNotFoundExceptionTest(){
        // 다른 사용자(999)가 1번 주문을 조회하면 404
        when(orderRepository.findByOrderIdAndUser_UserId(1L, 999L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> orderService.getOrderWithUserId(999L, 1L));
    }

    @Test
    void patchOrder_successTest(){
        User existUser = User.builder()
                .email("qwer1234@gmail.com")
                .logInPassword("encodedPassword")
                .name("김민준")
                .role("USER")
                .phoneNumber("01011111111")
                .birthday(LocalDate.of(2026, 8, 27))
                .build();

        ReflectionTestUtils.setField(existUser, "userId", 1L);

        OrderItem orderItem = new OrderItem(
                1L,
                20260901L,
                1L
        );

        Order existOrder = Order.builder()
                .user(existUser)
                .orderItemList(List.of(orderItem))
                .orderStatus(OrderStatus.PENDING)
                .build();

        OrderItemUpdateDTO orderItemUpdateDTO = new OrderItemUpdateDTO(
                1L,
                3L
        );

        OrderUpdateDTO orderUpdateDTO = new OrderUpdateDTO(List.of(orderItemUpdateDTO));

        when(orderRepository.findByOrderIdAndUserIdForUpdate(1L, 1L)).thenReturn(Optional.of(existOrder));
        when(productRepository.decreaseStock(1L, 2L)).thenReturn(1);

        OrderResponseDTO result = orderService.patchOrder(1L, 1L, orderUpdateDTO);

        // 늘어난 수량(1 → 3)만큼만 재고 차감
        verify(productRepository).decreaseStock(1L, 2L);
        // 가격은 주문 시점 가격 유지, 수량만 변경
        assertThat(result.getTotalOrderPrice()).isEqualTo(20260901L * 3L);
        assertThat(result.getOrderItemResponseDTOList().getFirst().getCurOrderItemPrice()).isEqualTo(20260901L);
        assertThat(result.getOrderItemResponseDTOList().getFirst().getTotalOrderItemPrice()).isEqualTo(20260901L * 3L);
        assertThat(result.getOrderItemResponseDTOList().getFirst().getQuantity()).isEqualTo(3L);
    }

    @Test
    void patchOrder_decreaseQuantityRestoresStockTest(){
        Order existOrder = Order.builder()
                .user(createUser())
                .orderItemList(List.of(new OrderItem(1L, 1000L, 5L)))
                .orderStatus(OrderStatus.PENDING)
                .build();

        when(orderRepository.findByOrderIdAndUserIdForUpdate(1L, 1L)).thenReturn(Optional.of(existOrder));

        orderService.patchOrder(1L, 1L, new OrderUpdateDTO(List.of(new OrderItemUpdateDTO(1L, 2L))));

        verify(productRepository).increaseStock(1L, 3L);
        verify(productRepository, never()).decreaseStock(anyLong(), anyLong());
    }

    @Test
    void patchOrder_increaseQuantityOutOfStockTest(){
        Order existOrder = Order.builder()
                .user(createUser())
                .orderItemList(List.of(new OrderItem(1L, 1000L, 1L)))
                .orderStatus(OrderStatus.PENDING)
                .build();

        when(orderRepository.findByOrderIdAndUserIdForUpdate(1L, 1L)).thenReturn(Optional.of(existOrder));
        when(productRepository.decreaseStock(1L, 9L)).thenReturn(0);

        assertThrows(OutOfStockException.class,
                () -> orderService.patchOrder(1L, 1L, new OrderUpdateDTO(List.of(new OrderItemUpdateDTO(1L, 10L)))));
    }

    @Test
    void patchOrder_notPendingExceptionTest(){
        Order existOrder = Order.builder()
                .user(createUser())
                .orderItemList(List.of(new OrderItem(1L, 1000L, 1L)))
                .orderStatus(OrderStatus.PAID)
                .build();

        OrderUpdateDTO orderUpdateDTO = new OrderUpdateDTO(List.of(new OrderItemUpdateDTO(1L, 3L)));

        when(orderRepository.findByOrderIdAndUserIdForUpdate(1L, 1L)).thenReturn(Optional.of(existOrder));

        assertThrows(InvalidOrderStatusException.class, () -> orderService.patchOrder(1L, 1L, orderUpdateDTO));
        assertThat(existOrder.getOrderItemList().getFirst().getQuantity()).isEqualTo(1L);
    }

    @Test
    void patchOrder_orderNotFoundExceptionTest(){
        OrderItemUpdateDTO orderItemUpdateDTO = new OrderItemUpdateDTO(
                1L,
                3L
        );

        OrderUpdateDTO orderUpdateDTO = new OrderUpdateDTO(List.of(orderItemUpdateDTO));

        when(orderRepository.findByOrderIdAndUserIdForUpdate(999L, 999L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> orderService.patchOrder(999L, 999L, orderUpdateDTO));
    }

    @Test
    void patchOrder_otherUsersOrderTest(){
        OrderUpdateDTO orderUpdateDTO = new OrderUpdateDTO(List.of(new OrderItemUpdateDTO(1L, 3L)));

        when(orderRepository.findByOrderIdAndUserIdForUpdate(1L, 999L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> orderService.patchOrder(999L, 1L, orderUpdateDTO));
    }

    private Order paidOrder(){
        Order order = pendingOrder();
        order.completePayment("pk-1");
        return order;
    }

    @Test
    void cancelOrder_pendingCancelsAndRestoresStockTest(){
        Order existOrder = pendingOrder();

        when(orderRepository.findByOrderIdAndUserIdForUpdate(1L, 1L)).thenReturn(Optional.of(existOrder));

        OrderResponseDTO result = orderService.cancelOrder(1L, 1L, null);

        assertThat(result.getOrderStatus()).isEqualTo(OrderStatus.CANCELED);
        verify(productRepository).increaseStock(1L, 1L);
        // 결제 전이라 토스 호출 없음
        verifyNoInteractions(tossClient);
    }

    @Test
    void cancelOrder_paidRefundsWithTossTest(){
        Order existOrder = paidOrder();

        Payment canceled = tossPayment("CANCELED");

        when(orderRepository.findByOrderIdAndUserIdForUpdate(1L, 1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.cancel(eq("pk-1"), eq("단순 변심"), eq("cancel-" + existOrder.getOrderUid())))
                .thenReturn(canceled);

        OrderResponseDTO result = orderService.cancelOrder(1L, 1L, "단순 변심");

        assertThat(result.getOrderStatus()).isEqualTo(OrderStatus.CANCELED);
        verify(productRepository).increaseStock(1L, 1L);
    }

    @Test
    void cancelOrder_paidWithoutReasonUsesDefaultTest(){
        Order existOrder = paidOrder();

        Payment canceled = tossPayment("CANCELED");

        when(orderRepository.findByOrderIdAndUserIdForUpdate(1L, 1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.cancel(eq("pk-1"), eq("고객 요청에 의한 주문 취소"), any())).thenReturn(canceled);

        orderService.cancelOrder(1L, 1L, " ");

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.CANCELED);
    }

    @Test
    void cancelOrder_tossRejected_keepsPaidTest(){
        Order existOrder = paidOrder();

        when(orderRepository.findByOrderIdAndUserIdForUpdate(1L, 1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.cancel(any(), any(), any())).thenReturn(new TossError("NOT_CANCELABLE_PAYMENT", "취소 할 수 없는 결제 입니다."));

        PaymentException e = assertThrows(PaymentException.class, () -> orderService.cancelOrder(1L, 1L, null));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PAYMENT_CANCEL_FAILED);
        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAID);
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void cancelOrder_unexpectedTossStatus_keepsPaidTest(){
        Order existOrder = paidOrder();
        Payment partial = tossPayment("PARTIAL_CANCELED");

        when(orderRepository.findByOrderIdAndUserIdForUpdate(1L, 1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.cancel(any(), any(), any())).thenReturn(partial);

        assertThrows(PaymentException.class, () -> orderService.cancelOrder(1L, 1L, null));
        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAID);
    }

    @Test
    void cancelOrder_tossNoResponse_keepsCancelingTest(){
        Order existOrder = paidOrder();

        when(orderRepository.findByOrderIdAndUserIdForUpdate(1L, 1L)).thenReturn(Optional.of(existOrder));
        when(orderRepository.findByOrderIdAndUser_UserId(1L, 1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.cancel(any(), any(), any())).thenThrow(new ResourceAccessException("Read timed out"));

        OrderResponseDTO result = orderService.cancelOrder(1L, 1L, null);

        // 환불됐는지 알 수 없음 → 실패로 단정하지 않고 CANCELING 유지, 재고도 그대로
        assertThat(result.getOrderStatus()).isEqualTo(OrderStatus.CANCELING);
        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.CANCELING);
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void cancelOrder_tossNoResponseThenRecoveryFindsRefund_restoresStockOnceTest(){
        Order existOrder = paidOrder();
        Payment canceled = tossPayment("CANCELED");

        when(orderRepository.findByOrderIdAndUserIdForUpdate(1L, 1L)).thenReturn(Optional.of(existOrder));
        when(orderRepository.findByOrderIdAndUser_UserId(1L, 1L)).thenReturn(Optional.of(existOrder));
        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.cancel(any(), any(), any())).thenThrow(new ResourceAccessException("Read timed out"));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(canceled);

        orderService.cancelOrder(1L, 1L, null);
        orderService.recoverStaleCancel(1L);
        orderService.recoverStaleCancel(1L);

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.CANCELED);
        verify(productRepository, times(1)).increaseStock(1L, 1L);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void cancelOrder_tossNoResponse_doesNotLogPaymentKeyTest(CapturedOutput output){
        Order existOrder = pendingOrder();
        existOrder.completePayment("secret-payment-key-CCC333");

        when(orderRepository.findByOrderIdAndUserIdForUpdate(1L, 1L)).thenReturn(Optional.of(existOrder));
        when(orderRepository.findByOrderIdAndUser_UserId(1L, 1L)).thenReturn(Optional.of(existOrder));
        // RestClient의 I/O 오류 메시지에는 paymentKey가 든 요청 URL이 포함됨 (TossClientTest에서 확인)
        when(tossClient.cancel(any(), any(), any())).thenThrow(new ResourceAccessException(
                "I/O error on POST request for \"https://api.tosspayments.com/v1/payments/secret-payment-key-CCC333/cancel\": Read timed out",
                new SocketTimeoutException("Read timed out")));

        orderService.cancelOrder(1L, 1L, null);

        assertThat(output.getAll().lines()).anySatisfy(line -> assertThat(line)
                .contains("WARN", "keep CANCELING", "orderUid=" + existOrder.getOrderUid(), "Read timed out"));
        assertThat(output.getAll()).doesNotContain("secret-payment-key-CCC333");
    }

    @Test
    void cancelOrder_alreadyCanceledTest(){
        Order existOrder = pendingOrder();
        existOrder.cancel();

        when(orderRepository.findByOrderIdAndUserIdForUpdate(1L, 1L)).thenReturn(Optional.of(existOrder));

        assertThrows(InvalidOrderStatusException.class, () -> orderService.cancelOrder(1L, 1L, null));
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void cancelOrder_otherUsersOrderTest(){
        when(orderRepository.findByOrderIdAndUserIdForUpdate(1L, 999L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> orderService.cancelOrder(999L, 1L, null));
    }

    @Test
    void expireIfStale_noPaymentAtToss_expiresAndRestoresStockTest(){
        Order existOrder = pendingOrder();

        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid()))
                .thenReturn(new TossError("NOT_FOUND_PAYMENT", "존재하지 않는 결제 정보 입니다."));

        orderService.expireIfStale(1L);

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.EXPIRED);
        verify(productRepository).increaseStock(1L, 1L);
    }

    @Test
    void expireIfStale_tossAborted_expiresTest(){
        Order existOrder = pendingOrder();
        Payment aborted = tossPayment("ABORTED");

        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(aborted);

        orderService.expireIfStale(1L);

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.EXPIRED);
        verify(productRepository).increaseStock(1L, 1L);
    }

    @Test
    void expireIfStale_tossDone_completesPaymentTest(){
        Order existOrder = pendingOrder();
        Payment done = tossPayment("DONE");
        when(done.paymentKey()).thenReturn("pk-late");
        when(done.totalAmount()).thenReturn(1000L);

        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(done);

        orderService.expireIfStale(1L);

        // 승인 응답만 유실됐던 주문 → 만료가 아니라 결제 완료로 복구
        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAID);
        assertThat(existOrder.getPaymentKey()).isEqualTo("pk-late");
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void expireIfStale_tossInProgress_keepsPendingTest(){
        Order existOrder = pendingOrder();
        Payment inProgress = tossPayment("IN_PROGRESS");

        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(inProgress);

        orderService.expireIfStale(1L);

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PENDING);
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void expireIfStale_lookupFails_keepsPendingTest(){
        Order existOrder = pendingOrder();

        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenThrow(new ResourceAccessException("timeout"));

        orderService.expireIfStale(1L);

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PENDING);
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void expireIfStale_alreadyPaid_skipsTest(){
        Order existOrder = paidOrder();

        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));

        orderService.expireIfStale(1L);

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAID);
        verifyNoInteractions(tossClient);
    }

    // 방금 승인을 시작한 PAYING 주문은 createdAt 기준 만료(expireIfStale)가 건드리지 않음 (버그 B 방지)
    @Test
    void expireIfStale_payingOrder_skipsWithoutTossCallTest(){
        Order existOrder = pendingOrder();
        existOrder.startPayment();

        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));

        orderService.expireIfStale(1L);

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAYING);
        verifyNoInteractions(tossClient, productRepository);
    }

    private Order payingOrder(){
        Order order = pendingOrder();
        order.startPayment();
        return order;
    }

    @Test
    void recoverStalePaying_tossDone_completesPaymentTest(){
        Order existOrder = payingOrder();
        Payment done = donePayment("pk-recovered");

        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(done);

        orderService.recoverStalePaying(1L);

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAID);
        assertThat(existOrder.getPaymentKey()).isEqualTo("pk-recovered");
        verify(cartRepository, times(1)).findByUserId(1L);
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void recoverStalePaying_tossNotFound_expiresAndRestoresStockTest(){
        Order existOrder = payingOrder();

        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid()))
                .thenReturn(new TossError("NOT_FOUND_PAYMENT", "존재하지 않는 결제 정보 입니다."));

        orderService.recoverStalePaying(1L);

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.EXPIRED);
        verify(productRepository, times(1)).increaseStock(1L, 1L);
    }

    @Test
    void recoverStalePaying_tossAborted_expiresAndRestoresStockTest(){
        Order existOrder = payingOrder();
        Payment aborted = tossPayment("ABORTED");

        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(aborted);

        orderService.recoverStalePaying(1L);

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.EXPIRED);
        verify(productRepository, times(1)).increaseStock(1L, 1L);
    }

    @Test
    void recoverStalePaying_inProgressOrLookupError_keepsPayingTest(){
        Order existOrder = payingOrder();
        Payment inProgress = tossPayment("IN_PROGRESS");

        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid()))
                .thenReturn(inProgress)
                .thenThrow(new ResourceAccessException("timeout"))
                .thenReturn(new TossError("UNKNOWN", "error"));

        orderService.recoverStalePaying(1L);
        orderService.recoverStalePaying(1L);
        orderService.recoverStalePaying(1L);

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAYING);
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void recoverStalePaying_notPaying_skipsWithoutTossCallTest(){
        Order existOrder = pendingOrder();

        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));

        orderService.recoverStalePaying(1L);

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PENDING);
        verifyNoInteractions(tossClient, productRepository);
    }

    @Test
    void authTossPayment_alreadyPayingRejectedTest(){
        Order existOrder = pendingOrder();
        existOrder.startPayment();
        TossPaymentRequestDTO request = new TossPaymentRequestDTO("pk-1", 1L, 1000L);

        when(orderRepository.findByOrderUidForUpdate(1L)).thenReturn(Optional.of(existOrder));

        assertThrows(InvalidOrderStatusException.class, () -> orderService.authTossPayment(1L, request));
        verifyNoInteractions(tossClient);
    }

    @Test
    void cancelOrder_alreadyCancelingRejectedTest(){
        Order existOrder = paidOrder();
        existOrder.startCancel();

        when(orderRepository.findByOrderIdAndUserIdForUpdate(1L, 1L)).thenReturn(Optional.of(existOrder));

        assertThrows(InvalidOrderStatusException.class, () -> orderService.cancelOrder(1L, 1L, null));
        verifyNoInteractions(tossClient);
    }

    @Test
    void deleteOrder_successTest(){
        User existUser = User.builder()
                .email("qwer1234@gmail.com")
                .logInPassword("encodedPassword")
                .name("김민준")
                .role("USER")
                .phoneNumber("01011111111")
                .birthday(LocalDate.of(2026, 8, 27))
                .build();

        OrderItem orderItem = OrderItem.builder()
                .productId(1L)
                .quantity(1L)
                .curOrderItemPrice(20260901L)
                .build();

        Order existOrder = Order.builder()
                .user(existUser)
                .orderItemList(List.of(orderItem))
                .orderStatus(OrderStatus.PENDING)
                .build();

        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existOrder));

        orderService.deleteOrder(1L);

        verify(orderRepository).deleteById(1L);
        // 결제 전(PENDING) 주문 삭제 시 재고 복구
        verify(productRepository).increaseStock(1L, 1L);
    }

    @Test
    void deleteOrder_paidOrderKeepsStockTest(){
        Order existOrder = Order.builder()
                .user(createUser())
                .orderItemList(List.of(new OrderItem(1L, 1000L, 1L)))
                .orderStatus(OrderStatus.PENDING)
                .build();
        existOrder.completePayment("test-payment-key");

        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existOrder));

        orderService.deleteOrder(1L);

        verify(orderRepository).deleteById(1L);
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void deleteOrder_orderNotFoundExceptionTest(){
        when(orderRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> orderService.deleteOrder(999L));
    }

    private Order cancelingOrder(){
        Order order = paidOrder();
        order.startCancel();
        return order;
    }

    @Test
    void recoverStaleCancel_tossCanceled_cancelsAndRestoresStockTest(){
        Order existOrder = cancelingOrder();
        Payment canceled = tossPayment("CANCELED");

        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(canceled);

        orderService.recoverStaleCancel(1L);

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.CANCELED);
        verify(productRepository).increaseStock(1L, 1L);
    }

    @Test
    void recoverStaleCancel_tossDone_revertsToPaidTest(){
        Order existOrder = cancelingOrder();
        Payment done = tossPayment("DONE");

        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(done);

        orderService.recoverStaleCancel(1L);

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAID);
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void recoverStaleCancel_unexpectedStatus_keepsCancelingTest(){
        Order existOrder = cancelingOrder();
        Payment partial = tossPayment("PARTIAL_CANCELED");

        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid())).thenReturn(partial);

        orderService.recoverStaleCancel(1L);

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.CANCELING);
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void recoverStaleCancel_lookupError_keepsCancelingTest(){
        Order existOrder = cancelingOrder();

        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));
        when(tossClient.getPaymentByOrderId(existOrder.getOrderUid()))
                .thenThrow(new ResourceAccessException("timeout"))
                .thenReturn(new TossError("UNKNOWN", "error"));

        orderService.recoverStaleCancel(1L);
        orderService.recoverStaleCancel(1L);

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.CANCELING);
        verify(productRepository, never()).increaseStock(anyLong(), anyLong());
    }

    @Test
    void recoverStaleCancel_notCanceling_skipsTest(){
        Order existOrder = paidOrder();

        when(orderRepository.findById(1L)).thenReturn(Optional.of(existOrder));

        orderService.recoverStaleCancel(1L);

        assertThat(existOrder.getOrderStatus()).isEqualTo(OrderStatus.PAID);
        verifyNoInteractions(tossClient);
    }
}
