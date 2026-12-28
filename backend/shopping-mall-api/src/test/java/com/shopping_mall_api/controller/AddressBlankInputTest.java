package com.shopping_mall_api.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopping_mall_api.dto.address.AddressCreateDTO;
import com.shopping_mall_api.dto.address.AddressResponseDTO;
import com.shopping_mall_api.entity.address.Address;
import com.shopping_mall_api.entity.order.ShippingInfo;
import com.shopping_mall_api.entity.user.User;
import com.shopping_mall_api.global.constant.ApiURLNames;
import com.shopping_mall_api.repository.address.AddressRepository;
import com.shopping_mall_api.repository.user.UserRepository;
import com.shopping_mall_api.service.address.AddressService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// 전각 공백(U+3000)만 있는 값은 @NotBlank(trim)와 \S는 통과하고 String.isBlank()에는 걸림
// 검증과 엔티티의 판단이 어긋나면 500이 되므로 실제 서비스까지 태워 400인지 확인
@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
class AddressBlankInputTest {
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AddressService addressService;
    @Autowired private AddressRepository addressRepository;
    @Autowired private UserRepository userRepository;

    private static final String URL = ApiURLNames.addressURL;
    private static final String IDEOGRAPHIC_SPACE = "\u3000";

    private Long userId;

    @BeforeEach
    void logIn(){
        userId = userRepository.save(User.builder()
                .email("blank@gmail.com")
                .logInPassword("encoded")
                .name("김민준")
                .role("USER")
                .phoneNumber("01011111111")
                .birthday(LocalDate.of(2000, 1, 1))
                .build()).getUserId();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                userId, null, List.of(new SimpleGrantedAuthority("USER"))
        ));
    }

    @AfterEach
    void cleanUp(){
        SecurityContextHolder.clearContext();
        addressRepository.deleteAll();
        userRepository.deleteAll();
    }

    private static Map<String, Object> validBody(){
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("label", "집");
        body.put("recipientName", "홍길동");
        body.put("phoneNumber", "01000000000");
        body.put("zipCode", "00000");
        body.put("address1", "테스트로 1");
        body.put("address2", "101호");
        return body;
    }

    private AddressResponseDTO saveAddress(){
        return addressService.createAddress(userId,
                new AddressCreateDTO("집", "홍길동", "01000000000", "00000", "테스트로 1", "101호", false));
    }

    @ParameterizedTest
    @CsvSource({
            "recipientName, recipientName must not be blank",
            "address1, address1 must not be blank"
    })
    void create_fullWidthSpaceOnlyRequiredField_returns400(String field, String message) throws Exception{
        Map<String, Object> body = validBody();
        body.put(field, IDEOGRAPHIC_SPACE);

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(message));

        assertThat(addressRepository.count()).isZero();
    }

    @ParameterizedTest
    @CsvSource({
            "recipientName, recipientName must not be blank",
            "address1, address1 must not be blank"
    })
    void update_fullWidthSpaceOnlyRequiredField_returns400(String field, String message) throws Exception{
        AddressResponseDTO saved = saveAddress();

        mockMvc.perform(patch(URL + "/" + saved.addressId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(field, IDEOGRAPHIC_SPACE))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(message));

        assertThat(addressService.getMyAddresses(userId)).containsExactly(saved);
    }

    @Test
    void fullWidthSpaceOnlyDeliveryRequest_isStoredAsNull(){
        Address address = Address.builder()
                .user(userRepository.getReferenceById(userId))
                .recipientName("홍길동")
                .phoneNumber("01000000000")
                .zipCode("00000")
                .address1("테스트로 1")
                .build();

        assertThat(ShippingInfo.from(address, IDEOGRAPHIC_SPACE).getDeliveryRequest()).isNull();
    }

    // 선택 칸은 공백뿐이면 비운 것으로 저장 (필수 칸과 달리 거절하지 않음)
    @ParameterizedTest
    @ValueSource(strings = {"label", "address2"})
    void fullWidthSpaceOnlyOptionalField_isStoredAsNull(String field) throws Exception{
        Map<String, Object> body = validBody();
        body.put(field, IDEOGRAPHIC_SPACE);

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data." + field).value((Object) null));

        AddressResponseDTO saved = saveAddress();
        mockMvc.perform(patch(URL + "/" + saved.addressId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(field, IDEOGRAPHIC_SPACE))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data." + field).value((Object) null));
    }
}
