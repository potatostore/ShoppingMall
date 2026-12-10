package com.shopping_mall_api.global.exception;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.stream.Stream;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// GlobalExceptionHandler의 공통 HTTP 상태코드·ApiResponse 직렬화 계약을 한 곳에서 검증
@WebMvcTest(controllers = GlobalExceptionHandlerTest.DummyController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({GlobalExceptionHandler.class, GlobalExceptionHandlerTest.DummyController.class})
class GlobalExceptionHandlerTest {
    @Autowired private MockMvc mockMvc;

    @RestController
    static class DummyController {
        @GetMapping("/test/business/{errorCode}")
        void throwBusinessException(@PathVariable ErrorCode errorCode,
                                    @RequestParam(required = false) String customMessage){
            if(customMessage != null){
                throw new NotFoundException(errorCode, customMessage);
            }
            throw switch(errorCode){
                case PRODUCT_OUT_OF_STOCK -> new OutOfStockException(errorCode);
                case ORDER_STATUS_INVALID -> new InvalidOrderStatusException(errorCode);
                case USER_ALREADY_EXIST -> new AlreadyExistException(errorCode);
                case INVALID_REFRESH_TOKEN -> new InvalidTokenException(errorCode);
                case TOSS_SERVER_ERROR -> new PaymentException(errorCode);
                default -> new NotFoundException(errorCode);
            };
        }

        @PostMapping("/test/validate")
        void validate(@Valid @RequestBody DummyRequest request){}

        @GetMapping("/test/number/{id}")
        void parseNumber(@PathVariable Long id){}

        @GetMapping("/test/unhandled")
        void throwUnhandled(){
            throw new RuntimeException("internal database detail should not leak");
        }
    }

    record DummyRequest(@NotBlank(message = "name must not be blank") String name){}

    static Stream<Arguments> businessExceptions(){
        return Stream.of(
                Arguments.of(ErrorCode.PRODUCT_OUT_OF_STOCK, 400),
                Arguments.of(ErrorCode.ORDER_STATUS_INVALID, 400),
                Arguments.of(ErrorCode.USER_ALREADY_EXIST, 400),
                Arguments.of(ErrorCode.INVALID_REFRESH_TOKEN, 401),
                Arguments.of(ErrorCode.ORDER_NOT_FOUND, 404),
                Arguments.of(ErrorCode.TOSS_SERVER_ERROR, 502)
        );
    }

    @ParameterizedTest(name = "{0} -> HTTP {1}")
    @MethodSource("businessExceptions")
    void businessException_mapsToErrorCodeStatusAndMessage(ErrorCode errorCode, int expectedStatus) throws Exception{
        mockMvc.perform(get("/test/business/{errorCode}", errorCode.name()))
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.status").value("error"))
                .andExpect(jsonPath("$.message").value(errorCode.getMessage()));
    }

    @Test
    void businessException_preservesCustomMessage() throws Exception{
        mockMvc.perform(get("/test/business/{errorCode}", ErrorCode.USER_NOT_FOUND.name())
                        .param("customMessage", "Cannot Found User (99)"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value("error"))
                .andExpect(jsonPath("$.message").value("Cannot Found User (99)"));
    }

    @Test
    void methodArgumentNotValid_returns400WithFieldMessage() throws Exception{
        mockMvc.perform(post("/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": ""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("error"))
                .andExpect(jsonPath("$.message").value("name must not be blank"));
    }

    @Test
    void typeMismatch_returns400ApiResponse() throws Exception{
        mockMvc.perform(get("/test/number/not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("error"))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void unhandledException_returns500AndHidesInternalMessage() throws Exception{
        mockMvc.perform(get("/test/unhandled"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value("error"))
                .andExpect(jsonPath("$.message").value("Internal Server Error"));
    }
}
