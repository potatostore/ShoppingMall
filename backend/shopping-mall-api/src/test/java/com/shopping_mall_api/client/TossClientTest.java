package com.shopping_mall_api.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopping_mall_api.dto.payment.toss.TossPaymentRequestDTO;
import com.shopping_mall_api.dto.payment.toss.response.Payment;
import com.shopping_mall_api.dto.payment.toss.response.TossError;
import com.shopping_mall_api.dto.payment.toss.response.TossResponse;
import com.shopping_mall_api.global.client.toss.TossClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class TossClientTest {
    private static final String BASE = "https://api.tosspayments.com/v1/payments";

    private MockRestServiceServer server;
    private TossClient tossClient;

    @BeforeEach
    void setUp(){
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE);
        server = MockRestServiceServer.bindTo(builder).build();
        tossClient = new TossClient(builder.build(), new ObjectMapper());
    }

    @Test
    void confirm_success_returnsPayment(){
        server.expect(requestTo(BASE + "/confirm"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.paymentKey").value("pk"))
                .andRespond(withSuccess("""
                        {"paymentKey":"pk","orderId":"123456","status":"DONE","totalAmount":1000}
                        """, MediaType.APPLICATION_JSON));

        TossResponse response = tossClient.confirm(new TossPaymentRequestDTO("pk", 123456L, 1000L));

        assertThat(response).isInstanceOf(Payment.class);
        assertThat(((Payment) response).status()).isEqualTo("DONE");
        server.verify();
    }

    @Test
    void confirm_error_returnsTossError(){
        server.expect(requestTo(BASE + "/confirm"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                        .body("""
                                {"code":"ALREADY_PROCESSED_PAYMENT","message":"이미 처리된 결제 입니다."}
                                """));

        TossResponse response = tossClient.confirm(new TossPaymentRequestDTO("pk", 123456L, 1000L));

        assertThat(response).isEqualTo(new TossError("ALREADY_PROCESSED_PAYMENT", "이미 처리된 결제 입니다."));
    }

    @Test
    void getPaymentByOrderId_callsOrderLookupApi(){
        server.expect(requestTo(BASE + "/orders/123456"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"paymentKey":"pk","orderId":"123456","status":"DONE","totalAmount":1000}
                        """, MediaType.APPLICATION_JSON));

        TossResponse response = tossClient.getPaymentByOrderId(123456L);

        assertThat(((Payment) response).paymentKey()).isEqualTo("pk");
        server.verify();
    }

    @Test
    void cancel_sendsReasonAndIdempotencyKey(){
        server.expect(requestTo(BASE + "/pk/cancel"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Idempotency-Key", "cancel-123456"))
                .andExpect(jsonPath("$.cancelReason").value("단순 변심"))
                .andRespond(withSuccess("""
                        {"paymentKey":"pk","orderId":"123456","status":"CANCELED","totalAmount":1000}
                        """, MediaType.APPLICATION_JSON));

        TossResponse response = tossClient.cancel("pk", "단순 변심", "cancel-123456");

        assertThat(((Payment) response).status()).isEqualTo("CANCELED");
        server.verify();
    }

    // OrderService는 ResourceAccessException을 "응답 없음"으로 보고 주문을 CANCELING에 둠
    @Test
    void cancel_timeout_throwsResourceAccessExceptionWithPaymentKeyInMessage(){
        server.expect(requestTo(BASE + "/pk-in-url/cancel"))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThatThrownBy(() -> tossClient.cancel("pk-in-url", "단순 변심", "cancel-123456"))
                .isInstanceOf(ResourceAccessException.class)
                // 메시지를 그대로 로그에 남기면 paymentKey가 노출됨
                .hasMessageContaining("pk-in-url");
    }

    @Test
    void cancel_serverErrorWithNonJsonBody_throwsHttpServerErrorException(){
        server.expect(requestTo(BASE + "/pk/cancel"))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY).contentType(MediaType.TEXT_HTML)
                        .body("<html>502 Bad Gateway</html>"));

        assertThatThrownBy(() -> tossClient.cancel("pk", "단순 변심", "cancel-123456"))
                .isInstanceOf(HttpServerErrorException.class);
    }

    // 5xx는 환불됐는지 알 수 없음 → 본문이 JSON이어도 거절(TossError)로 돌려주지 않음
    @Test
    void cancel_serverErrorWithJsonBody_throwsHttpServerErrorException(){
        server.expect(requestTo(BASE + "/pk-in-url/cancel"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR).contentType(MediaType.APPLICATION_JSON)
                        .body("""
                                {"code":"FAILED_INTERNAL_SYSTEM_PROCESSING","message":"내부 시스템 처리 작업이 실패했습니다."}
                                """));

        assertThatThrownBy(() -> tossClient.cancel("pk-in-url", "단순 변심", "cancel-123456"))
                .isInstanceOf(HttpServerErrorException.class)
                .hasMessageContaining("500")
                .hasMessageNotContaining("pk-in-url");
    }

    @Test
    void cancel_clientErrorWithJsonBody_returnsTossError(){
        server.expect(requestTo(BASE + "/pk/cancel"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
                        .body("""
                                {"code":"NOT_CANCELABLE_PAYMENT","message":"취소 할 수 없는 결제 입니다."}
                                """));

        TossResponse response = tossClient.cancel("pk", "단순 변심", "cancel-123456");

        assertThat(response).isEqualTo(new TossError("NOT_CANCELABLE_PAYMENT", "취소 할 수 없는 결제 입니다."));
    }

    // 5xx 구분은 환불 호출에만 적용. 승인·조회는 지금처럼 TossError
    @Test
    void confirmAndLookup_serverErrorWithJsonBody_returnsTossError(){
        String body = """
                {"code":"FAILED_INTERNAL_SYSTEM_PROCESSING","message":"내부 시스템 처리 작업이 실패했습니다."}
                """;
        server.expect(requestTo(BASE + "/confirm"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR).contentType(MediaType.APPLICATION_JSON).body(body));
        server.expect(requestTo(BASE + "/orders/123456"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR).contentType(MediaType.APPLICATION_JSON).body(body));

        assertThat(tossClient.confirm(new TossPaymentRequestDTO("pk", 123456L, 1000L))).isInstanceOf(TossError.class);
        assertThat(tossClient.getPaymentByOrderId(123456L)).isInstanceOf(TossError.class);
        server.verify();
    }
}
