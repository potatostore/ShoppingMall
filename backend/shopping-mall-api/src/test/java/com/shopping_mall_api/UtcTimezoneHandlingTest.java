package com.shopping_mall_api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.shopping_mall_api.dto.address.AddressCreateDTO;
import com.shopping_mall_api.dto.likes.LikedProductResponseDTO;
import com.shopping_mall_api.dto.order.OrderCreateDTO;
import com.shopping_mall_api.dto.order.OrderResponseDTO;
import com.shopping_mall_api.dto.order.orderItem.OrderItemCreateDTO;
import com.shopping_mall_api.dto.product.productDetail.ProductDetailCreateDTO;
import com.shopping_mall_api.entity.address.Address;
import com.shopping_mall_api.entity.likes.Likes;
import com.shopping_mall_api.entity.order.Order;
import com.shopping_mall_api.entity.order.OrderItem;
import com.shopping_mall_api.entity.order.OrderStatus;
import com.shopping_mall_api.entity.product.Product;
import com.shopping_mall_api.entity.user.User;
import com.shopping_mall_api.global.client.toss.TossClient;
import com.shopping_mall_api.global.constant.ApiURLNames;
import com.shopping_mall_api.repository.address.AddressRepository;
import com.shopping_mall_api.repository.likes.LikesRepository;
import com.shopping_mall_api.repository.order.OrderRepository;
import com.shopping_mall_api.repository.product.ProductRepository;
import com.shopping_mall_api.repository.user.UserRepository;
import com.shopping_mall_api.service.address.AddressService;
import com.shopping_mall_api.service.likes.LikesService;
import com.shopping_mall_api.service.order.OrderService;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.core.io.PathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Properties;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
class UtcTimezoneHandlingTest {
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Autowired private UserRepository userRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private AddressRepository addressRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private LikesRepository likesRepository;

    @Autowired private AddressService addressService;
    @Autowired private OrderService orderService;
    @Autowired private LikesService likesService;

    @MockBean private TossClient tossClient;

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        likesRepository.deleteAll();
        orderRepository.deleteAll();
        addressRepository.deleteAll();
        productRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void jvmDefaultTimeZone_isResetToUtcEvenFromAsiaSeoul() {
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
            new ShoppingMallApiApplication().initTimeZone();

            assertThat(TimeZone.getDefault().getID()).isEqualTo("UTC");
            assertThat(ZoneId.systemDefault()).isEqualTo(ZoneId.of("UTC"));
        } finally {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        }
    }

    @Test
    void hibernateAndJacksonAndMainConfig_areConfiguredForUtc() {
        assertThat(entityManagerFactory.getProperties().get("hibernate.jdbc.time_zone")).isEqualTo("UTC");
        assertThat(objectMapper.getSerializationConfig().getTimeZone().getID()).isEqualTo("UTC");
        assertThat(objectMapper.getDeserializationConfig().getTimeZone().getID()).isEqualTo("UTC");
        assertThat(objectMapper.isEnabled(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)).isFalse();

        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new PathResource("src/main/resources/application.yml"));
        Properties mainProps = yaml.getObject();

        assertThat(mainProps).isNotNull();
        assertThat(mainProps.getProperty("spring.jpa.properties.hibernate.jdbc.time_zone")).isEqualTo("UTC");
        assertThat(mainProps.getProperty("spring.jackson.time-zone")).isEqualTo("UTC");
        assertThat(mainProps.getProperty("spring.jackson.serialization.write-dates-as-timestamps")).isEqualTo("false");
        assertThat(mainProps.getProperty("spring.datasource.url"))
                .contains("connectionTimeZone=UTC")
                .contains("forceConnectionTimeZoneToSession=true")
                .doesNotContain("serverTimezone");
    }

    @Test
    void jpaAuditingAndJdbcStorage_persistUtcTimestampAndDoNotTriggerFalseExpiration() {
        Instant beforeUtc = Instant.now().truncatedTo(ChronoUnit.MICROS);

        User user = userRepository.save(User.builder()
                .email("utc-audit@gmail.com")
                .logInPassword("encoded")
                .name("김민준")
                .role("USER")
                .phoneNumber("01011111111")
                .birthday(LocalDate.of(2000, 1, 1))
                .build());
        Product product = productRepository.save(Product.builder()
                .name("코트")
                .price(10000L)
                .stock(10L)
                .productDetailCreateDTOList(List.of(new ProductDetailCreateDTO("detail")))
                .build());
        Long addressId = addressService.createAddress(user.getUserId(), new AddressCreateDTO(
                "집", "홍길동", "01000000000", "00000", "테스트로 1", null, true)).addressId();
        OrderResponseDTO createdOrder = orderService.createOrder(user.getUserId(), new OrderCreateDTO(
                List.of(OrderItemCreateDTO.builder().productId(product.getProductId()).quantity(1L).build()),
                addressId, "문 앞"));
        likesService.like(user.getUserId(), product.getProductId());

        Instant afterUtc = Instant.now().plusSeconds(1);

        Order savedOrder = orderRepository.findById(createdOrder.getOrderId()).orElseThrow();
        Address savedAddress = addressRepository.findById(addressId).orElseThrow();
        Product savedProduct = productRepository.findById(product.getProductId()).orElseThrow();
        Likes savedLike = likesRepository.findByUser_UserIdOrderByIdDesc(user.getUserId()).getFirst();

        assertThat(savedOrder.getCreatedAt().toInstant(ZoneOffset.UTC)).isBetween(beforeUtc, afterUtc);
        assertThat(savedOrder.getUpdatedAt().toInstant(ZoneOffset.UTC)).isBetween(beforeUtc, afterUtc);
        assertThat(savedAddress.getCreatedAt().toInstant(ZoneOffset.UTC)).isBetween(beforeUtc, afterUtc);
        assertThat(savedProduct.getCreatedAt().toInstant(ZoneOffset.UTC)).isBetween(beforeUtc, afterUtc);
        assertThat(savedLike.getCreatedAt().toInstant(ZoneOffset.UTC)).isBetween(beforeUtc, afterUtc);
        assertThat(createdOrder.getCreatedAt()).isBetween(beforeUtc, afterUtc);

        LocalDateTime rawDbCreatedAt = jdbcTemplate.queryForObject(
                "select created_at from orders where order_id = ?",
                LocalDateTime.class,
                savedOrder.getOrderId());
        assertThat(rawDbCreatedAt).isNotNull();
        assertThat(rawDbCreatedAt.toInstant(ZoneOffset.UTC)).isBetween(beforeUtc, afterUtc);

        // 방금 생성된 PENDING 주문이 시간대 불일치(9시간 오차)로 30분 만료 대상에 잘못 잡히지 않아야 함
        assertThat(orderService.findStalePendingOrderIds(LocalDateTime.now().minusMinutes(30), 100))
                .doesNotContain(savedOrder.getOrderId());
    }

    @Test
    void apiResponses_serializeTimestampsAsIso8601UtcWithZ_andKeepBirthdayDateUnshifted() throws Exception {
        User user = userRepository.save(User.builder()
                .email("utc-api@gmail.com")
                .logInPassword("encoded")
                .name("김민준")
                .role("USER")
                .phoneNumber("01011111111")
                .birthday(LocalDate.of(2000, 1, 1))
                .build());
        Product product = productRepository.save(Product.builder()
                .name("니트")
                .price(25000L)
                .stock(5L)
                .productDetailCreateDTOList(List.of(new ProductDetailCreateDTO("detail")))
                .build());
        Long addressId = addressService.createAddress(user.getUserId(), new AddressCreateDTO(
                "집", "홍길동", "01000000000", "00000", "테스트로 1", null, true)).addressId();
        OrderResponseDTO createdOrder = orderService.createOrder(user.getUserId(), new OrderCreateDTO(
                List.of(OrderItemCreateDTO.builder().productId(product.getProductId()).quantity(1L).build()),
                addressId, null));
        likesService.like(user.getUserId(), product.getProductId());

        // 한국 시각 2026-09-09 00:30:00 KST = UTC 2026-09-08 15:30:00 (자정 경계 검증)
        LocalDateTime utcStored = LocalDateTime.of(2026, 9, 8, 15, 30, 0);
        jdbcTemplate.update("update orders set created_at = ? where order_id = ?", utcStored, createdOrder.getOrderId());
        jdbcTemplate.update("update likes set created_at = ? where user_id = ?", utcStored, user.getUserId());

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                user.getUserId(), null, List.of(new SimpleGrantedAuthority("ROLE_USER"))
        ));

        mockMvc.perform(get(ApiURLNames.orderURL + ApiURLNames.findOrdersWithUserIdURL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].createdAt").value("2026-09-08T15:30:00Z"));

        mockMvc.perform(get(ApiURLNames.orderURL + ApiURLNames.findOrderURL, createdOrder.getOrderId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.createdAt").value("2026-09-08T15:30:00Z"));

        mockMvc.perform(get(ApiURLNames.myLikesURL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].likedAt").value("2026-09-08T15:30:00Z"));

        mockMvc.perform(get(ApiURLNames.userURL + ApiURLNames.findUserURL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.birthday").value("2000-01-01"));

        // 프론트가 응답 문자열("...Z")을 Asia/Seoul로 변환하면 한국 날짜(2026-09-09 00:30)가 정확히 복원됨
        ZonedDateTime kst = Instant.parse("2026-09-08T15:30:00Z").atZone(ZoneId.of("Asia/Seoul"));
        assertThat(kst.toLocalDate()).isEqualTo(LocalDate.of(2026, 9, 9));
        assertThat(kst.getHour()).isEqualTo(0);
        assertThat(kst.getMinute()).isEqualTo(30);
    }

    @Test
    void dtoNullTimestamps_areHandledWithoutNullPointerException() throws Exception {
        User user = User.builder()
                .email("null-ts@gmail.com")
                .logInPassword("encoded")
                .name("김민준")
                .role("USER")
                .phoneNumber("01011111111")
                .birthday(LocalDate.of(2000, 1, 1))
                .build();
        Order unpersistedOrder = Order.builder()
                .user(user)
                .orderItemList(List.of(new OrderItem(1L, "코트", 10000L, 1L)))
                .orderStatus(OrderStatus.PENDING)
                .build();

        OrderResponseDTO orderDto = new OrderResponseDTO(unpersistedOrder);
        LikedProductResponseDTO likedDto = new LikedProductResponseDTO(1L, "코트", 10000L, 5L, (LocalDateTime) null);

        assertThat(orderDto.getCreatedAt()).isNull();
        assertThat(likedDto.likedAt()).isNull();
        assertThat(objectMapper.writeValueAsString(orderDto)).contains("\"createdAt\":null");
        assertThat(objectMapper.writeValueAsString(likedDto)).contains("\"likedAt\":null");
    }
}
