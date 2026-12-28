package com.shopping_mall_api.controller;

import com.shopping_mall_api.dto.address.AddressCreateDTO;
import com.shopping_mall_api.dto.address.AddressResponseDTO;
import com.shopping_mall_api.dto.address.AddressUpdateDTO;
import com.shopping_mall_api.global.constant.ApiURLNames;
import com.shopping_mall_api.global.exception.AddressLimitExceededException;
import com.shopping_mall_api.global.exception.ErrorCode;
import com.shopping_mall_api.global.exception.NotFoundException;
import com.shopping_mall_api.service.address.AddressService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AddressController.class)
@AutoConfigureMockMvc(addFilters = false)
class AddressControllerTest {
    @Autowired private MockMvc mockMvc;

    @MockBean private AddressService addressService;

    private static final String URL = ApiURLNames.addressURL;
    private static final AddressResponseDTO RESPONSE = new AddressResponseDTO(
            7L, "집", "홍길동", "01000000000", "00000", "테스트로 1", null, true);

    @BeforeEach
    void logIn(){
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                1L, null, List.of(new SimpleGrantedAuthority("USER"))
        ));
    }

    @AfterEach
    void logOut(){
        SecurityContextHolder.clearContext();
    }

    @Test
    void createAddress_readsAndWritesIsDefaultKey() throws Exception{
        when(addressService.createAddress(eq(1L), any(AddressCreateDTO.class))).thenReturn(RESPONSE);

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"recipientName":"홍길동","phoneNumber":"01000000000","zipCode":"00000","address1":"테스트로 1","isDefault":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.addressId").value(7))
                .andExpect(jsonPath("$.data.isDefault").value(true))
                .andExpect(jsonPath("$.data.default").doesNotExist())
                .andExpect(jsonPath("$.data.address2").value((Object) null));

        ArgumentCaptor<AddressCreateDTO> captor = ArgumentCaptor.forClass(AddressCreateDTO.class);
        verify(addressService).createAddress(eq(1L), captor.capture());
        assertThat(captor.getValue().isDefault()).isTrue();
        assertThat(captor.getValue().toString()).doesNotContain("홍길동", "01000000000", "테스트로");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            // 받는 사람 없음
            "{\"phoneNumber\":\"01000000000\",\"zipCode\":\"00000\",\"address1\":\"a\"}",
            // 번호 형식
            "{\"recipientName\":\"a\",\"phoneNumber\":\"010-0000-0000\",\"zipCode\":\"00000\",\"address1\":\"a\"}",
            // 우편번호 형식
            "{\"recipientName\":\"a\",\"phoneNumber\":\"01000000000\",\"zipCode\":\"0000\",\"address1\":\"a\"}",
            // 주소 공백
            "{\"recipientName\":\"a\",\"phoneNumber\":\"01000000000\",\"zipCode\":\"00000\",\"address1\":\"  \"}",
            // 배송지 이름 21자
            "{\"label\":\"123456789012345678901\",\"recipientName\":\"a\",\"phoneNumber\":\"01000000000\",\"zipCode\":\"00000\",\"address1\":\"a\"}"
    })
    void createAddress_invalidInput_returns400(String body) throws Exception{
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("error"));

        verifyNoInteractions(addressService);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"recipientName\":\"\"}",
            "{\"phoneNumber\":\"\"}",
            "{\"zipCode\":\"\"}",
            "{\"address1\":\"   \"}"
    })
    void updateAddress_blankRequiredField_returns400(String body) throws Exception{
        mockMvc.perform(patch(URL + "/7").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(addressService);
    }

    @Test
    void updateAddress_emptyLabelAndAddress2AreAccepted() throws Exception{
        when(addressService.updateAddress(eq(1L), eq(7L), any(AddressUpdateDTO.class))).thenReturn(RESPONSE);

        mockMvc.perform(patch(URL + "/7")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"\",\"address2\":\"\"}"))
                .andExpect(status().isOk());

        ArgumentCaptor<AddressUpdateDTO> captor = ArgumentCaptor.forClass(AddressUpdateDTO.class);
        verify(addressService).updateAddress(eq(1L), eq(7L), captor.capture());
        assertThat(captor.getValue().label()).isEmpty();
        assertThat(captor.getValue().recipientName()).isNull();
    }

    @Test
    void createAddress_overLimit_returns400() throws Exception{
        when(addressService.createAddress(eq(1L), any(AddressCreateDTO.class)))
                .thenThrow(new AddressLimitExceededException(ErrorCode.ADDRESS_LIMIT_EXCEEDED));

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"recipientName":"a","phoneNumber":"01000000000","zipCode":"00000","address1":"a"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Address limit exceeded"));
    }

    @Test
    void setDefaultAddress_notMine_returns404() throws Exception{
        when(addressService.setDefaultAddress(1L, 99L))
                .thenThrow(new NotFoundException(ErrorCode.ADDRESS_NOT_FOUND));

        mockMvc.perform(patch(URL + "/99/default"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value("error"));
    }

    @Test
    void getAndDelete_passLoggedInUser() throws Exception{
        when(addressService.getMyAddresses(1L)).thenReturn(List.of(RESPONSE));

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].isDefault").value(true));
        mockMvc.perform(delete(URL + "/7"))
                .andExpect(status().isOk())
                .andExpect(content().string(""));

        verify(addressService).deleteAddress(1L, 7L);
    }
}
