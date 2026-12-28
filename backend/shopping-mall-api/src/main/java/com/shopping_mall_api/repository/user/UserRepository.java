package com.shopping_mall_api.repository.user;

import com.shopping_mall_api.entity.user.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    public Optional<User> findByEmail(String email);
    public boolean existsByEmail(String email);
    public List<User> findByNameAndPhoneNumber(String name, String phoneNumber);

    // 같은 회원의 주소록 변경을 한 번에 하나씩 처리하기 위한 행 잠금 (SELECT ... FOR UPDATE)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.userId = :userId")
    public Optional<User> findByIdForUpdate(@Param("userId") Long userId);
}
