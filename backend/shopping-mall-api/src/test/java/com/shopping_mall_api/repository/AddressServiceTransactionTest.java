package com.shopping_mall_api.repository;

import com.shopping_mall_api.dto.address.AddressCreateDTO;
import com.shopping_mall_api.dto.address.AddressResponseDTO;
import com.shopping_mall_api.dto.address.AddressUpdateDTO;
import com.shopping_mall_api.entity.user.User;
import com.shopping_mall_api.global.config.JpaAuditingConfig;
import com.shopping_mall_api.global.exception.ErrorCode;
import com.shopping_mall_api.global.exception.GlobalShoppingMallException;
import com.shopping_mall_api.repository.address.AddressRepository;
import com.shopping_mall_api.repository.cart.CartRepository;
import com.shopping_mall_api.repository.user.UserRepository;
import com.shopping_mall_api.service.address.AddressService;
import com.shopping_mall_api.service.cart.CartService;
import com.shopping_mall_api.service.user.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

// 주소록의 기본 배송지 규칙, 개수 제한, 본인 확인, 동시 요청, 탈퇴를 실제 JPA·트랜잭션으로 검증
@DataJpaTest
@Import({JpaAuditingConfig.class, AddressService.class, UserService.class, CartService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class AddressServiceTransactionTest {
    @Autowired private AddressService addressService;
    @Autowired private UserService userService;
    @Autowired private AddressRepository addressRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private CartRepository cartRepository;
    @Autowired private PlatformTransactionManager transactionManager;

    @MockBean private PasswordEncoder passwordEncoder;

    @AfterEach
    void cleanUp(){
        addressRepository.deleteAll();
        cartRepository.deleteAll();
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

    private static AddressCreateDTO request(String label, boolean isDefault){
        return new AddressCreateDTO(label, "홍길동", "01000000000", "00000", "테스트로 1", "101호", isDefault);
    }

    private List<Long> defaultIds(Long userId){
        return addressService.getMyAddresses(userId).stream()
                .filter(AddressResponseDTO::isDefault)
                .map(AddressResponseDTO::addressId)
                .toList();
    }

    @Test
    void firstAddressBecomesDefault_andNewDefaultReplacesIt(){
        Long userId = saveUser("default@gmail.com");

        Long first = addressService.createAddress(userId, request("첫째", false)).addressId();
        Long second = addressService.createAddress(userId, request("둘째", false)).addressId();
        assertThat(defaultIds(userId)).containsExactly(first);

        Long third = addressService.createAddress(userId, request("셋째", true)).addressId();
        assertThat(defaultIds(userId)).containsExactly(third);

        addressService.setDefaultAddress(userId, second);
        assertThat(defaultIds(userId)).containsExactly(second);
        // 기본 먼저, 그다음 최근에 만든 순
        assertThat(addressService.getMyAddresses(userId))
                .extracting(AddressResponseDTO::addressId)
                .containsExactly(second, third, first);
    }

    @Test
    void deletingDefault_passesDefaultToNewestRemaining(){
        Long userId = saveUser("delete@gmail.com");
        Long first = addressService.createAddress(userId, request("첫째", false)).addressId();
        Long second = addressService.createAddress(userId, request("둘째", false)).addressId();
        Long third = addressService.createAddress(userId, request("셋째", false)).addressId();

        addressService.deleteAddress(userId, first);
        assertThat(defaultIds(userId)).containsExactly(third);

        addressService.deleteAddress(userId, second);
        assertThat(defaultIds(userId)).containsExactly(third);

        addressService.deleteAddress(userId, third);
        assertThat(addressService.getMyAddresses(userId)).isEmpty();
    }

    @Test
    void updateKeepsNullFieldsAndClearsEmptyOptionalFields(){
        Long userId = saveUser("update@gmail.com");
        Long addressId = addressService.createAddress(userId, request("집", false)).addressId();

        addressService.updateAddress(userId, addressId,
                new AddressUpdateDTO("", " 새 이름 ", null, null, null, ""));

        AddressResponseDTO updated = addressService.getMyAddresses(userId).getFirst();
        assertThat(updated.label()).isNull();
        assertThat(updated.address2()).isNull();
        assertThat(updated.recipientName()).isEqualTo("새 이름");
        assertThat(updated.phoneNumber()).isEqualTo("01000000000");
        assertThat(updated.address1()).isEqualTo("테스트로 1");
        assertThat(updated.isDefault()).isTrue();
    }

    @Test
    void eleventhAddressIsRejected(){
        Long userId = saveUser("limit@gmail.com");
        for(int i = 0; i < 10; i++){
            addressService.createAddress(userId, request("a" + i, false));
        }

        GlobalShoppingMallException e = assertThrows(GlobalShoppingMallException.class,
                () -> addressService.createAddress(userId, request("열한째", true)));

        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ADDRESS_LIMIT_EXCEEDED);
        assertThat(addressService.getMyAddresses(userId)).hasSize(10);
        assertThat(defaultIds(userId)).hasSize(1);
    }

    @Test
    void otherUsersAddressIsNotFound_andStaysUnchanged(){
        Long owner = saveUser("owner@gmail.com");
        Long other = saveUser("other@gmail.com");
        Long addressId = addressService.createAddress(owner, request("집", false)).addressId();

        List<Runnable> attempts = List.of(
                () -> addressService.updateAddress(other, addressId,
                        new AddressUpdateDTO("x", "x", null, null, null, null)),
                () -> addressService.deleteAddress(other, addressId),
                () -> addressService.setDefaultAddress(other, addressId)
        );
        for(Runnable attempt : attempts){
            GlobalShoppingMallException e = assertThrows(GlobalShoppingMallException.class, attempt::run);
            assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ADDRESS_NOT_FOUND);
            assertThat(e.getMessage()).doesNotContain("홍길동", "01000000000", "테스트로");
        }

        assertThat(addressService.getMyAddresses(owner)).singleElement()
                .satisfies(address -> assertThat(address.recipientName()).isEqualTo("홍길동"));
        assertThat(addressService.getMyAddresses(other)).isEmpty();
    }

    // 첫 요청의 트랜잭션이 열린 동안 두 번째 첫 배송지 요청은 기다려야 함. 안 기다리면 둘 다 "첫 배송지"라 기본이 2개가 됨
    @Test
    void concurrentFirstAddresses_leaveExactlyOneDefault() throws Exception{
        Long userId = saveUser("concurrent@gmail.com");
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        CountDownLatch secondDone = new CountDownLatch(1);

        CompletableFuture<Void> second = transaction.execute(status -> {
            addressService.createAddress(userId, request("첫째", false));

            CompletableFuture<Void> other = CompletableFuture.runAsync(() -> {
                try {
                    addressService.createAddress(userId, request("둘째", false));
                } finally {
                    secondDone.countDown();
                }
            });
            try {
                assertThat(secondDone.await(1, TimeUnit.SECONDS)).isFalse();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            return other;
        });
        second.get(5, TimeUnit.SECONDS);

        assertThat(addressService.getMyAddresses(userId)).hasSize(2);
        assertThat(defaultIds(userId)).hasSize(1);
    }

    @Test
    void userWithAddressesCanWithdraw(){
        Long userId = saveUser("withdraw@gmail.com");
        addressService.createAddress(userId, request("집", false));

        userService.deleteUser(userId);

        assertThat(userRepository.findById(userId)).isEmpty();
        assertThat(addressRepository.count()).isZero();
    }
}
