package com.shopping_mall_api.repository.address;

import com.shopping_mall_api.entity.address.Address;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AddressRepository extends JpaRepository<Address, Long> {
    // 기본 배송지 먼저, 그다음 최근에 만든 순
    List<Address> findByUser_UserIdOrderByIsDefaultDescAddressIdDesc(Long userId);

    // 본인 배송지만
    Optional<Address> findByAddressIdAndUser_UserId(Long addressId, Long userId);

    // 회원 탈퇴용
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Address a where a.user.userId = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);
}
