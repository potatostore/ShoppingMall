package com.shopping_mall_api.service.order;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

// 결제창에서 이탈한 PENDING 주문 만료 및 PAYING·CANCELING에 고착된 주문 복구를 주기적으로 수행
// 주문마다 OrderService 메서드를 따로 호출 → 주문 하나가 실패해도 나머지는 진행, 행 잠금도 짧게 유지
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderExpirationScheduler {
    private static final int BATCH_SIZE = 100;

    private final OrderService orderService;

    // 토스 결제창 인증 유효 시간(약 10분)보다 넉넉하게 기본 30분
    @Value("${order.pending-expiration-minutes:30}")
    private long pendingExpirationMinutes;

    // 토스 호출 최대 시간(연결 5초 + 응답 30초)보다 넉넉하게 기본 10분 → 정상 진행 중인 승인은 건드리지 않음
    @Value("${order.paying-recovery-minutes:10}")
    private long payingRecoveryMinutes;

    // 토스 호출 최대 시간(연결 5초 + 응답 30초)보다 넉넉하게 기본 10분 → 정상 진행 중인 환불은 건드리지 않음
    @Value("${order.cancel-recovery-minutes:10}")
    private long cancelRecoveryMinutes;

    @Scheduled(fixedDelayString = "${order.pending-expiration.check-interval-ms:60000}",
               initialDelayString = "${order.pending-expiration.initial-delay-ms:60000}")
    public void expireStalePendingOrders(){
        LocalDateTime threshold = LocalDateTime.now().minusMinutes(pendingExpirationMinutes);
        List<Long> orderIds = orderService.findStalePendingOrderIds(threshold, BATCH_SIZE);

        for(Long orderId : orderIds){
            try {
                orderService.expireIfStale(orderId);
            } catch (RuntimeException e) {
                log.error("Failed to expire pending order (orderId={})", orderId, e);
            }
        }
    }

    @Scheduled(fixedDelayString = "${order.paying-recovery.check-interval-ms:60000}",
               initialDelayString = "${order.paying-recovery.initial-delay-ms:60000}")
    public void recoverStalePayingOrders(){
        LocalDateTime threshold = LocalDateTime.now().minusMinutes(payingRecoveryMinutes);
        List<Long> orderIds = orderService.findStalePayingOrderIds(threshold, BATCH_SIZE);

        for(Long orderId : orderIds){
            try {
                orderService.recoverStalePaying(orderId);
            } catch (RuntimeException e) {
                log.error("Failed to recover paying order (orderId={})", orderId, e);
            }
        }
    }

    @Scheduled(fixedDelayString = "${order.cancel-recovery.check-interval-ms:60000}",
               initialDelayString = "${order.cancel-recovery.initial-delay-ms:60000}")
    public void recoverStaleCancelingOrders(){
        LocalDateTime threshold = LocalDateTime.now().minusMinutes(cancelRecoveryMinutes);
        List<Long> orderIds = orderService.findStaleCancelingOrderIds(threshold, BATCH_SIZE);

        for(Long orderId : orderIds){
            try {
                orderService.recoverStaleCancel(orderId);
            } catch (RuntimeException e) {
                log.error("Failed to recover canceling order (orderId={})", orderId, e);
            }
        }
    }
}
