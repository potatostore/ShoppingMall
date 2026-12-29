package com.shopping_mall_api.security;

import com.shopping_mall_api.controller.AddressController;
import com.shopping_mall_api.controller.AuthController;
import com.shopping_mall_api.controller.CartController;
import com.shopping_mall_api.controller.LikesController;
import com.shopping_mall_api.controller.OrderController;
import com.shopping_mall_api.controller.ProductController;
import com.shopping_mall_api.controller.UserController;
import com.shopping_mall_api.dto.auth.LogInResponseDTO;
import com.shopping_mall_api.global.security.JwtProvider;
import com.shopping_mall_api.global.security.SecurityConfig;
import com.shopping_mall_api.repository.redis.AccessTokenBlacklistRepository;
import com.shopping_mall_api.service.address.AddressService;
import com.shopping_mall_api.service.auth.AuthService;
import com.shopping_mall_api.service.cart.CartService;
import com.shopping_mall_api.service.likes.LikesService;
import com.shopping_mall_api.service.order.OrderService;
import com.shopping_mall_api.service.product.ProductService;
import com.shopping_mall_api.service.user.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.stream.Stream;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// SecurityConfig 전 엔드포인트 인가 매트릭스 (공개 / 로그인 필요 / ADMIN 전용 / 기본 거부) 검증
@WebMvcTest(controllers = {
        AddressController.class,
        AuthController.class,
        UserController.class,
        CartController.class,
        ProductController.class,
        LikesController.class,
        OrderController.class
})
@Import(SecurityConfig.class)
class SecurityAuthorizationMatrixTest {
    @Autowired private MockMvc mockMvc;

    @MockBean private AddressService addressService;
    @MockBean private AuthService authService;
    @MockBean private UserService userService;
    @MockBean private CartService cartService;
    @MockBean private ProductService productService;
    @MockBean private LikesService likesService;
    @MockBean private OrderService orderService;
    @MockBean private JwtProvider jwtProvider;
    @MockBean private AccessTokenBlacklistRepository accessTokenBlacklistRepository;

    private static final String LOGIN_BODY = """
            {"email":"user@gmail.com","logInPassword":"password123"}
            """;
    private static final String SIGNUP_BODY = """
            {"signUpName":"김민준","signUpEmail":"user@gmail.com","signUpPassword":"password123","signUpPhoneNumber":"01011111111","signUpBirthday":"2000-01-01"}
            """;
    private static final String CREATE_PRODUCT_BODY = """
            {"name":"감자 1kg","price":1000,"stock":10,"productDetailCreateDTOList":[{"detail":"detail"}]}
            """;
    private static final String PATCH_PRODUCT_BODY = """
            {"name":"감자 2kg"}
            """;
    private static final String ADD_CART_BODY = """
            {"productId":1,"quantity":1}
            """;
    private static final String PATCH_CART_BODY = """
            {"cartItemUpdateDTOList":[{"productId":1,"quantity":2}]}
            """;
    private static final String CREATE_ORDER_BODY = """
            {"orderItemCreateDTOList":[{"productId":1,"quantity":1}],"addressId":1}
            """;
    private static final String PATCH_ORDER_BODY = """
            {"orderItemResponseDTOList":[{"productId":1,"quantity":2}]}
            """;
    private static final String CREATE_ADDRESS_BODY = """
            {"recipientName":"홍길동","phoneNumber":"01000000000","zipCode":"00000","address1":"테스트로 1","isDefault":false}
            """;
    private static final String TOSS_AUTH_BODY = """
            {"paymentKey":"pk-test","orderId":1,"amount":1000}
            """;

    @BeforeEach
    void stubAuthCookies(){
        LogInResponseDTO dummyCookies = new LogInResponseDTO(
                ResponseCookie.from(JwtProvider.ACCESS_TOKEN_COOKIE, "access").path("/").build(),
                ResponseCookie.from(JwtProvider.REFRESH_TOKEN_COOKIE, "refresh").path("/").build()
        );
        when(authService.logIn(any())).thenReturn(dummyCookies);
        when(authService.reissue(any())).thenReturn(dummyCookies);
        when(authService.logOut(any(), any())).thenReturn(dummyCookies);
    }

    private RequestPostProcessor userAuth(){
        return authentication(new UsernamePasswordAuthenticationToken(
                1L, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))
        ));
    }

    private RequestPostProcessor adminAuth(){
        return authentication(new UsernamePasswordAuthenticationToken(
                99L, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
        ));
    }

    private MockHttpServletRequestBuilder buildRequest(HttpMethod method, String path, String body){
        MockHttpServletRequestBuilder builder = request(method, path);
        if(body != null){
            builder.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return builder;
    }

    static Stream<Arguments> publicEndpoints(){
        return Stream.of(
                Arguments.of(HttpMethod.POST, "/users/login", LOGIN_BODY),
                Arguments.of(HttpMethod.POST, "/users/signup", SIGNUP_BODY),
                Arguments.of(HttpMethod.POST, "/auth/reissue", null),
                Arguments.of(HttpMethod.GET, "/products", null),
                Arguments.of(HttpMethod.GET, "/products/1", null),
                Arguments.of(HttpMethod.GET, "/users/find-id?name=김민준&phoneNumber=01011111111", null)
        );
    }

    static Stream<Arguments> authenticatedEndpoints(){
        return Stream.of(
                Arguments.of(HttpMethod.POST, "/carts", ADD_CART_BODY),
                Arguments.of(HttpMethod.POST, "/orders", CREATE_ORDER_BODY),
                Arguments.of(HttpMethod.POST, "/orders/toss/payment/auth", TOSS_AUTH_BODY),
                Arguments.of(HttpMethod.POST, "/orders/1/cancel", null),
                Arguments.of(HttpMethod.POST, "/products/1/likes", null),
                Arguments.of(HttpMethod.GET, "/users/me", null),
                Arguments.of(HttpMethod.GET, "/carts/me", null),
                Arguments.of(HttpMethod.GET, "/orders/me", null),
                Arguments.of(HttpMethod.GET, "/orders/1", null),
                Arguments.of(HttpMethod.GET, "/products/1/likes/me", null),
                Arguments.of(HttpMethod.GET, "/users/me/likes", null),
                Arguments.of(HttpMethod.PATCH, "/users/me", "{}"),
                Arguments.of(HttpMethod.PATCH, "/carts/me", PATCH_CART_BODY),
                Arguments.of(HttpMethod.PATCH, "/orders/1", PATCH_ORDER_BODY),
                Arguments.of(HttpMethod.DELETE, "/users/logout", null),
                Arguments.of(HttpMethod.DELETE, "/users/me", null),
                Arguments.of(HttpMethod.DELETE, "/carts/items/1", null),
                Arguments.of(HttpMethod.DELETE, "/carts/me", null),
                Arguments.of(HttpMethod.DELETE, "/products/1/likes", null),
                Arguments.of(HttpMethod.GET, "/users/me/addresses", null),
                Arguments.of(HttpMethod.POST, "/users/me/addresses", CREATE_ADDRESS_BODY),
                Arguments.of(HttpMethod.PATCH, "/users/me/addresses/1", "{}"),
                Arguments.of(HttpMethod.PATCH, "/users/me/addresses/1/default", null),
                Arguments.of(HttpMethod.DELETE, "/users/me/addresses/1", null)
        );
    }

    static Stream<Arguments> adminEndpoints(){
        return Stream.of(
                Arguments.of(HttpMethod.POST, "/products", CREATE_PRODUCT_BODY),
                Arguments.of(HttpMethod.GET, "/users", null),
                Arguments.of(HttpMethod.GET, "/carts", null),
                Arguments.of(HttpMethod.GET, "/orders", null),
                Arguments.of(HttpMethod.PATCH, "/products/1", PATCH_PRODUCT_BODY),
                Arguments.of(HttpMethod.DELETE, "/products/1", null),
                Arguments.of(HttpMethod.DELETE, "/orders/1", null)
        );
    }

    @ParameterizedTest(name = "permitAll: {0} {1}")
    @MethodSource("publicEndpoints")
    void publicEndpoints_allowAnonymous(HttpMethod method, String path, String body) throws Exception{
        mockMvc.perform(buildRequest(method, path, body))
                .andExpect(status().isOk());
    }

    @ParameterizedTest(name = "authenticated (anonymous -> 401): {0} {1}")
    @MethodSource("authenticatedEndpoints")
    void authenticatedEndpoints_rejectAnonymousWith401(HttpMethod method, String path, String body) throws Exception{
        mockMvc.perform(buildRequest(method, path, body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value("error"))
                .andExpect(jsonPath("$.message").value("Invalid or missing access token"));
    }

    @ParameterizedTest(name = "authenticated (USER -> 200): {0} {1}")
    @MethodSource("authenticatedEndpoints")
    void authenticatedEndpoints_allowUser(HttpMethod method, String path, String body) throws Exception{
        mockMvc.perform(buildRequest(method, path, body).with(userAuth()))
                .andExpect(status().isOk());
    }

    @ParameterizedTest(name = "authenticated (ADMIN -> 200): {0} {1}")
    @MethodSource("authenticatedEndpoints")
    void authenticatedEndpoints_allowAdmin(HttpMethod method, String path, String body) throws Exception{
        mockMvc.perform(buildRequest(method, path, body).with(adminAuth()))
                .andExpect(status().isOk());
    }

    @ParameterizedTest(name = "ADMIN only (anonymous -> 401): {0} {1}")
    @MethodSource("adminEndpoints")
    void adminEndpoints_rejectAnonymousWith401(HttpMethod method, String path, String body) throws Exception{
        mockMvc.perform(buildRequest(method, path, body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value("error"))
                .andExpect(jsonPath("$.message").value("Invalid or missing access token"));
    }

    @ParameterizedTest(name = "ADMIN only (USER -> 403): {0} {1}")
    @MethodSource("adminEndpoints")
    void adminEndpoints_rejectUserWith403(HttpMethod method, String path, String body) throws Exception{
        mockMvc.perform(buildRequest(method, path, body).with(userAuth()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value("error"))
                .andExpect(jsonPath("$.message").value("Access denied"));
    }

    @ParameterizedTest(name = "ADMIN only (ADMIN -> 200): {0} {1}")
    @MethodSource("adminEndpoints")
    void adminEndpoints_allowAdmin(HttpMethod method, String path, String body) throws Exception{
        mockMvc.perform(buildRequest(method, path, body).with(adminAuth()))
                .andExpect(status().isOk());
    }

    @Test
    void unmappedEndpoint_defaultsToAdminOnly() throws Exception{
        mockMvc.perform(get("/unknown-admin-path"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value("error"));

        mockMvc.perform(get("/unknown-admin-path").with(userAuth()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value("error"))
                .andExpect(jsonPath("$.message").value("Access denied"));

        mockMvc.perform(get("/unknown-admin-path").with(adminAuth()))
                .andExpect(status().isNotFound());
    }

    @Test
    void corsPreflight_allowsConfiguredOriginAndRejectsUnknownOrigin() throws Exception{
        mockMvc.perform(options("/products")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));

        mockMvc.perform(options("/products")
                        .header("Origin", "https://evil.example.com")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }
}
