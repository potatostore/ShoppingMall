package com.shopping_mall_api.repository;

import com.shopping_mall_api.controller.OrderController;
import com.shopping_mall_api.dto.payment.toss.response.Payment;
import com.shopping_mall_api.dto.payment.toss.response.TossError;
import com.shopping_mall_api.dto.payment.toss.response.TossResponse;
import com.shopping_mall_api.dto.product.productDetail.ProductDetailCreateDTO;
import com.shopping_mall_api.entity.order.Order;
import com.shopping_mall_api.entity.order.OrderItem;
import com.shopping_mall_api.entity.order.OrderStatus;
import com.shopping_mall_api.entity.product.Product;
import com.shopping_mall_api.entity.user.User;
import com.shopping_mall_api.global.client.toss.TossClient;
import com.shopping_mall_api.global.config.JpaAuditingConfig;
import com.shopping_mall_api.global.exception.GlobalExceptionHandler;
import com.shopping_mall_api.repository.order.OrderRepository;
import com.shopping_mall_api.repository.product.ProductRepository;
import com.shopping_mall_api.repository.user.UserRepository;
import com.shopping_mall_api.service.order.OrderExpirationScheduler;
import com.shopping_mall_api.service.order.OrderService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletionService;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

// 같은 주문에 두 동작이 겹칠 때 토스 호출 횟수·주문 상태·재고·응답이 어긋나지 않는지 검증
// 순서는 가짜 토스 호출을 latch로 붙잡아 고정함. H2 기준이며 MySQL의 잠금 동작을 보장하지는 않음
// 응답은 컨트롤러를 거쳐 확인 → 서비스 메서드의 인자가 바뀌어도 테스트가 깨지지 않음
@DataJpaTest
@Import({JpaAuditingConfig.class, OrderService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OrderPaymentOverlapTest {
    private static final long WAIT_SECONDS = 10;
    private static final long PRICE = 1000L;
    private static final long QUANTITY = 2L;
    private static final long AMOUNT = PRICE * QUANTITY;
    // 상품 재고 10개 중 주문이 2개를 잡아 둔 상태. 한 번 복구하면 10, 두 번 복구하면 12
    private static final long RESERVED_STOCK = 8L;
    private static final long RESTORED_STOCK = 10L;
    private static final String PAYMENT_KEY = "pk-overlap";

    @Autowired private OrderService orderService;
    @Autowired private OrderRepository orderRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private ProductRepository productRepository;

    @MockBean private TossClient tossClient;

    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private MockMvc mockMvc;
    private User user;
    private Product product;
    private Order order;

    @BeforeEach
    void setUp(){
        mockMvc = MockMvcBuilders.standaloneSetup(new OrderController(orderService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();

        user = userRepository.save(User.builder()
                .email("overlap@gmail.com")
                .logInPassword("encoded")
                .name("김민준")
                .role("USER")
                .phoneNumber("01011111111")
                .birthday(LocalDate.of(2000, 1, 1))
                .build());
        product = productRepository.save(Product.builder()
                .name("감자")
                .price(PRICE)
                .stock(RESERVED_STOCK)
                .productDetailCreateDTOList(List.of(new ProductDetailCreateDTO("detail")))
                .build());
        order = orderRepository.save(Order.builder()
                .user(user)
                .orderItemList(List.of(new OrderItem(product.getProductId(), product.getName(), PRICE, QUANTITY)))
                .orderStatus(OrderStatus.PENDING)
                .build());
    }

    @AfterEach
    void cleanUp(){
        executor.shutdownNow();
        orderRepository.deleteAll();
        productRepository.deleteAll();
        userRepository.deleteAll();
    }

    // ① 승인 + 승인

    @Test
    void approve_whileFirstApprovalInFlight_isRejectedAndTossIsCalledOnce() throws Exception{
        Gate confirm = new Gate(donePayment());
        when(tossClient.confirm(any())).thenAnswer(confirm);

        Future<Result> first = executor.submit(this::approve);
        confirm.awaitArrival();

        assertRejected(approve(), "PAYING");

        confirm.release();
        assertThat(get(first).status()).isEqualTo(200);
        assertPaid();

        // 결제가 끝난 뒤의 재승인(새로고침)은 토스를 부르지 않고 성공
        assertThat(approve().status()).isEqualTo(200);
        verify(tossClient, times(1)).confirm(any());
        assertStock(RESERVED_STOCK);
    }

    // 두 요청을 동시에 출발시켜 행 잠금을 거치게 함. 어느 쪽이 이기든 한 건만 토스로 가야 함
    @Test
    void approve_twoRequestsAtOnce_onlyOneReachesToss() throws Exception{
        Gate confirm = new Gate(donePayment());
        when(tossClient.confirm(any())).thenAnswer(confirm);

        CompletionService<Result> requests = startTogether(this::approve);

        // 이긴 요청은 토스에서 붙잡혀 있으므로 먼저 끝나는 쪽은 진 요청
        assertRejected(next(requests), "PAYING");

        confirm.release();
        assertThat(next(requests).status()).isEqualTo(200);
        verify(tossClient, times(1)).confirm(any());
        assertPaid();
        assertStock(RESERVED_STOCK);
    }

    // ② 승인 + 사용자 취소

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void cancel_whileApprovalInFlight_isRejectedAndApprovalResultApplies(boolean approved) throws Exception{
        Gate confirm = new Gate(approved ? donePayment() : rejectedByToss());
        when(tossClient.confirm(any())).thenAnswer(confirm);

        Future<Result> approval = executor.submit(this::approve);
        confirm.awaitArrival();

        assertRejected(cancel(), "PAYING");

        confirm.release();
        assertThat(get(approval).status()).isEqualTo(approved ? 200 : 400);
        assertThat(savedOrder().getOrderStatus()).isEqualTo(approved ? OrderStatus.PAID : OrderStatus.FAILED);
        assertStock(approved ? RESERVED_STOCK : RESTORED_STOCK);
        verify(tossClient, never()).cancel(anyString(), anyString(), anyString());
    }

    @Test
    void approve_afterUserCanceledPendingOrder_isRejectedWithoutTossCall() throws Exception{
        assertThat(cancel().status()).isEqualTo(200);

        assertRejected(approve(), "CANCELED");

        verify(tossClient, never()).confirm(any());
        assertThat(savedOrder().getOrderStatus()).isEqualTo(OrderStatus.CANCELED);
        assertStock(RESTORED_STOCK);
    }

    // ③ 승인 + 30분 만료 스케줄러

    @Test
    void expiration_whilePaymentStillInProgressAtToss_keepsOrderForApproval() throws Exception{
        Gate confirm = new Gate(donePayment());
        when(tossClient.confirm(any())).thenAnswer(confirm);
        Payment inProgress = payment("IN_PROGRESS");
        when(tossClient.getPaymentByOrderId(order.getOrderUid())).thenReturn(inProgress);

        Future<Result> approval = executor.submit(this::approve);
        confirm.awaitArrival();

        orderService.expireIfStale(order.getOrderId());
        assertThat(savedOrder().getOrderStatus()).isEqualTo(OrderStatus.PAYING);
        assertStock(RESERVED_STOCK);

        confirm.release();
        assertThat(get(approval).status()).isEqualTo(200);
        assertPaid();
        assertStock(RESERVED_STOCK);
    }

    // 스케줄러가 먼저 결제 완료를 반영한 경우. 승인 요청의 응답은 PR #40 전후가 달라 여기서는 확인하지 않음
    @Test
    void expiration_seesDoneDuringApproval_orderIsPaidOnceAndStockKept() throws Exception{
        Gate confirm = new Gate(donePayment());
        when(tossClient.confirm(any())).thenAnswer(confirm);
        Payment done = donePayment();
        when(tossClient.getPaymentByOrderId(order.getOrderUid())).thenReturn(done);

        Future<Result> approval = executor.submit(this::approve);
        confirm.awaitArrival();

        orderService.expireIfStale(order.getOrderId());
        assertPaid();

        confirm.release();
        get(approval);
        verify(tossClient, times(1)).confirm(any());
        assertPaid();
        assertStock(RESERVED_STOCK);
    }

    @Test
    void expiration_expiresDuringFailingApproval_restoresStockOnce() throws Exception{
        Gate confirm = new Gate(rejectedByToss());
        when(tossClient.confirm(any())).thenAnswer(confirm);
        Payment aborted = payment("ABORTED");
        when(tossClient.getPaymentByOrderId(order.getOrderUid())).thenReturn(aborted);

        Future<Result> approval = executor.submit(this::approve);
        confirm.awaitArrival();

        orderService.expireIfStale(order.getOrderId());
        assertStock(RESTORED_STOCK);

        confirm.release();
        assertRejected(get(approval), "EXPIRED");
        assertThat(savedOrder().getOrderStatus()).isEqualTo(OrderStatus.EXPIRED);
        assertStock(RESTORED_STOCK);
    }

    // 스케줄러가 조회하는 사이에 승인이 끝난 경우: 늦게 도착한 "결제 없음"으로 만료시키지 않음
    @Test
    void approval_finishesDuringExpirationLookup_staleResultIsIgnored() throws Exception{
        Payment done = donePayment();
        when(tossClient.confirm(any())).thenReturn(done);
        Gate lookup = new Gate(new TossError("NOT_FOUND_PAYMENT", "존재하지 않는 결제 정보 입니다."));
        when(tossClient.getPaymentByOrderId(order.getOrderUid())).thenAnswer(lookup);

        Future<?> expiration = executor.submit(() -> orderService.expireIfStale(order.getOrderId()));
        lookup.awaitArrival();

        assertThat(approve().status()).isEqualTo(200);

        lookup.release();
        get(expiration);
        assertPaid();
        assertStock(RESERVED_STOCK);
    }

    @Test
    void approve_afterExpirationFinished_isRejectedWithoutTossCall() throws Exception{
        when(tossClient.getPaymentByOrderId(order.getOrderUid()))
                .thenReturn(new TossError("NOT_FOUND_PAYMENT", "존재하지 않는 결제 정보 입니다."));
        orderService.expireIfStale(order.getOrderId());

        assertRejected(approve(), "EXPIRED");

        verify(tossClient, never()).confirm(any());
        assertStock(RESTORED_STOCK);
    }

    // ④ 환불 + 환불

    @Test
    void cancel_whileRefundInFlight_isRejectedAndTossIsCalledOnce() throws Exception{
        payOrder();
        Gate refund = new Gate(payment("CANCELED"));
        when(tossClient.cancel(anyString(), anyString(), anyString())).thenAnswer(refund);

        Future<Result> first = executor.submit(this::cancel);
        refund.awaitArrival();

        assertRejected(cancel(), "CANCELING");

        refund.release();
        assertThat(get(first).status()).isEqualTo(200);
        assertRejected(cancel(), "CANCELED");

        verifyRefundRequestedOnce();
        assertCanceledAndRestoredOnce();
    }

    @Test
    void cancel_twoRefundRequestsAtOnce_onlyOneReachesToss() throws Exception{
        payOrder();
        Gate refund = new Gate(payment("CANCELED"));
        when(tossClient.cancel(anyString(), anyString(), anyString())).thenAnswer(refund);

        CompletionService<Result> requests = startTogether(this::cancel);

        assertRejected(next(requests), "CANCELING");

        refund.release();
        assertThat(next(requests).status()).isEqualTo(200);
        verifyRefundRequestedOnce();
        assertCanceledAndRestoredOnce();
    }

    // ⑤ 환불 + 복구 스케줄러

    @Test
    void recoveryScheduler_leavesRefundThatJustStarted() throws Exception{
        payOrder();
        Gate refund = new Gate(payment("CANCELED"));
        when(tossClient.cancel(anyString(), anyString(), anyString())).thenAnswer(refund);
        OrderExpirationScheduler scheduler = new OrderExpirationScheduler(orderService);
        ReflectionTestUtils.setField(scheduler, "cancelRecoveryMinutes", 10L);

        Future<Result> cancellation = executor.submit(this::cancel);
        refund.awaitArrival();

        scheduler.recoverStaleCancelingOrders();
        verify(tossClient, never()).getPaymentByOrderId(any());
        assertThat(savedOrder().getOrderStatus()).isEqualTo(OrderStatus.CANCELING);

        refund.release();
        assertThat(get(cancellation).status()).isEqualTo(200);
        assertCanceledAndRestoredOnce();
    }

    // 토스가 아직 환불을 처리하기 전의 조회(DONE)로 PAID가 된 뒤에, 환불 성공 응답이 도착
    @Test
    void recovery_revertsToPaidDuringRefund_successfulRefundStillCancels() throws Exception{
        payOrder();
        Gate refund = new Gate(payment("CANCELED"));
        when(tossClient.cancel(anyString(), anyString(), anyString())).thenAnswer(refund);
        Payment done = donePayment();
        when(tossClient.getPaymentByOrderId(order.getOrderUid())).thenReturn(done);

        Future<Result> cancellation = executor.submit(this::cancel);
        refund.awaitArrival();

        orderService.recoverStaleCancel(order.getOrderId());
        assertThat(savedOrder().getOrderStatus()).isEqualTo(OrderStatus.PAID);

        refund.release();
        assertThat(get(cancellation).status()).isEqualTo(200);
        verifyRefundRequestedOnce();
        assertCanceledAndRestoredOnce();
    }

    // 복구가 먼저 취소를 끝낸 경우. 환불 요청의 응답(지금은 400)은 바람직한 동작이 아니어서 고정하지 않음
    @Test
    void recovery_cancelsDuringRefund_stockIsRestoredOnce() throws Exception{
        payOrder();
        Gate refund = new Gate(payment("CANCELED"));
        when(tossClient.cancel(anyString(), anyString(), anyString())).thenAnswer(refund);
        Payment canceled = payment("CANCELED");
        when(tossClient.getPaymentByOrderId(order.getOrderUid())).thenReturn(canceled);

        Future<Result> cancellation = executor.submit(this::cancel);
        refund.awaitArrival();

        orderService.recoverStaleCancel(order.getOrderId());
        assertCanceledAndRestoredOnce();

        refund.release();
        get(cancellation);
        verifyRefundRequestedOnce();
        assertCanceledAndRestoredOnce();
    }

    // 복구가 조회하는 사이에 원래 환불이 끝난 경우: 늦게 도착한 조회 결과는 버림
    @ParameterizedTest
    @ValueSource(strings = {"DONE", "CANCELED"})
    void refund_finishesDuringRecoveryLookup_staleResultIsIgnored(String staleStatus) throws Exception{
        payOrder();
        Gate refund = new Gate(payment("CANCELED"));
        when(tossClient.cancel(anyString(), anyString(), anyString())).thenAnswer(refund);
        Gate lookup = new Gate(payment(staleStatus));
        when(tossClient.getPaymentByOrderId(order.getOrderUid())).thenAnswer(lookup);

        Future<Result> cancellation = executor.submit(this::cancel);
        refund.awaitArrival();
        Future<?> recovery = executor.submit(() -> orderService.recoverStaleCancel(order.getOrderId()));
        lookup.awaitArrival();

        refund.release();
        assertThat(get(cancellation).status()).isEqualTo(200);

        lookup.release();
        get(recovery);
        assertCanceledAndRestoredOnce();
    }

    // ⑥ 승인 응답을 기다리는 동안(PAYING)의 주문 수정·삭제 (취소는 ②)

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void patchAndDelete_whileApprovalInFlight_areRejected(boolean approved) throws Exception{
        Gate confirm = new Gate(approved ? donePayment() : rejectedByToss());
        when(tossClient.confirm(any())).thenAnswer(confirm);

        Future<Result> approval = executor.submit(this::approve);
        confirm.awaitArrival();

        assertRejected(patchQuantity(5L), "PAYING");
        assertRejected(deleteOrder(), "PAYING");
        assertThat(savedOrder().getTotalOrderPrice()).isEqualTo(AMOUNT);
        assertStock(RESERVED_STOCK);

        confirm.release();
        assertThat(get(approval).status()).isEqualTo(approved ? 200 : 400);
        assertThat(savedOrder().getOrderStatus()).isEqualTo(approved ? OrderStatus.PAID : OrderStatus.FAILED);
        assertStock(approved ? RESERVED_STOCK : RESTORED_STOCK);
    }

    // 요청

    private record Result(int status, String body) {}

    private Result approve() throws Exception{
        return perform(post("/orders/toss/payment/auth")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"paymentKey\":\"%s\",\"orderId\":%d,\"amount\":%d}"
                        .formatted(PAYMENT_KEY, order.getOrderUid(), AMOUNT)));
    }

    private Result cancel() throws Exception{
        return perform(post("/orders/{orderId}/cancel", order.getOrderId()));
    }

    private Result patchQuantity(long quantity) throws Exception{
        return perform(patch("/orders/{orderId}", order.getOrderId())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderItemResponseDTOList\":[{\"productId\":%d,\"quantity\":%d}]}"
                        .formatted(product.getProductId(), quantity)));
    }

    private Result deleteOrder() throws Exception{
        return perform(delete("/orders/{orderId}", order.getOrderId()));
    }

    // 로그인 정보는 스레드마다 따로라 요청하는 스레드에서 설정
    private Result perform(MockHttpServletRequestBuilder request) throws Exception{
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(user.getUserId(), null, List.of()));
        SecurityContextHolder.setContext(context);
        try {
            MockHttpServletResponse response = mockMvc.perform(request).andReturn().getResponse();
            return new Result(response.getStatus(), body(response));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static String body(MockHttpServletResponse response) throws UnsupportedEncodingException{
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    private CompletionService<Result> startTogether(Callable<Result> request){
        CompletionService<Result> requests = new ExecutorCompletionService<>(executor);
        CountDownLatch start = new CountDownLatch(1);
        for(int i = 0; i < 2; i++){
            requests.submit(() -> {
                start.await();
                return request.call();
            });
        }
        start.countDown();
        return requests;
    }

    private static Result next(CompletionService<Result> requests) throws Exception{
        Future<Result> finished = requests.poll(WAIT_SECONDS, TimeUnit.SECONDS);
        assertThat(finished).as("finished request").isNotNull();
        return finished.get();
    }

    private static <T> T get(Future<T> future) throws Exception{
        return future.get(WAIT_SECONDS, TimeUnit.SECONDS);
    }

    // 가짜 토스

    // 호출이 도착하면 알리고, release할 때까지 응답을 주지 않음
    private static final class Gate implements Answer<TossResponse> {
        private final CountDownLatch arrived = new CountDownLatch(1);
        private final CountDownLatch released = new CountDownLatch(1);
        private final TossResponse response;

        private Gate(TossResponse response){
            this.response = response;
        }

        @Override
        public TossResponse answer(InvocationOnMock invocation) throws InterruptedException{
            arrived.countDown();
            if(!released.await(WAIT_SECONDS, TimeUnit.SECONDS)){
                throw new IllegalStateException("gate was not released");
            }
            return response;
        }

        private void awaitArrival() throws InterruptedException{
            assertThat(arrived.await(WAIT_SECONDS, TimeUnit.SECONDS)).as("toss call arrived").isTrue();
        }

        private void release(){
            released.countDown();
        }
    }

    private static Payment payment(String status){
        Payment payment = mock(Payment.class);
        when(payment.status()).thenReturn(status);
        return payment;
    }

    private static Payment donePayment(){
        Payment payment = payment("DONE");
        when(payment.paymentKey()).thenReturn(PAYMENT_KEY);
        when(payment.totalAmount()).thenReturn(AMOUNT);
        return payment;
    }

    private static TossError rejectedByToss(){
        return new TossError("REJECT_CARD_PAYMENT", "한도초과 혹은 잔액부족으로 결제에 실패했습니다.");
    }

    // 확인

    private void payOrder(){
        order.completePayment(PAYMENT_KEY);
        order = orderRepository.save(order);
    }

    private Order savedOrder(){
        return orderRepository.findById(order.getOrderId()).orElseThrow();
    }

    private void assertRejected(Result result, String currentStatus){
        assertThat(result.status()).as(result.body()).isEqualTo(400);
        assertThat(result.body()).contains("(current : " + currentStatus + ")");
    }

    private void assertPaid(){
        Order saved = savedOrder();
        assertThat(saved.getOrderStatus()).isEqualTo(OrderStatus.PAID);
        assertThat(saved.getPaymentKey()).isEqualTo(PAYMENT_KEY);
    }

    private void assertStock(long expected){
        assertThat(productRepository.findById(product.getProductId()).orElseThrow().getStock()).isEqualTo(expected);
    }

    private void assertCanceledAndRestoredOnce(){
        assertThat(savedOrder().getOrderStatus()).isEqualTo(OrderStatus.CANCELED);
        assertStock(RESTORED_STOCK);
    }

    private void verifyRefundRequestedOnce(){
        verify(tossClient, times(1)).cancel(eq(PAYMENT_KEY), anyString(), eq("cancel-" + order.getOrderUid()));
        verify(tossClient, times(1)).cancel(anyString(), anyString(), anyString());
    }
}
