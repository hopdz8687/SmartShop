package com.smartshop.modules.voucher.repository;

import com.smartshop.modules.voucher.entity.Voucher;
import com.smartshop.modules.voucher.entity.VoucherScopeType;
import com.smartshop.modules.voucher.entity.VoucherStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface VoucherRepository extends JpaRepository<Voucher, Long> {

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndIdNot(String code, Long id);

    @Query("""
        SELECT v FROM Voucher v
        LEFT JOIN FETCH v.store s
        WHERE v.id = :id
    """)
    Optional<Voucher> findWithStoreById(@Param("id") Long id);

    @Query("""
        SELECT v FROM Voucher v
        LEFT JOIN FETCH v.store s
        WHERE UPPER(v.code) = UPPER(:code)
    """)
    Optional<Voucher> findWithStoreByCodeIgnoreCase(@Param("code") String code);

    @Query(
        value = "SELECT * FROM vouchers WHERE id IN (:ids) ORDER BY id ASC FOR UPDATE",
        nativeQuery = true
    )
    List<Voucher> findAllByIdInOrderByIdAscForUpdate(@Param("ids") List<Long> ids);

    @Query(
        value = """
            SELECT v FROM Voucher v
            LEFT JOIN FETCH v.store s
            WHERE v.scopeType IN :allowedScopes
              AND (:scopeType IS NULL OR v.scopeType = :scopeType)
              AND (:status IS NULL OR v.status = :status)
              AND (:keyword IS NULL OR LOWER(v.code) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(v.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
            ORDER BY v.createdAt DESC, v.id DESC
        """,
        countQuery = """
            SELECT COUNT(v) FROM Voucher v
            WHERE v.scopeType IN :allowedScopes
              AND (:scopeType IS NULL OR v.scopeType = :scopeType)
              AND (:status IS NULL OR v.status = :status)
              AND (:keyword IS NULL OR LOWER(v.code) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(v.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
        """
    )
    Page<Voucher> findAdminVouchers(
        @Param("allowedScopes") List<VoucherScopeType> allowedScopes,
        @Param("scopeType") VoucherScopeType scopeType,
        @Param("status") VoucherStatus status,
        @Param("keyword") String keyword,
        Pageable pageable
    );

    @Query(
        value = """
            SELECT v FROM Voucher v
            LEFT JOIN FETCH v.store s
            WHERE v.scopeType = com.smartshop.modules.voucher.entity.VoucherScopeType.STORE
              AND s.id = :storeId
              AND (:status IS NULL OR v.status = :status)
              AND (:keyword IS NULL OR LOWER(v.code) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(v.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
            ORDER BY v.createdAt DESC, v.id DESC
        """,
        countQuery = """
            SELECT COUNT(v) FROM Voucher v
            WHERE v.scopeType = com.smartshop.modules.voucher.entity.VoucherScopeType.STORE
              AND v.store.id = :storeId
              AND (:status IS NULL OR v.status = :status)
              AND (:keyword IS NULL OR LOWER(v.code) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(v.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
        """
    )
    Page<Voucher> findSellerVouchers(
        @Param("storeId") Long storeId,
        @Param("status") VoucherStatus status,
        @Param("keyword") String keyword,
        Pageable pageable
    );

    @Query(
        value = """
            SELECT v FROM Voucher v
            LEFT JOIN FETCH v.store s
            LEFT JOIN s.user su
            WHERE v.status = com.smartshop.modules.voucher.entity.VoucherStatus.ACTIVE
              AND v.startAt <= :now
              AND v.endAt >= :now
              AND (v.usageLimit IS NULL OR v.usedCount < v.usageLimit)
              AND (v.scopeType <> com.smartshop.modules.voucher.entity.VoucherScopeType.STORE
                   OR (s IS NOT NULL AND s.deletedAt IS NULL AND s.status = com.smartshop.modules.store.entity.StoreStatus.ACTIVE AND su IS NOT NULL AND su.deletedAt IS NULL AND su.status = com.smartshop.modules.user.entity.UserStatus.ACTIVE))
              AND (:scopeType IS NULL OR v.scopeType = :scopeType)
              AND (:storeId IS NULL OR s.id = :storeId)
            ORDER BY v.endAt ASC, v.id DESC
        """,
        countQuery = """
            SELECT COUNT(v) FROM Voucher v
            LEFT JOIN v.store s
            LEFT JOIN s.user su
            WHERE v.status = com.smartshop.modules.voucher.entity.VoucherStatus.ACTIVE
              AND v.startAt <= :now
              AND v.endAt >= :now
              AND (v.usageLimit IS NULL OR v.usedCount < v.usageLimit)
              AND (v.scopeType <> com.smartshop.modules.voucher.entity.VoucherScopeType.STORE
                   OR (s IS NOT NULL AND s.deletedAt IS NULL AND s.status = com.smartshop.modules.store.entity.StoreStatus.ACTIVE AND su IS NOT NULL AND su.deletedAt IS NULL AND su.status = com.smartshop.modules.user.entity.UserStatus.ACTIVE))
              AND (:scopeType IS NULL OR v.scopeType = :scopeType)
              AND (:storeId IS NULL OR s.id = :storeId)
        """
    )
    Page<Voucher> findPublicAvailableVouchers(
        @Param("scopeType") VoucherScopeType scopeType,
        @Param("storeId") Long storeId,
        @Param("now") LocalDateTime now,
        Pageable pageable
    );

    @Modifying
    @Query("""
        UPDATE Voucher v
        SET v.usedCount = v.usedCount + 1, v.updatedAt = :now
        WHERE v.id = :voucherId
          AND v.status = com.smartshop.modules.voucher.entity.VoucherStatus.ACTIVE
          AND v.startAt <= :now
          AND v.endAt >= :now
          AND (v.usageLimit IS NULL OR v.usedCount < v.usageLimit)
    """)
    int incrementUsedCountIfAvailable(
        @Param("voucherId") Long voucherId,
        @Param("now") LocalDateTime now
    );

    @Modifying
    @Query("""
        UPDATE Voucher v
        SET v.usedCount = v.usedCount - 1, v.updatedAt = :now
        WHERE v.id = :voucherId
          AND v.usedCount > 0
    """)
    int decrementUsedCountIfPositive(
        @Param("voucherId") Long voucherId,
        @Param("now") LocalDateTime now
    );
}
