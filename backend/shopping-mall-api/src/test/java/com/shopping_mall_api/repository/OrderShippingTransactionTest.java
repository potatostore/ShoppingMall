package com.shopping_mall_api.repository;

import com.shopping_mall_api.dto.address.AddressCreateDTO;
import com.shopping_mall_api.dto.address.AddressUpdateDTO;
import com.shopping_mall_api.dto.order.OrderCreateDTO;
import com.shopping_mall_api.dto.order.OrderResponseDTO;
import com.shopping_mall_api.dto.order.ShippingInfoResponseDTO;
import com.shopping_mall_api.dto.order.orderItem.OrderItemCreateDTO;
import com.shopping_mall_api.dto.product.productDetail.ProductDetailCreateDTO;
import com.shopping_mall_api.entity.order.Order;
import com.shopping_mall_api.entity.order.OrderItem;
import com.shopping_mall_api.entity.order.OrderStatus;
import com.shopping_mall_api.entity.product.Product;
import com.shopping_mall_api.entity.user.User;
import com.shopping_mall_api.global.client.toss.TossClient;
import com.shopping_mall_api.global.config.JpaAuditingConfig;
import com.shopping_mall_api.global.exception.ErrorCode;
import com.shopping_mall_api.global.exception.GlobalShoppingMallException;
import com.shopping_mall_api.global.exception.NotFoundException;
import com.shopping_mall_api.repository.address.AddressRepository;
import com.shopping_mall_api.repository.order.OrderRepository;
import com.shopping_mall_api.repository.product.ProductRepository;
import com.shopping_mall_api.repository.user.UserRepository;
import com.shopping_mall_api.service.address.AddressService;
import com.shopping_mall_api.service.order.OrderService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

// 주문의 배송지 복사본이 실제 컬럼에 저장되고, 주소록 변경과 무관하게 남는지 검증
@DataJpaTest
@Import({JpaAuditingConfig.class, OrderService.class, AddressService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OrderShippingTransactionTest {
    @Autowired private OrderService orderService;
    @Autowired private AddressService addressService;
    @Autowired private OrderRepository orderRepository;
    @Autowired private AddressRepository addressRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private ProductRepository productRepository;

    @MockBean private TossClient tossClient;

    @AfterEach
    void cleanUp(){
        orderRepository.deleteAll();
        addressRepository.deleteAll();
        productRepository.deleteAll();
        userRepository.deleteAll();
    }

    private Long saveUser(String email){
        return userRepository.save(User.builder()
                .email(email)
                .logInPassword("encoded")
                .name("김민준")
                .role("USER")
                .phoneNumber("01011111111")
                .birthday(LocalDate.of(2000, 1, 1))
                .build()).getUserId();
    }

    private Long saveProduct(){
        return productRepository.save(Product.builder()
                .name("감자")
                .price(1000L)
                .stock(10L)
                .productDetailCreateDTOList(List.of(ProductDetailCreateDTO.builder().detail("detail").build()))
                .build()).getProductId();
    }

    private Long saveAddress(Long userId){
        return addressService.createAddress(userId, new AddressCreateDTO(
                "집", "홍길동", "01000000000", "00000", "테스트로 1", null, false)).addressId();
    }

    private static OrderCreateDTO order(Long productId, Long addressId, String deliveryRequest){
        return new OrderCreateDTO(
                List.of(OrderItemCreateDTO.builder().productId(productId).quantity(1L).build()),
                addressId, deliveryRequest);
    }

    private long stock(Long productId){
        return productRepository.findById(productId).orElseThrow().getStock();
    }

    @Test
    void orderKeepsItsCopyWhenAddressIsEditedOrDeleted(){
        Long userId = saveUser("snapshot@gmail.com");
        Long addressId = saveAddress(userId);
        OrderResponseDTO created = orderService.createOrder(userId, order(saveProduct(), addressId, " 문 앞 "));
        ShippingInfoResponseDTO expected = new ShippingInfoResponseDTO(
                "홍길동", "01000000000", "00000", "테스트로 1", null, "문 앞");
        assertThat(created.getShippingInfo()).isEqualTo(expected);

        addressService.updateAddress(userId, addressId,
                new AddressUpdateDTO(null, "새 이름", "01099999999", "11111", "바뀐 주소", "202호"));
        assertThat(orderService.getOrderWithUserId(userId, created.getOrderId()).getShippingInfo())
                .isEqualTo(expected);

        addressService.deleteAddress(userId, addressId);
        assertThat(orderService.getOrderWithUserId(userId, created.getOrderId()).getShippingInfo())
                .isEqualTo(expected);
    }

    @Test
    void createOrder_withoutAddressId_returns400_andStockIsUnchanged(){
        Long userId = saveUser("no-address@gmail.com");
        Long productId = saveProduct();

        GlobalShoppingMallException e = assertThrows(GlobalShoppingMallException.class,
                () -> orderService.createOrder(userId, order(productId, null, "문 앞")));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT_VALUE);
        assertThat(e.getMessage()).isEqualTo("addressId must not be null");
        assertThat(stock(productId)).isEqualTo(10L);
        assertThat(orderRepository.count()).isZero();
    }

    // 배송지 필수 전환 이전에 저장된 기존 주문(shippingInfo == null)은 조회·취소가 그대로 동작
    @Test
    void legacyOrderWithoutShippingInfo_stillLoadsAndCanBeCanceled(){
        Long userId = saveUser("legacy-no-address@gmail.com");
        Long productId = saveProduct();
        Order legacy = orderRepository.save(Order.builder()
                .user(userRepository.findById(userId).orElseThrow())
                .orderItemList(List.of(new OrderItem(productId, "감자", 1000L, 1L)))
                .orderStatus(OrderStatus.PENDING)
                .shippingInfo(null)
                .build());

        assertThat(orderService.getOrdersWithUserId(userId)).singleElement()
                .satisfies(found -> assertThat(found.getShippingInfo()).isNull());
        orderService.cancelOrder(userId, legacy.getOrderId(), null);
        assertThat(stock(productId)).isEqualTo(11L);
    }

    @Test
    void otherUsersAddress_returns404_andStockIsUnchanged(){
        Long owner = saveUser("address-owner@gmail.com");
        Long other = saveUser("address-other@gmail.com");
        Long addressId = saveAddress(owner);
        Long productId = saveProduct();

        NotFoundException e = assertThrows(NotFoundException.class,
                () -> orderService.createOrder(other, order(productId, addressId, null)));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ADDRESS_NOT_FOUND);
        assertThat(e.getMessage()).doesNotContain("홍길동", "01000000000", "테스트로");
        assertThat(stock(productId)).isEqualTo(10L);
        assertThat(orderRepository.count()).isZero();
    }
}
