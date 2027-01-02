package com.shopping_mall_api.repository;

import com.shopping_mall_api.dto.order.OrderResponseDTO;
import com.shopping_mall_api.dto.payment.toss.TossPaymentRequestDTO;
import com.shopping_mall_api.dto.payment.toss.response.Payment;
import com.shopping_mall_api.dto.payment.toss.response.TossError;
import com.shopping_mall_api.dto.product.productDetail.ProductDetailCreateDTO;
import com.shopping_mall_api.dto.order.OrderUpdateDTO;
import com.shopping_mall_api.dto.order.orderItem.OrderItemUpdateDTO;
import com.shopping_mall_api.entity.order.Order;
import com.shopping_mall_api.entity.order.OrderItem;
import com.shopping_mall_api.entity.order.OrderStatus;
import com.shopping_mall_api.entity.product.Product;
import com.shopping_mall_api.entity.user.User;
import com.shopping_mall_api.global.client.toss.TossClient;
import com.shopping_mall_api.global.config.JpaAuditingConfig;
import com.shopping_mall_api.global.exception.ErrorCode;
import com.shopping_mall_api.global.exception.InvalidOrderStatusException;
import com.shopping_mall_api.global.exception.PaymentException;
import com.shopping_mall_api.global.exception.UnmatchedPriceException;
import com.shopping_mall_api.repository.order.OrderRepository;
import com.shopping_mall_api.repository.product.ProductRepository;
import com.shopping_mall_api.repository.user.UserRepository;
import com.shopping_mall_api.service.order.OrderService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// Toss 외부 API 호출 시 DB 트랜잭션이 실제로 열려 있지 않음(커넥션·행 락 미점유)과
// 중간 상태(PAYING·CANCELING) 커밋 및 최종 상태 반영을 실제 JPA/트랜잭션 환경에서 검증
@DataJpaTest
@Import({JpaAuditingConfig.class, OrderService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OrderPaymentTransactionTest {
    @Autowired private OrderService orderService;
    @Autowired private OrderRepository orderRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private ProductRepository productRepository;

    @MockBean private TossClient tossClient;

    @AfterEach
    void cleanUp(){
        orderRepository.deleteAll();
        productRepository.deleteAll();
        userRepository.deleteAll();
    }

    private User saveUser(String email){
        return userRepository.save(User.builder()
                .email(email)
                .logInPassword("encoded")
                .name("김민준")
                .role("USER")
                .phoneNumber("01011111111")
                .birthday(LocalDate.of(2000, 1, 1))
                .build());
    }

    private Product saveProduct(long stock){
        return productRepository.save(Product.builder()
                .name("감자")
                .price(1000L)
                .stock(stock)
                .productDetailCreateDTOList(List.of(ProductDetailCreateDTO.builder().detail("detail").build()))
                .build());
    }

    private Order savePendingOrder(User user, Product product){
        return orderRepository.save(Order.builder()
                .user(user)
                .orderItemList(List.of(new OrderItem(product.getProductId(), product.getName(), product.getPrice(), 1L)))
                .orderStatus(OrderStatus.PENDING)
                .build());
    }

    @Test
    void authTossPayment_unknownApprovalKeepsPaying_blocksMutationAndRecoversToPaid(){
        User user = saveUser("pay-uncertain@gmail.com");
        Product product = saveProduct(9L);
        Order saved = savePendingOrder(user, product);
        Payment done = paymentWithStatus("DONE");
        when(done.paymentKey()).thenReturn("pk-uncertain-1");
        when(done.totalAmount()).thenReturn(1000L);

        when(tossClient.confirm(any())).thenThrow(new ResourceAccessException("Read timed out"));
        when(tossClient.getPaymentByOrderId(saved.getOrderUid()))
                .thenThrow(new ResourceAccessException("Connect timed out"))
                .thenReturn(done);

        PaymentException ex = assertThrows(PaymentException.class, () -> orderService.authTossPayment(user.getUserId(),
                new TossPaymentRequestDTO("pk-uncertain-1", saved.getOrderUid(), 1000L)));
        assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.TOSS_SERVER_ERROR);
        assertThat(orderRepository.findById(saved.getOrderId()).orElseThrow().getOrderStatus())
                .isEqualTo(OrderStatus.PAYING);

        // PAYING 유지 중에는 수량 변경·취소·삭제·재승인이 모두 차단됨
        assertThrows(InvalidOrderStatusException.class, () -> orderService.patchOrder(user.getUserId(), saved.getOrderId(),
                new OrderUpdateDTO(List.of(new OrderItemUpdateDTO(product.getProductId(), 3L)))));
        assertThrows(InvalidOrderStatusException.class,
                () -> orderService.cancelOrder(user.getUserId(), saved.getOrderId(), null));
        assertThrows(InvalidOrderStatusException.class,
                () -> orderService.deleteOrder(saved.getOrderId()));

        // updatedAt 기준 10분이 지나기 전에는 복구 대상 제외, 지나면 포함
        assertThat(orderService.findStalePayingOrderIds(LocalDateTime.now().minusMinutes(10), 100))
                .doesNotContain(saved.getOrderId());
        assertThat(orderService.findStalePayingOrderIds(LocalDateTime.now().plusMinutes(1), 100))
                .contains(saved.getOrderId());

        orderService.recoverStalePaying(saved.getOrderId());

        Order updated = orderRepository.findById(saved.getOrderId()).orElseThrow();
        assertThat(updated.getOrderStatus()).isEqualTo(OrderStatus.PAID);
        assertThat(updated.getPaymentKey()).isEqualTo("pk-uncertain-1");
        assertThat(productRepository.findById(product.getProductId()).orElseThrow().getStock()).isEqualTo(9L);
    }

    @Test
    void authTossPayment_quantityRaisedWhilePending_doesNotCompleteWithOldPaidAmount(){
        User user = saveUser("pay-amount@gmail.com");
        Product product = saveProduct(9L);
        Order saved = savePendingOrder(user, product);
        Payment done = paymentWithStatus("DONE");
        when(done.paymentKey()).thenReturn("pk-amount-1");
        when(done.totalAmount()).thenReturn(1000L);

        // 결제창에서 1000원 결제가 처리된 뒤 승인 전 다른 탭에서 수량을 3개로 늘림(주문 금액 3000)
        orderService.patchOrder(user.getUserId(), saved.getOrderId(),
                new OrderUpdateDTO(List.of(new OrderItemUpdateDTO(product.getProductId(), 3L))));

        when(tossClient.confirm(any()))
                .thenReturn(new TossError("ALREADY_PROCESSED_PAYMENT", "이미 처리된 결제 입니다."));
        when(tossClient.getPaymentByOrderId(saved.getOrderUid())).thenReturn(done);

        assertThrows(UnmatchedPriceException.class, () -> orderService.authTossPayment(user.getUserId(),
                new TossPaymentRequestDTO("pk-amount-1", saved.getOrderUid(), 3000L)));

        // 복구 스케줄러도 금액 불일치 주문을 PAID나 EXPIRED로 바꾸지 않고 PAYING에 붙잡아 둠
        orderService.recoverStalePaying(saved.getOrderId());

        Order updated = orderRepository.findById(saved.getOrderId()).orElseThrow();
        assertThat(updated.getOrderStatus()).isEqualTo(OrderStatus.PAYING);
        assertThat(updated.getPaymentKey()).isNull();
        assertThat(updated.getTotalOrderPrice()).isEqualTo(3000L);
        assertThat(productRepository.findById(product.getProductId()).orElseThrow().getStock()).isEqualTo(7L);
    }

    @Test
    void authTossPayment_recoveryCommitsPaidDuringConfirm_returnsSuccess(){
        User user = saveUser("pay-race@gmail.com");
        Product product = saveProduct(9L);
        Order saved = savePendingOrder(user, product);
        Payment done = paymentWithStatus("DONE");
        when(done.paymentKey()).thenReturn("pk-race-1");
        when(done.totalAmount()).thenReturn(1000L);
        when(tossClient.getPaymentByOrderId(saved.getOrderUid())).thenReturn(done);

        // 승인 응답을 기다리는 사이 PAYING 복구 스케줄러가 자기 트랜잭션으로 PAID를 커밋
        when(tossClient.confirm(any())).thenAnswer(invocation -> {
            orderService.recoverStalePaying(saved.getOrderId());
            return mock(Payment.class);
        });

        orderService.authTossPayment(user.getUserId(), new TossPaymentRequestDTO("pk-race-1", saved.getOrderUid(), 1000L));

        Order updated = orderRepository.findById(saved.getOrderId()).orElseThrow();
        assertThat(updated.getOrderStatus()).isEqualTo(OrderStatus.PAID);
        assertThat(updated.getPaymentKey()).isEqualTo("pk-race-1");
        assertThat(productRepository.findById(product.getProductId()).orElseThrow().getStock()).isEqualTo(9L);
    }

    @Test
    void recoverStalePaying_unpaidAtToss_callsTossOutsideTxAndRestoresStockOnce(){
        User user = saveUser("recover-paying-unpaid@gmail.com");
        Product product = saveProduct(9L);
        Order saved = savePendingOrder(user, product);
        saved.startPayment();
        orderRepository.save(saved);

        AtomicBoolean txActiveDuringHttp = new AtomicBoolean(true);
        when(tossClient.getPaymentByOrderId(saved.getOrderUid())).thenAnswer(invocation -> {
            txActiveDuringHttp.set(TransactionSynchronizationManager.isActualTransactionActive());
            return new TossError("NOT_FOUND_PAYMENT", "존재하지 않는 결제 정보 입니다.");
        });

        orderService.recoverStalePaying(saved.getOrderId());
        orderService.recoverStalePaying(saved.getOrderId());

        assertThat(txActiveDuringHttp.get()).isFalse();
        assertThat(orderRepository.findById(saved.getOrderId()).orElseThrow().getOrderStatus())
                .isEqualTo(OrderStatus.EXPIRED);
        assertThat(productRepository.findById(product.getProductId()).orElseThrow().getStock())
                .isEqualTo(10L);
    }

    @Test
    void recoverStalePaying_otherRecoveryFinishesDuringLookup_doesNotRestoreStockTwice(){
        User user = saveUser("recover-paying-race@gmail.com");
        Product product = saveProduct(9L);
        Order saved = savePendingOrder(user, product);
        saved.startPayment();
        orderRepository.save(saved);
        Payment aborted = paymentWithStatus("ABORTED");
        AtomicBoolean finishedByOther = new AtomicBoolean(false);

        when(tossClient.getPaymentByOrderId(saved.getOrderUid())).thenAnswer(invocation -> {
            if(finishedByOther.compareAndSet(false, true)){
                orderService.recoverStalePaying(saved.getOrderId());
            }
            return aborted;
        });

        orderService.recoverStalePaying(saved.getOrderId());

        assertThat(orderRepository.findById(saved.getOrderId()).orElseThrow().getOrderStatus())
                .isEqualTo(OrderStatus.EXPIRED);
        assertThat(productRepository.findById(product.getProductId()).orElseThrow().getStock())
                .isEqualTo(10L);
    }

    @Test
    void authTossPayment_callsTossOutsideTransaction_andCommitsPayingBeforeHttp(){
        User user = saveUser("pay-tx@gmail.com");
        Product product = saveProduct(10L);
        Order saved = savePendingOrder(user, product);

        AtomicBoolean txActiveDuringHttp = new AtomicBoolean(true);
        AtomicReference<OrderStatus> dbStatusDuringHttp = new AtomicReference<>();
        Payment approved = paymentWithStatus("DONE");
        when(approved.totalAmount()).thenReturn(1000L);

        when(tossClient.confirm(any())).thenAnswer(invocation -> {
            txActiveDuringHttp.set(TransactionSynchronizationManager.isActualTransactionActive());
            dbStatusDuringHttp.set(orderRepository.findById(saved.getOrderId()).orElseThrow().getOrderStatus());
            return approved;
        });

        orderService.authTossPayment(user.getUserId(), new TossPaymentRequestDTO("pk-tx-1", saved.getOrderUid(), 1000L));

        assertThat(txActiveDuringHttp.get()).isFalse();
        assertThat(dbStatusDuringHttp.get()).isEqualTo(OrderStatus.PAYING);

        Order updated = orderRepository.findById(saved.getOrderId()).orElseThrow();
        assertThat(updated.getOrderStatus()).isEqualTo(OrderStatus.PAID);
        assertThat(updated.getPaymentKey()).isEqualTo("pk-tx-1");
    }

    @Test
    void cancelOrder_callsTossOutsideTransaction_andKeepsCancelingOnNoResponse(){
        User user = saveUser("cancel-tx@gmail.com");
        Product product = saveProduct(9L);
        Order saved = savePendingOrder(user, product);
        saved.completePayment("pk-cancel-1");
        orderRepository.save(saved);

        AtomicBoolean txActiveDuringHttp = new AtomicBoolean(true);
        AtomicReference<OrderStatus> dbStatusDuringHttp = new AtomicReference<>();

        when(tossClient.cancel(anyString(), anyString(), anyString())).thenAnswer(invocation -> {
            txActiveDuringHttp.set(TransactionSynchronizationManager.isActualTransactionActive());
            dbStatusDuringHttp.set(orderRepository.findById(saved.getOrderId()).orElseThrow().getOrderStatus());
            throw new ResourceAccessException("Read timed out");
        });

        OrderResponseDTO response = orderService.cancelOrder(user.getUserId(), saved.getOrderId(), "단순 변심");

        assertThat(response.getOrderStatus()).isEqualTo(OrderStatus.CANCELING);
        assertThat(txActiveDuringHttp.get()).isFalse();
        assertThat(dbStatusDuringHttp.get()).isEqualTo(OrderStatus.CANCELING);
        assertThat(orderRepository.findById(saved.getOrderId()).orElseThrow().getOrderStatus())
                .isEqualTo(OrderStatus.CANCELING);

        // 복구 스케줄러 대상: 기준 시간(10분)이 지나기 전에는 제외, 지나면 포함
        assertThat(orderService.findStaleCancelingOrderIds(LocalDateTime.now().minusMinutes(10), 100))
                .doesNotContain(saved.getOrderId());
        assertThat(orderService.findStaleCancelingOrderIds(LocalDateTime.now().plusMinutes(1), 100))
                .contains(saved.getOrderId());

        Payment canceled = paymentWithStatus("CANCELED");
        when(tossClient.getPaymentByOrderId(saved.getOrderUid())).thenReturn(canceled);
        orderService.recoverStaleCancel(saved.getOrderId());
        orderService.recoverStaleCancel(saved.getOrderId());

        assertThat(orderRepository.findById(saved.getOrderId()).orElseThrow().getOrderStatus())
                .isEqualTo(OrderStatus.CANCELED);
        assertThat(productRepository.findById(product.getProductId()).orElseThrow().getStock()).isEqualTo(10L);
    }

    @Test
    void cancelOrder_tossRejected_commitsPaidAndKeepsStock(){
        User user = saveUser("cancel-rejected@gmail.com");
        Product product = saveProduct(9L);
        Order saved = savePendingOrder(user, product);
        saved.completePayment("pk-rejected-1");
        orderRepository.save(saved);

        when(tossClient.cancel(anyString(), anyString(), anyString()))
                .thenReturn(new TossError("NOT_CANCELABLE_PAYMENT", "취소 할 수 없는 결제 입니다."));

        PaymentException ex = assertThrows(PaymentException.class,
                () -> orderService.cancelOrder(user.getUserId(), saved.getOrderId(), null));

        assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PAYMENT_CANCEL_FAILED);
        assertThat(orderRepository.findById(saved.getOrderId()).orElseThrow().getOrderStatus())
                .isEqualTo(OrderStatus.PAID);
        assertThat(productRepository.findById(product.getProductId()).orElseThrow().getStock()).isEqualTo(9L);
    }

    // 일시 오류(PROVIDER_ERROR)·5xx는 환불됐는지 알 수 없음 → CANCELING으로 응답하고 복구 스케줄러가 확정
    @ParameterizedTest
    @CsvSource({
            "PROVIDER_ERROR, CANCELED, CANCELED, 10",
            "PROVIDER_ERROR, DONE, PAID, 9",
            "HTTP_500, CANCELED, CANCELED, 10",
            "HTTP_500, DONE, PAID, 9"
    })
    void cancelOrder_uncertainTossError_keepsCancelingUntilRecovery(String failure, String tossStatus,
                                                                    OrderStatus expected, long expectedStock){
        User user = saveUser("cancel-uncertain@gmail.com");
        Product product = saveProduct(9L);
        Order saved = savePendingOrder(user, product);
        saved.completePayment("pk-uncertain-1");
        orderRepository.save(saved);

        when(tossClient.cancel(anyString(), anyString(), anyString())).thenAnswer(invocation -> {
            if("HTTP_500".equals(failure)){
                throw new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR);
            }
            return new TossError(failure, "일시적인 오류가 발생했습니다.");
        });

        OrderResponseDTO response = orderService.cancelOrder(user.getUserId(), saved.getOrderId(), null);

        assertThat(response.getOrderStatus()).isEqualTo(OrderStatus.CANCELING);
        assertThat(orderRepository.findById(saved.getOrderId()).orElseThrow().getOrderStatus())
                .isEqualTo(OrderStatus.CANCELING);
        assertThat(productRepository.findById(product.getProductId()).orElseThrow().getStock()).isEqualTo(9L);

        Payment lookup = paymentWithStatus(tossStatus);
        when(tossClient.getPaymentByOrderId(saved.getOrderUid())).thenReturn(lookup);
        orderService.recoverStaleCancel(saved.getOrderId());
        orderService.recoverStaleCancel(saved.getOrderId());

        assertThat(orderRepository.findById(saved.getOrderId()).orElseThrow().getOrderStatus()).isEqualTo(expected);
        assertThat(productRepository.findById(product.getProductId()).orElseThrow().getStock()).isEqualTo(expectedStock);
    }

    // 이미 환불된 결제라는 응답은 환불 성공과 같음 → 취소 + 재고 복구 1회
    @ParameterizedTest
    @CsvSource({"ALREADY_CANCELED_PAYMENT", "ALREADY_REFUND_PAYMENT"})
    void cancelOrder_alreadyRefundedAtToss_cancelsAndRestoresStockOnce(String code){
        User user = saveUser("cancel-refunded@gmail.com");
        Product product = saveProduct(9L);
        Order saved = savePendingOrder(user, product);
        saved.completePayment("pk-refunded-1");
        orderRepository.save(saved);

        when(tossClient.cancel(anyString(), anyString(), anyString()))
                .thenReturn(new TossError(code, "이미 환불된 결제 입니다."));

        OrderResponseDTO response = orderService.cancelOrder(user.getUserId(), saved.getOrderId(), null);

        assertThat(response.getOrderStatus()).isEqualTo(OrderStatus.CANCELED);
        orderService.recoverStaleCancel(saved.getOrderId());
        assertThat(orderRepository.findById(saved.getOrderId()).orElseThrow().getOrderStatus())
                .isEqualTo(OrderStatus.CANCELED);
        assertThat(productRepository.findById(product.getProductId()).orElseThrow().getStock()).isEqualTo(10L);
    }

    @Test
    void expireIfStale_callsTossOutsideTransaction_andRestoresStock(){
        User user = saveUser("expire-tx@gmail.com");
        Product product = saveProduct(9L);
        Order saved = savePendingOrder(user, product);

        AtomicBoolean txActiveDuringHttp = new AtomicBoolean(true);

        when(tossClient.getPaymentByOrderId(saved.getOrderUid())).thenAnswer(invocation -> {
            txActiveDuringHttp.set(TransactionSynchronizationManager.isActualTransactionActive());
            return new TossError("NOT_FOUND_PAYMENT", "존재하지 않는 결제 정보 입니다.");
        });

        orderService.expireIfStale(saved.getOrderId());

        assertThat(txActiveDuringHttp.get()).isFalse();
        assertThat(orderRepository.findById(saved.getOrderId()).orElseThrow().getOrderStatus())
                .isEqualTo(OrderStatus.EXPIRED);
        assertThat(productRepository.findById(product.getProductId()).orElseThrow().getStock())
                .isEqualTo(10L);
    }

    // 환불 호출 도중 처리가 끊겨 TX2가 실행되지 않은 상황을 재현 (서버 종료 대신 처리하지 않는 예외 사용)
    private Order saveOrderStuckInCanceling(User user, Product product){
        Order saved = savePendingOrder(user, product);
        saved.completePayment("pk-stuck");
        orderRepository.save(saved);

        when(tossClient.cancel(anyString(), anyString(), anyString())).thenThrow(new IllegalStateException("interrupted"));
        assertThrows(IllegalStateException.class,
                () -> orderService.cancelOrder(user.getUserId(), saved.getOrderId(), null));

        assertThat(orderRepository.findById(saved.getOrderId()).orElseThrow().getOrderStatus())
                .isEqualTo(OrderStatus.CANCELING);
        return saved;
    }

    private Payment paymentWithStatus(String status){
        Payment payment = mock(Payment.class);
        when(payment.status()).thenReturn(status);
        return payment;
    }

    @Test
    void recoverStaleCancel_refundedAtToss_cancelsAndRestoresStockOnce(){
        User user = saveUser("recover-refunded@gmail.com");
        Product product = saveProduct(9L);
        Order stuck = saveOrderStuckInCanceling(user, product);
        Payment canceled = paymentWithStatus("CANCELED");
        AtomicBoolean txActiveDuringHttp = new AtomicBoolean(true);

        when(tossClient.getPaymentByOrderId(stuck.getOrderUid())).thenAnswer(invocation -> {
            txActiveDuringHttp.set(TransactionSynchronizationManager.isActualTransactionActive());
            return canceled;
        });

        orderService.recoverStaleCancel(stuck.getOrderId());
        orderService.recoverStaleCancel(stuck.getOrderId());

        assertThat(txActiveDuringHttp.get()).isFalse();
        assertThat(orderRepository.findById(stuck.getOrderId()).orElseThrow().getOrderStatus())
                .isEqualTo(OrderStatus.CANCELED);
        assertThat(productRepository.findById(product.getProductId()).orElseThrow().getStock()).isEqualTo(10L);
    }

    @Test
    void recoverStaleCancel_originalCancelFinishesDuringLookup_doesNotRestoreStockTwice(){
        User user = saveUser("recover-race@gmail.com");
        Product product = saveProduct(9L);
        Order stuck = saveOrderStuckInCanceling(user, product);
        Payment canceled = paymentWithStatus("CANCELED");
        AtomicBoolean finishedByOther = new AtomicBoolean(false);

        // 첫 조회가 진행되는 사이 다른 처리가 먼저 취소와 재고 복구를 끝냄
        when(tossClient.getPaymentByOrderId(stuck.getOrderUid())).thenAnswer(invocation -> {
            if(finishedByOther.compareAndSet(false, true)){
                orderService.recoverStaleCancel(stuck.getOrderId());
            }
            return canceled;
        });

        orderService.recoverStaleCancel(stuck.getOrderId());

        assertThat(orderRepository.findById(stuck.getOrderId()).orElseThrow().getOrderStatus())
                .isEqualTo(OrderStatus.CANCELED);
        assertThat(productRepository.findById(product.getProductId()).orElseThrow().getStock()).isEqualTo(10L);
    }

    @Test
    void recoverStaleCancel_notRefundedAtToss_revertsToPaid(){
        User user = saveUser("recover-paid@gmail.com");
        Product product = saveProduct(9L);
        Order stuck = saveOrderStuckInCanceling(user, product);
        Payment done = paymentWithStatus("DONE");
        when(tossClient.getPaymentByOrderId(stuck.getOrderUid())).thenReturn(done);

        orderService.recoverStaleCancel(stuck.getOrderId());

        assertThat(orderRepository.findById(stuck.getOrderId()).orElseThrow().getOrderStatus())
                .isEqualTo(OrderStatus.PAID);
        assertThat(productRepository.findById(product.getProductId()).orElseThrow().getStock()).isEqualTo(9L);
    }
}
