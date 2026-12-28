package com.shopping_mall_api.service.address;

import com.shopping_mall_api.dto.address.AddressCreateDTO;
import com.shopping_mall_api.dto.address.AddressResponseDTO;
import com.shopping_mall_api.dto.address.AddressUpdateDTO;
import com.shopping_mall_api.entity.address.Address;
import com.shopping_mall_api.entity.user.User;
import com.shopping_mall_api.global.config.CheckConfig;
import com.shopping_mall_api.global.exception.AddressLimitExceededException;
import com.shopping_mall_api.global.exception.ErrorCode;
import com.shopping_mall_api.global.exception.NotFoundException;
import com.shopping_mall_api.repository.address.AddressRepository;
import com.shopping_mall_api.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

// 배송지(주소록) 관리. 예외 메시지에는 id만 담음 (주소·이름·번호는 로그에 남기지 않음)
// 쓰기 메서드는 첫 조회로 회원 행을 잠가, 같은 회원의 동시 요청에도 개수 제한과 "기본 배송지 1개"를 지킴
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AddressService {
    private static final int MAX_ADDRESSES_PER_USER = 10;

    private final AddressRepository addressRepository;
    private final UserRepository userRepository;

    // 첫 배송지이거나 isDefault=true면 기본 배송지로 지정하고 기존 기본 배송지는 해제
    @Transactional
    public AddressResponseDTO createAddress(Long userId, AddressCreateDTO addressCreateDTO){
        CheckConfig.npeCheck(userId, "userId");
        CheckConfig.npeCheck(addressCreateDTO, "addressCreateDTO");

        User user = lockUser(userId);
        List<Address> addresses = findAddresses(userId);

        if(addresses.size() >= MAX_ADDRESSES_PER_USER){
            throw new AddressLimitExceededException(ErrorCode.ADDRESS_LIMIT_EXCEEDED);
        }

        Address address = Address.builder()
                .user(user)
                .label(addressCreateDTO.label())
                .recipientName(addressCreateDTO.recipientName())
                .phoneNumber(addressCreateDTO.phoneNumber())
                .zipCode(addressCreateDTO.zipCode())
                .address1(addressCreateDTO.address1())
                .address2(addressCreateDTO.address2())
                .build();

        if(addresses.isEmpty() || addressCreateDTO.isDefault()){
            addresses.forEach(Address::unmarkDefault);
            address.markDefault();
        }

        return AddressResponseDTO.from(addressRepository.save(address));
    }

    public List<AddressResponseDTO> getMyAddresses(Long userId){
        CheckConfig.npeCheck(userId, "userId");

        return findAddresses(userId).stream()
                .map(AddressResponseDTO::from)
                .toList();
    }

    // 본인 배송지가 아니면 404 (남의 배송지 존재 여부 숨김)
    @Transactional
    public AddressResponseDTO updateAddress(Long userId, Long addressId, AddressUpdateDTO addressUpdateDTO){
        CheckConfig.npeCheck(userId, "userId");
        CheckConfig.npeCheck(addressId, "addressId");
        CheckConfig.npeCheck(addressUpdateDTO, "addressUpdateDTO");

        lockUser(userId);
        Address address = addressRepository.findByAddressIdAndUser_UserId(addressId, userId)
                .orElseThrow(() -> addressNotFound(addressId));

        address.update(
                addressUpdateDTO.label(),
                addressUpdateDTO.recipientName(),
                addressUpdateDTO.phoneNumber(),
                addressUpdateDTO.zipCode(),
                addressUpdateDTO.address1(),
                addressUpdateDTO.address2()
        );

        return AddressResponseDTO.from(address);
    }

    // 기본 배송지를 지우면 남은 배송지 중 가장 최근에 만든 것을 기본으로
    @Transactional
    public void deleteAddress(Long userId, Long addressId){
        CheckConfig.npeCheck(userId, "userId");
        CheckConfig.npeCheck(addressId, "addressId");

        lockUser(userId);
        List<Address> addresses = findAddresses(userId);
        Address target = pick(addresses, addressId);

        addressRepository.delete(target);

        if(target.isDefault()){
            addresses.stream()
                    .filter(address -> address != target)
                    .max(Comparator.comparing(Address::getAddressId))
                    .ifPresent(Address::markDefault);
        }
    }

    @Transactional
    public AddressResponseDTO setDefaultAddress(Long userId, Long addressId){
        CheckConfig.npeCheck(userId, "userId");
        CheckConfig.npeCheck(addressId, "addressId");

        lockUser(userId);
        List<Address> addresses = findAddresses(userId);
        Address target = pick(addresses, addressId);

        addresses.forEach(Address::unmarkDefault);
        target.markDefault();

        return AddressResponseDTO.from(target);
    }

    // MySQL REPEATABLE READ에서 앞 요청이 커밋한 주소를 읽으려면 이 잠금 조회가 트랜잭션의 첫 조회여야 함
    private User lockUser(Long userId){
        return userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.USER_NOT_FOUND, "Cannot Found User (" + userId + ")"));
    }

    private List<Address> findAddresses(Long userId){
        return addressRepository.findByUser_UserIdOrderByIsDefaultDescAddressIdDesc(userId);
    }

    private static Address pick(List<Address> addresses, Long addressId){
        return addresses.stream()
                .filter(address -> address.getAddressId().equals(addressId))
                .findFirst()
                .orElseThrow(() -> addressNotFound(addressId));
    }

    private static NotFoundException addressNotFound(Long addressId){
        return new NotFoundException(ErrorCode.ADDRESS_NOT_FOUND, "Cannot Found Address (" + addressId + ")");
    }
}
