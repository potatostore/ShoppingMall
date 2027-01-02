package com.shopping_mall_api.service.order;

import com.shopping_mall_api.dto.order.OrderCreateDTO;
import com.shopping_mall_api.dto.order.OrderResponseDTO;
import com.shopping_mall_api.dto.order.OrderUpdateDTO;
import com.shopping_mall_api.dto.order.orderItem.OrderItemCreateDTO;
import com.shopping_mall_api.dto.payment.toss.TossPaymentRequestDTO;
import com.shopping_mall_api.dto.payment.toss.response.Payment;
import com.shopping_mall_api.dto.payment.toss.response.TossError;
import com.shopping_mall_api.dto.payment.toss.response.TossResponse;
import com.shopping_mall_api.entity.order.Order;
import com.shopping_mall_api.entity.order.OrderItem;
import com.shopping_mall_api.entity.order.OrderStatus;
import com.shopping_mall_api.entity.order.ShippingInfo;
import com.shopping_mall_api.entity.product.Product;
import com.shopping_mall_api.entity.user.User;
import com.shopping_mall_api.global.client.toss.TossClient;
import com.shopping_mall_api.global.config.CheckConfig;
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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OrderService {
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final CartRepository cartRepository;
    private final AddressRepository addressRepository;

    private final TossClient tossClient;
    private final TransactionOperations transactionOperations;

    // 토스 결제 상태 중 "결제되지 않은 채 끝난" 상태 → 주문 만료 대상
    private static final Set<String> TOSS_UNPAID_FINAL_STATUSES = Set.of("ABORTED", "EXPIRED", "CANCELED");
    private static final List<OrderStatus> PAYABLE_STATUSES = List.of(OrderStatus.PENDING, OrderStatus.PAYING);

    @Transactional
    public OrderResponseDTO createOrder(Long userId, OrderCreateDTO orderCreateDTO){
        CheckConfig.npeCheck(userId, "userId");
        CheckConfig.npeCheck(orderCreateDTO, "orderCreateDTO");

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.USER_NOT_FOUND, "Cannot Found User (" + userId + ")"));

        // 재고를 빼기 전에 배송지부터 확인 (다른 탭에서 지운 배송지면 아무것도 바꾸지 않고 404)
        ShippingInfo shippingInfo = copyShippingInfo(userId, orderCreateDTO);

        // 같은 상품이 여러 줄로 오면 수량을 합침 (OrderItem은 productId 기준으로 수정되므로 중복 불가)
        Map<Long, Long> quantityByProductId = new TreeMap<>();
        for(OrderItemCreateDTO dto : orderCreateDTO.getOrderItemCreateDTOList()){
            quantityByProductId.merge(dto.getProductId(), dto.getQuantity(), Long::sum);
        }

        Map<Long, Product> productMap = productRepository.findAllById(quantityByProductId.keySet()).stream()
                .collect(Collectors.toMap(Product::getProductId, product -> product));

        // 가격은 클라이언트 값이 아니라 주문 시점의 Product.price로 기록 → 토스 승인 금액 대조의 기준
        List<OrderItem> orderItemList = new ArrayList<>();
        for(Map.Entry<Long, Long> entry : quantityByProductId.entrySet()){
            Product product = productMap.get(entry.getKey());

            if(product == null){
                throw new NotFoundException(ErrorCode.PRODUCT_NOT_FOUND, "Cannot Found Product (" + entry.getKey() + ")");
            }

            orderItemList.add(OrderItem.builder()
                    .productId(product.getProductId())
                    .productName(product.getName())
                    .curOrderItemPrice(product.getPrice())
                    .quantity(entry.getValue())
                    .build());
        }

        // 재고 차감: quantityByProductId가 TreeMap이라 productId 오름차순으로 잠금 → 동시 주문 간 교착 방지
        // 하나라도 부족하면 예외 → 트랜잭션 롤백으로 앞서 차감한 재고도 원복
        quantityByProductId.forEach(this::decreaseStock);

        // 쿠폰 및 포인트 차감 로직

        Order createOrder = Order.builder()
                .user(user)
                .orderItemList(orderItemList)
                .orderStatus(OrderStatus.PENDING)
                .shippingInfo(shippingInfo)
                .build();

        assignUniqueOrderUid(createOrder);
        orderRepository.save(createOrder);

        return new OrderResponseDTO(createOrder);
    }

    // 본인 배송지만 복사. addressId는 필수 (@Valid를 거치지 않는 내부 호출도 400으로 방어)
    private ShippingInfo copyShippingInfo(Long userId, OrderCreateDTO orderCreateDTO){
        Long addressId = orderCreateDTO.getAddressId();
        if(addressId == null){
            throw new GlobalShoppingMallException(ErrorCode.INVALID_INPUT_VALUE, "addressId must not be null");
        }

        return addressRepository.findByAddressIdAndUser_UserId(addressId, userId)
                .map(address -> ShippingInfo.from(address, orderCreateDTO.getDeliveryRequest()))
                .orElseThrow(() -> new NotFoundException(ErrorCode.ADDRESS_NOT_FOUND,
                        "Cannot Found Address (" + addressId + ")"));
    }

    // 외부 토스 결제 승인 호출을 DB 트랜잭션 밖으로 분리:
    // TX1(행 잠금 + PENDING → PAYING 커밋) → Toss HTTP 호출(커넥션·락 점유 없음) → TX2(행 잠금 + 결과 반영)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public OrderResponseDTO authTossPayment(Long userId, TossPaymentRequestDTO tossPaymentRequestDTO){
        CheckConfig.npeCheck(userId, "userId");
        CheckConfig.npeCheck(tossPaymentRequestDTO, "tossPaymentRequestDTO");

        PaymentPreparation preparation = transactionOperations.execute(status -> {
            Order tossOrder = orderRepository.findByOrderUidForUpdate(tossPaymentRequestDTO.orderId())
                    .orElseThrow(() -> new NotFoundException(ErrorCode.ORDER_NOT_FOUND));

            // 본인 주문만 승인. 남의 주문은 없는 주문과 같은 404 → 금액·상태 확인보다 먼저 보아 존재 여부를 숨김
            if(!userId.equals(tossOrder.getUser().getUserId())){
                throw new NotFoundException(ErrorCode.ORDER_NOT_FOUND);
            }

            if(!tossPaymentRequestDTO.amount().equals(tossOrder.getTotalOrderPrice())){
                throw new UnmatchedPriceException(ErrorCode.ORDER_PRICE_UNMATCHED);
            }

            // 토스 API 호출 전에 상태 확인: 이미 결제된 주문의 재승인 요청(새로고침, 버튼 재클릭)은 멱등 반환
            return switch(tossOrder.getOrderStatus()){
                case PAID -> new PaymentPreparation(new OrderResponseDTO(tossOrder), null);
                case PENDING -> {
                    tossOrder.startPayment();
                    yield new PaymentPreparation(null, tossOrder.getOrderUid());
                }
                default -> throw new InvalidOrderStatusException(ErrorCode.ORDER_STATUS_INVALID,
                        "Order cannot be paid (current : " + tossOrder.getOrderStatus() + ")");
            };
        });

        if(preparation.alreadyPaidResponse() != null){
            return preparation.alreadyPaidResponse();
        }

        PaymentOutcome outcome = confirmWithToss(tossPaymentRequestDTO, preparation.orderUid());

        OrderResponseDTO completed = transactionOperations.execute(status -> {
            Order tossOrder = orderRepository.findByOrderUidForUpdate(tossPaymentRequestDTO.orderId())
                    .orElseThrow(() -> new NotFoundException(ErrorCode.ORDER_NOT_FOUND));

            // 토스 응답을 기다리는 사이 복구 스케줄러(recoverStalePaying)가 먼저 결제 완료 처리했을 수 있음
            // 저장된 paymentKey가 같으면 이 결제는 이미 반영된 것 → 토스 결과와 무관하게 성공 (재고·장바구니는 다시 건드리지 않음)
            if(tossOrder.getOrderStatus() == OrderStatus.PAID
                    && tossPaymentRequestDTO.paymentKey().equals(tossOrder.getPaymentKey())){
                return new OrderResponseDTO(tossOrder);
            }
            // 요청이 진행되는 사이 스케줄러가 금액 불일치로 붙잡은 주문은, 거절·불명 결과로 실패 처리하지 않음
            if(!(outcome instanceof PaymentOutcome.Approved)
                    && tossOrder.getOrderStatus() == OrderStatus.PAYING
                    && amountMismatchOrderUids.contains(tossOrder.getOrderUid())){
                return null;
            }
            // 아래 반영은 결제 가능 상태가 아니면 400 → 돈이 걸린 경우는 그 전에 오류 로그를 남김
            logPaymentConflict(tossOrder, tossPaymentRequestDTO.paymentKey(), outcome);

            return switch(outcome){
                case PaymentOutcome.Approved approved -> {
                    // 결제 가능 상태가 아니면(EXPIRED 등) 금액과 상관없이 completePayment가 400으로 거절
                    if(PAYABLE_STATUSES.contains(tossOrder.getOrderStatus())
                            && holdIfAmountMismatch(tossOrder, approved.amount(), approved.paymentKey())){
                        yield null;
                    }
                    completePayment(tossOrder, approved.paymentKey());
                    yield new OrderResponseDTO(tossOrder);
                }
                case PaymentOutcome.Failed ignored -> {
                    failPaymentAndRestoreStock(tossOrder);
                    yield null;
                }
                case PaymentOutcome.Uncertain ignored -> {
                    if(tossOrder.getOrderStatus() != OrderStatus.PAYING){
                        throw new InvalidOrderStatusException(ErrorCode.ORDER_STATUS_INVALID,
                                "Order is not PAYING (current : " + tossOrder.getOrderStatus() + ")");
                    }
                    // 토스에서 승인됐는지 확정할 수 없으므로 PENDING으로 풀지 않음 (환불 없는 취소·삭제·수량 변경 차단)
                    // 주문 행을 수정하지 않아 updatedAt이 TX1(PAYING 진입) 시각으로 유지됨 → recoverStalePaying이 10분 뒤 확정
                    log.warn("Toss payment status uncertain, keep PAYING until recovery (orderId={}, orderUid={})",
                            tossOrder.getOrderId(), tossOrder.getOrderUid());
                    yield null;
                }
            };
        });

        // 응답이 있으면 결제 완료 (Approved이거나, 이미 같은 paymentKey로 PAID)
        if(completed != null){
            return completed;
        }
        // Approved인데 완료하지 않음 = 토스 결제 금액이 주문 금액과 다름
        if(outcome instanceof PaymentOutcome.Approved){
            throw new UnmatchedPriceException(ErrorCode.ORDER_PRICE_UNMATCHED);
        }
        if(outcome instanceof PaymentOutcome.Failed){
            throw new PaymentException(ErrorCode.PAYMENT_FAILED);
        }
        throw new PaymentException(ErrorCode.TOSS_SERVER_ERROR);
    }

    private void logPaymentConflict(Order order, String requestedPaymentKey, PaymentOutcome outcome){
        if(order.getOrderStatus() == OrderStatus.PAID){
            log.error("Payment key mismatch on already paid order, check for double payment (orderId={}, orderUid={}, outcome={}, requestedKey={})",
                    order.getOrderId(), order.getOrderUid(), outcome.getClass().getSimpleName(), maskPaymentKey(requestedPaymentKey));
        } else if(order.getOrderStatus() == OrderStatus.EXPIRED && outcome instanceof PaymentOutcome.Approved){
            log.error("Toss approved payment but order is EXPIRED, manual refund required (orderId={}, orderUid={}, requestedKey={})",
                    order.getOrderId(), order.getOrderUid(), maskPaymentKey(requestedPaymentKey));
        } else if(order.getOrderStatus() == OrderStatus.EXPIRED && outcome instanceof PaymentOutcome.Uncertain){
            log.warn("Toss payment status uncertain after order EXPIRED, check Toss payment status (orderId={}, orderUid={}, requestedKey={})",
                    order.getOrderId(), order.getOrderUid(), maskPaymentKey(requestedPaymentKey));
        }
    }

    // paymentKey는 환불 API에 쓰이는 값이라 로그에는 대조용 끝 6자리만 남김
    private static String maskPaymentKey(String paymentKey){
        return paymentKey.length() > 6 ? "***" + paymentKey.substring(paymentKey.length() - 6) : "***";
    }

    // 금액 불일치를 발견한 주문(orderUid). 사람이 환불할 때까지 PAYING에 남아 스케줄러가 매분 다시 봄 → 오류 로그는 주문당 한 번
    // 메모리에만 있음: 재시작하면 로그를 다시 한 번 남김. 서버가 여러 대면 대마다 따로
    private final Set<Long> amountMismatchOrderUids = ConcurrentHashMap.newKeySet();

    // 토스 결제 금액이 (행 잠금으로 다시 읽은) 주문 금액과 다르면 PAID로 바꾸지 않고 PAYING에 둠. 금액이 없으면 다른 것으로 봄
    // 돈이 나갔을 수 있어 FAILED·EXPIRED로 바꿔 재고를 돌려주지 않음. PAYING이라 수정·취소·삭제·재승인도 막힘
    // 처리: 토스 개발자센터에서 orderId(= orderUid)로 전액 환불 → 스케줄러가 CANCELED를 조회해 EXPIRED + 재고 복구
    private boolean holdIfAmountMismatch(Order order, Long paidAmount, String paymentKey){
        if(Objects.equals(paidAmount, order.getTotalOrderPrice())){
            return false;
        }
        if(order.getOrderStatus() == OrderStatus.PENDING){
            order.startPayment();
        }
        if(amountMismatchOrderUids.add(order.getOrderUid())){
            log.error("Toss paid amount differs from order amount, keep PAYING until refunded manually (orderId={}, orderUid={}, paidAmount={}, orderAmount={}, paymentKey={})",
                    order.getOrderId(), order.getOrderUid(), paidAmount, order.getTotalOrderPrice(), maskPaymentKey(paymentKey));
        }
        return true;
    }

    // 트랜잭션 밖에서 토스 승인 요청. 타임아웃·연결 끊김 시 결제 조회로 실제 상태 확인
    private PaymentOutcome confirmWithToss(TossPaymentRequestDTO tossPaymentRequestDTO, Long orderUid){
        TossResponse tossResponse;
        try {
            tossResponse = tossClient.confirm(tossPaymentRequestDTO);
        } catch (ResourceAccessException e) {
            log.warn("Toss confirm I/O error, look up payment status (orderUid={})", orderUid, e);
            return lookupPaymentOutcome(orderUid);
        }

        return switch(tossResponse){
            case Payment payment -> new PaymentOutcome.Approved(tossPaymentRequestDTO.paymentKey(), payment.totalAmount());
            // 이미 처리된 결제: 앞선 승인이 토스에서는 성공했는데 응답을 못 받은 경우일 수 있음
            // → 실패(재고 복구)로 단정하지 않고 결제 조회로 확정
            case TossError tossError when "ALREADY_PROCESSED_PAYMENT".equals(tossError.code()) -> {
                log.warn("Toss confirm says payment already processed, look up payment status (orderUid={})", orderUid);
                yield lookupPaymentOutcome(orderUid);
            }
            case TossError tossError -> new PaymentOutcome.Failed();
        };
    }

    // 토스 결제 조회 결과 해석:
    // DONE → 승인 완료, ABORTED·EXPIRED → 실패 + 재고 복구, 그 외(조회 실패·결제 없음·진행 중) → PAYING 유지 후 502 (복구 스케줄러가 확정)
    private PaymentOutcome lookupPaymentOutcome(Long orderUid){
        TossResponse lookup;
        try {
            lookup = tossClient.getPaymentByOrderId(orderUid);
        } catch (ResourceAccessException e) {
            return new PaymentOutcome.Uncertain();
        }

        if(lookup instanceof Payment payment){
            if("DONE".equals(payment.status())){
                return new PaymentOutcome.Approved(payment.paymentKey(), payment.totalAmount());
            }
            if("ABORTED".equals(payment.status()) || "EXPIRED".equals(payment.status())){
                return new PaymentOutcome.Failed();
            }
        }

        return new PaymentOutcome.Uncertain();
    }

    private record PaymentPreparation(OrderResponseDTO alreadyPaidResponse, Long orderUid){}

    private sealed interface PaymentOutcome {
        record Approved(String paymentKey, Long amount) implements PaymentOutcome {}
        record Failed() implements PaymentOutcome {}
        record Uncertain() implements PaymentOutcome {}
    }

    private void completePayment(Order order, String paymentKey){
        order.completePayment(paymentKey);
        removeOrderedItemsFromCart(order);
    }

    private void failPaymentAndRestoreStock(Order order){
        order.failPayment();
        restoreStock(order);
    }

    public List<OrderResponseDTO> getOrders(){
        return orderRepository.findAll().stream()
                .map(OrderResponseDTO::new)
                .toList();
    }

    public List<OrderResponseDTO> getOrdersWithUserId(Long userId){
        CheckConfig.npeCheck(userId, "userId");

        userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.USER_NOT_FOUND));

        List<Order> orderList = orderRepository.findByUser_UserIdOrderByCreatedAtDesc(userId);

        return orderList.stream()
                .map(OrderResponseDTO::new)
                .toList();
    }

    public OrderResponseDTO getOrderWithUserId(Long userId, Long orderId){
        CheckConfig.npeCheck(userId, "userId");
        CheckConfig.npeCheck(orderId, "orderId");

        // 본인 주문만 조회 (남의 주문이면 존재 여부를 숨기기 위해 404)
        return orderRepository.findByOrderIdAndUser_UserId(orderId, userId)
                .map(OrderResponseDTO::new)
                .orElseThrow(() -> new NotFoundException(ErrorCode.ORDER_NOT_FOUND));
    }

    @Transactional
    public OrderResponseDTO patchOrder(Long userId, Long orderId, OrderUpdateDTO orderUpdateDTO){
        CheckConfig.npeCheck(userId, "userId");
        CheckConfig.npeCheck(orderId, "orderId");
        CheckConfig.npeCheck(orderUpdateDTO, "orderupdateDTO");

        // 본인 주문만 행 잠금으로 조회 (결제 승인·만료·취소와 동시 수정 방지)
        Order order = orderRepository.findByOrderIdAndUserIdForUpdate(orderId, userId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.ORDER_NOT_FOUND));

        Map<Long, Long> beforeQuantity = order.getOrderItemList().stream()
                .collect(Collectors.toMap(OrderItem::getProductId, OrderItem::getQuantity));

        order.patchOrder(orderUpdateDTO);

        // 수량 변경분만큼 재고 조정 (늘면 차감, 줄면 복구). 부족하면 예외 → 롤백으로 수정 내용도 취소
        new TreeMap<>(beforeQuantity).forEach((productId, before) -> {
            Long after = order.getOrderItemList().stream()
                    .filter(item -> item.getProductId().equals(productId))
                    .findFirst().orElseThrow().getQuantity();

            if(after > before){
                decreaseStock(productId, after - before);
            } else if(after < before){
                productRepository.increaseStock(productId, before - after);
            }
        });

        return new OrderResponseDTO(order);
    }

    public List<Long> findStalePendingOrderIds(LocalDateTime threshold, int limit){
        CheckConfig.npeCheck(threshold, "threshold");

        // 결제창에서 이탈한 PENDING 주문만 생성 시각(createdAt) 기준으로 조회
        // 승인 진행 중(PAYING) 주문은 방금 시작한 승인이 만료되지 않도록 상태 변경 시각(updatedAt) 기준 recoverStalePaying에서 따로 정리
        return orderRepository.findOrderIdsByStatusCreatedBefore(OrderStatus.PENDING, threshold, PageRequest.of(0, limit));
    }

    // 오래된 PENDING 주문 만료 (OrderExpirationScheduler가 주문마다 호출)
    // TX1(PENDING 확인 후 orderUid 조회) → Toss 결제 조회(트랜잭션 밖) → TX2(행 잠금 후 여전히 PENDING일 때만 반영)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void expireIfStale(Long orderId){
        CheckConfig.npeCheck(orderId, "orderId");
        reconcileUnfinishedPayment(orderId, OrderStatus.PENDING);
    }

    public List<Long> findStalePayingOrderIds(LocalDateTime threshold, int limit){
        CheckConfig.npeCheck(threshold, "threshold");

        return orderRepository.findOrderIdsByStatusUpdatedBefore(OrderStatus.PAYING, threshold, PageRequest.of(0, limit));
    }

    // 승인 결과 불명(Uncertain)·서버 종료·TX2 실패로 PAYING에 멈춘 주문 복구 (OrderExpirationScheduler가 주문마다 호출)
    // TX1(PAYING 확인 후 orderUid 조회) → Toss 결제 조회(트랜잭션 밖) → TX2(행 잠금 후 여전히 PAYING일 때만 반영)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void recoverStalePaying(Long orderId){
        CheckConfig.npeCheck(orderId, "orderId");
        reconcileUnfinishedPayment(orderId, OrderStatus.PAYING);
    }

    private void reconcileUnfinishedPayment(Long orderId, OrderStatus expectedStatus){
        Long orderUid = transactionOperations.execute(status -> orderRepository.findById(orderId)
                .filter(order -> order.getOrderStatus() == expectedStatus)
                .map(Order::getOrderUid)
                .orElse(null));

        if(orderUid == null){
            return;
        }

        TossResponse lookup;
        try {
            lookup = tossClient.getPaymentByOrderId(orderUid);
        } catch (ResourceAccessException e) {
            log.warn("Toss lookup failed while reconciling {} order, retry next run (orderUid={})", expectedStatus, orderUid, e);
            return;
        }

        switch(lookup){
            case Payment payment when "DONE".equals(payment.status()) ->
                    applyReconciledPaymentResult(orderId, expectedStatus, true, payment.paymentKey(), payment.totalAmount());
            case Payment payment when TOSS_UNPAID_FINAL_STATUSES.contains(payment.status()) ->
                    applyReconciledPaymentResult(orderId, expectedStatus, false, null, null);
            case Payment payment -> log.info("Payment still in progress, keep {} (orderUid={}, status={})",
                    expectedStatus, orderUid, payment.status());
            case TossError tossError when "NOT_FOUND_PAYMENT".equals(tossError.code()) ->
                    applyReconciledPaymentResult(orderId, expectedStatus, false, null, null);
            case TossError tossError -> log.warn("Toss lookup error while reconciling {} order, retry next run (orderUid={}, code={})",
                    expectedStatus, orderUid, tossError.code());
        }
    }

    private void applyReconciledPaymentResult(Long orderId, OrderStatus expectedStatus, boolean paid, String paymentKey, Long paidAmount){
        transactionOperations.executeWithoutResult(status -> {
            Order order = orderRepository.findByIdForUpdate(orderId).orElse(null);
            // 조회와 반영 사이에 상태가 바뀐 주문(PENDING → PAYING 승인 시작, 결제 완료, 취소, 삭제 등)은 건너뜀
            if(order == null || order.getOrderStatus() != expectedStatus){
                return;
            }
            if(paid){
                if(holdIfAmountMismatch(order, paidAmount, paymentKey)){
                    return;
                }
                completePayment(order, paymentKey);
                amountMismatchOrderUids.remove(order.getOrderUid());
            } else {
                expireAndRestoreStock(order);
            }
            if(expectedStatus == OrderStatus.PAYING){
                log.info("Recovered stale paying order (orderId={}, status={})", orderId, order.getOrderStatus());
            }
        });
    }

    private void expireAndRestoreStock(Order order){
        order.expire();
        restoreStock(order);
        amountMismatchOrderUids.remove(order.getOrderUid());
    }

    private static final String DEFAULT_CANCEL_REASON = "고객 요청에 의한 주문 취소";

    // 본인 주문 취소. PENDING → TX1에서 바로 취소·재고 복구
    // PAID → TX1(PAID → CANCELING) → Toss 환불 호출(트랜잭션 밖) → TX2(환불됨: CANCELED+재고 복구 / 거절: PAID 복구)
    // 환불 여부를 알 수 없으면(응답 없음·5xx·일시 오류) CANCELING 그대로 응답 → recoverStaleCancel이 토스 조회로 확정
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public OrderResponseDTO cancelOrder(Long userId, Long orderId, String cancelReason){
        CheckConfig.npeCheck(userId, "userId");
        CheckConfig.npeCheck(orderId, "orderId");

        CancelPreparation preparation = transactionOperations.execute(status -> {
            Order order = orderRepository.findByOrderIdAndUserIdForUpdate(orderId, userId)
                    .orElseThrow(() -> new NotFoundException(ErrorCode.ORDER_NOT_FOUND));

            if(order.getOrderStatus() == OrderStatus.PENDING){
                order.cancel();
                restoreStock(order);
                return new CancelPreparation(new OrderResponseDTO(order), null, null);
            }

            if(order.getOrderStatus() == OrderStatus.PAID){
                if(order.getPaymentKey() == null){
                    // paymentKey 저장 이전에 결제된 주문은 API로 환불할 수 없음 → 토스 개발자센터에서 수동 처리
                    throw new PaymentException(ErrorCode.PAYMENT_CANCEL_FAILED,
                            "Payment key not found for order (" + order.getOrderId() + ")");
                }
                order.startCancel();
                return new CancelPreparation(null, order.getPaymentKey(), order.getOrderUid());
            }

            // PENDING·PAID 외 상태(FAILED, CANCELED, EXPIRED, PAYING, CANCELING)는 400
            throw new InvalidOrderStatusException(ErrorCode.ORDER_STATUS_INVALID,
                    "Order cannot be canceled (current : " + order.getOrderStatus() + ")");
        });

        if(preparation.completedResponse() != null){
            return preparation.completedResponse();
        }

        String effectiveReason = (cancelReason == null || cancelReason.isBlank()) ? DEFAULT_CANCEL_REASON : cancelReason;
        CancelOutcome outcome = requestTossCancel(orderId, preparation.paymentKey(), preparation.orderUid(), effectiveReason);

        // 토스가 환불했는지 알 수 없으므로 PAID로 되돌리지 않음
        if(outcome instanceof CancelOutcome.Unknown){
            return transactionOperations.execute(status -> orderRepository.findByOrderIdAndUser_UserId(orderId, userId)
                    .map(OrderResponseDTO::new)
                    .orElseThrow(() -> new NotFoundException(ErrorCode.ORDER_NOT_FOUND)));
        }

        OrderResponseDTO canceled = transactionOperations.execute(status -> {
            Order order = orderRepository.findByOrderIdAndUserIdForUpdate(orderId, userId)
                    .orElseThrow(() -> new NotFoundException(ErrorCode.ORDER_NOT_FOUND));

            if(outcome instanceof CancelOutcome.Rejected){
                order.revertToPaid();
                return null;
            }

            order.cancel();
            restoreStock(order);
            return new OrderResponseDTO(order);
        });

        if(outcome instanceof CancelOutcome.Rejected rejected){
            throw rejected.failure();
        }

        return canceled;
    }

    // 토스 환불 응답 해석: 환불 성공·이미 환불됨 → Refunded, 응답 없음·5xx·일시 오류 → Unknown, 그 외 → Rejected
    private CancelOutcome requestTossCancel(Long orderId, String paymentKey, Long orderUid, String cancelReason){
        TossResponse response;
        try {
            response = tossClient.cancel(paymentKey, cancelReason, "cancel-" + orderUid);
        } catch (ResourceAccessException e) {
            // 예외 메시지의 요청 URL에 paymentKey가 들어 있어 원인 예외만 남김
            log.warn("Toss cancel got no response, keep CANCELING until recovery (orderId={}, orderUid={}, cause={})",
                    orderId, orderUid, e.getMostSpecificCause().toString());
            return new CancelOutcome.Unknown();
        } catch (HttpServerErrorException e) {
            log.warn("Toss cancel server error, keep CANCELING until recovery (orderId={}, orderUid={}, status={})",
                    orderId, orderUid, e.getStatusCode().value());
            return new CancelOutcome.Unknown();
        }

        return switch(response){
            case TossError tossError when "ALREADY_CANCELED_PAYMENT".equals(tossError.code())
                    || "ALREADY_REFUND_PAYMENT".equals(tossError.code()) -> {
                log.info("Toss says payment already refunded (orderId={}, orderUid={}, code={})",
                        orderId, orderUid, tossError.code());
                yield new CancelOutcome.Refunded();
            }
            // HTTP 400이지만 "일시적인 오류" → 거절로 단정하지 않음
            case TossError tossError when "PROVIDER_ERROR".equals(tossError.code()) -> {
                log.warn("Toss cancel temporary error, keep CANCELING until recovery (orderId={}, orderUid={}, code={})",
                        orderId, orderUid, tossError.code());
                yield new CancelOutcome.Unknown();
            }
            case TossError tossError -> {
                log.warn("Toss cancel rejected (orderUid={}, code={})", orderUid, tossError.code());
                yield new CancelOutcome.Rejected(new PaymentException(ErrorCode.PAYMENT_CANCEL_FAILED,
                        "Payment cancel failed : " + tossError.message()));
            }
            // 전액 취소 성공 시 토스 결제 상태는 CANCELED. 그 외 상태면 환불이 끝났다고 볼 수 없으므로 주문을 취소하지 않음
            case Payment payment -> {
                if(!"CANCELED".equals(payment.status())){
                    yield new CancelOutcome.Rejected(new PaymentException(ErrorCode.PAYMENT_CANCEL_FAILED,
                            "Unexpected payment status after cancel : " + payment.status()));
                }
                yield new CancelOutcome.Refunded();
            }
        };
    }

    public List<Long> findStaleCancelingOrderIds(LocalDateTime threshold, int limit){
        CheckConfig.npeCheck(threshold, "threshold");

        return orderRepository.findOrderIdsByStatusUpdatedBefore(OrderStatus.CANCELING, threshold, PageRequest.of(0, limit));
    }

    // 환불 결과 불명·서버 종료·TX2 실패로 CANCELING에 멈춘 주문 복구 (OrderExpirationScheduler가 주문마다 호출)
    // TX1(대상 orderUid 조회) → Toss 결제 조회(트랜잭션 밖) → TX2(행 잠금 후 상태 재확인 및 반영)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void recoverStaleCancel(Long orderId){
        CheckConfig.npeCheck(orderId, "orderId");

        Long orderUid = transactionOperations.execute(status -> orderRepository.findById(orderId)
                .filter(order -> order.getOrderStatus() == OrderStatus.CANCELING)
                .map(Order::getOrderUid)
                .orElse(null));

        if(orderUid == null){
            return;
        }

        TossResponse lookup;
        try {
            lookup = tossClient.getPaymentByOrderId(orderUid);
        } catch (ResourceAccessException e) {
            log.warn("Toss lookup failed while recovering cancel, retry next run (orderUid={})", orderUid, e);
            return;
        }

        switch(lookup){
            case Payment payment when "CANCELED".equals(payment.status()) -> applyCancelRecovery(orderId, true);
            // 환불이 처리되지 않음 → 사용자가 다시 취소할 수 있도록 PAID 복구
            case Payment payment when "DONE".equals(payment.status()) -> applyCancelRecovery(orderId, false);
            case Payment payment -> log.warn("Unexpected payment status while recovering cancel, keep CANCELING (orderUid={}, status={})",
                    orderUid, payment.status());
            case TossError tossError -> log.warn("Toss lookup error while recovering cancel, retry next run (orderUid={}, code={})",
                    orderUid, tossError.code());
        }
    }

    private void applyCancelRecovery(Long orderId, boolean refunded){
        transactionOperations.executeWithoutResult(status -> {
            Order order = orderRepository.findByIdForUpdate(orderId).orElse(null);
            // 조회와 반영 사이에 원래 취소 요청이 끝난 주문은 건너뜀 (재고 이중 복구 방지)
            if(order == null || order.getOrderStatus() != OrderStatus.CANCELING){
                return;
            }
            if(refunded){
                order.cancel();
                restoreStock(order);
            } else {
                order.revertToPaid();
            }
            log.info("Recovered stale canceling order (orderId={}, status={})", orderId, order.getOrderStatus());
        });
    }

    private record CancelPreparation(OrderResponseDTO completedResponse, String paymentKey, Long orderUid){}

    private sealed interface CancelOutcome {
        record Refunded() implements CancelOutcome {}
        record Rejected(PaymentException failure) implements CancelOutcome {}
        record Unknown() implements CancelOutcome {}
    }

    @Transactional
    public void deleteOrder(Long orderId){
        CheckConfig.npeCheck(orderId, "orderId");

        // 결제 승인·만료·취소와 동시에 삭제되어 재고가 이중 복구되지 않도록 행 잠금
        Order order = orderRepository.findByIdForUpdate(orderId)
                        .orElseThrow(() -> new NotFoundException(ErrorCode.ORDER_NOT_FOUND));

        if(order.getOrderStatus() == OrderStatus.PAYING || order.getOrderStatus() == OrderStatus.CANCELING){
            throw new InvalidOrderStatusException(ErrorCode.ORDER_STATUS_INVALID,
                    "Order cannot be deleted while payment or cancel is in progress (current : " + order.getOrderStatus() + ")");
        }

        // 결제 전 주문을 지우면 잡아둔 재고를 돌려줌 (PAID는 판매 완료, FAILED는 이미 복구됨)
        if(order.getOrderStatus() == OrderStatus.PENDING){
            restoreStock(order);
        }

        orderRepository.deleteById(orderId);
    }

    // orderUid는 토스 주문번호로 쓰이는 난수. 충돌하면 unique 제약 위반으로 500이 나므로 저장 전에 확인하고 다시 뽑음
    // (확인과 저장 사이의 동시 충돌은 확률이 극히 낮아 unique 제약에 맡김)
    private static final int ORDER_UID_MAX_ATTEMPTS = 5;

    private void assignUniqueOrderUid(Order order){
        for(int attempt = 1; attempt <= ORDER_UID_MAX_ATTEMPTS; attempt++){
            if(!orderRepository.existsByOrderUid(order.getOrderUid())){
                return;
            }
            order.regenerateOrderUid();
        }
        throw new IllegalStateException("Cannot generate unique orderUid");
    }

    // 결제가 끝난 상품만 장바구니에서 제거 (주문 생성 시점에 지우면 결제 실패·이탈 시 장바구니가 비어 버림)
    private void removeOrderedItemsFromCart(Order order){
        cartRepository.findByUserId(order.getUser().getUserId())
                .ifPresent(cart -> order.getOrderItemList()
                        .forEach(item -> cart.deleteCartItem(item.getProductId())));
    }

    private void decreaseStock(Long productId, Long quantity){
        if(productRepository.decreaseStock(productId, quantity) == 0){
            throw new OutOfStockException(ErrorCode.PRODUCT_OUT_OF_STOCK, "Product is out of stock (" + productId + ")");
        }
    }

    private void restoreStock(Order order){
        order.getOrderItemList().stream()
                .sorted(Comparator.comparing(OrderItem::getProductId))
                .forEach(item -> productRepository.increaseStock(item.getProductId(), item.getQuantity()));
    }
}
