package com.smartshop.modules.address.repository;

import com.smartshop.modules.address.entity.Address;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AddressRepository extends JpaRepository<Address, Long> {

    List<Address> findByUserIdOrderByIsDefaultDescUpdatedAtDescIdDesc(Long userId);

    long countByUserId(Long userId);

    Optional<Address> findFirstByUserIdOrderByUpdatedAtDescIdDesc(Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE Address a
        SET a.isDefault = false,
            a.updatedAt = :now
        WHERE a.user.id = :userId
          AND a.isDefault = true
        """)
    int clearDefaultForUser(@Param("userId") Long userId, @Param("now") LocalDateTime now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE Address a
        SET a.isDefault = true,
            a.updatedAt = :now
        WHERE a.id = :id
          AND a.user.id = :userId
        """)
    int markAsDefault(
        @Param("id") Long id,
        @Param("userId") Long userId,
        @Param("now") LocalDateTime now
    );
}
