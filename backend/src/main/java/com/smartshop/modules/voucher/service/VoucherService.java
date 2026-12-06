package com.smartshop.modules.voucher.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.voucher.dto.PublicVoucherResponse;
import com.smartshop.modules.voucher.dto.VoucherCreateRequest;
import com.smartshop.modules.voucher.dto.VoucherManageResponse;
import com.smartshop.modules.voucher.dto.VoucherStatusUpdateRequest;
import com.smartshop.modules.voucher.dto.VoucherUpdateRequest;
import com.smartshop.modules.voucher.entity.Voucher;
import com.smartshop.modules.voucher.entity.VoucherDiscountType;
import com.smartshop.modules.voucher.entity.VoucherScopeType;
import com.smartshop.modules.voucher.entity.VoucherStatus;
import com.smartshop.modules.voucher.repository.VoucherRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

@Service
public class VoucherService {

    private static final List<VoucherScopeType> ADMIN_SCOPES = List.of(
        VoucherScopeType.PLATFORM,
        VoucherScopeType.SHIPPING
    );
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private final VoucherRepository voucherRepository;
    private final StoreRepository storeRepository;
    private final UserRepository userRepository;

    public VoucherService(
        VoucherRepository voucherRepository,
        StoreRepository storeRepository,
        UserRepository userRepository
    ) {
        this.voucherRepository = voucherRepository;
        this.storeRepository = storeRepository;
        this.userRepository = userRepository;
    }

    // ─── Admin Management (PLATFORM & SHIPPING only) ────────────────────────────

    @Transactional(readOnly = true)
    public Page<VoucherManageResponse> listAdminVouchers(
        VoucherScopeType scopeType,
        VoucherStatus status,
        String keyword,
        Pageable pageable
    ) {
        if (scopeType == VoucherScopeType.STORE) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_VOUCHER_SCOPE",
                "Admin voucher management only supports PLATFORM and SHIPPING scopes"
            );
        }
        LocalDateTime now = LocalDateTime.now();
        return voucherRepository
            .findAdminVouchers(ADMIN_SCOPES, scopeType, status, trimToNull(keyword), pageable)
            .map(v -> VoucherManageResponse.from(v, now));
    }

    @Transactional(readOnly = true)
    public VoucherManageResponse getAdminVoucher(Long id) {
        Voucher voucher = findAdminManagedVoucher(id);
        return VoucherManageResponse.from(voucher, LocalDateTime.now());
    }

    @Transactional
    public VoucherManageResponse createAdminVoucher(Long adminUserId, VoucherCreateRequest request) {
        if (request.getScopeType() == VoucherScopeType.STORE) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_VOUCHER_SCOPE",
                "Admin cannot create STORE vouchers"
            );
        }
        return createVoucherInternal(adminUserId, null, request.getScopeType(), request);
    }

    @Transactional
    public VoucherManageResponse updateAdminVoucher(Long id, VoucherUpdateRequest request) {
        Voucher voucher = findAdminManagedVoucher(id);
        if (request.getScopeType() != null && request.getScopeType() == VoucherScopeType.STORE) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_VOUCHER_SCOPE",
                "Admin cannot change voucher scope to STORE"
            );
        }
        if (request.getScopeType() != null) {
            voucher.setScopeType(request.getScopeType());
        }
        return updateVoucherInternal(voucher, request);
    }

    @Transactional
    public VoucherManageResponse updateAdminVoucherStatus(Long id, VoucherStatusUpdateRequest request) {
        Voucher voucher = findAdminManagedVoucher(id);
        voucher.setStatus(request.getStatus());
        Voucher saved = voucherRepository.saveAndFlush(voucher);
        return VoucherManageResponse.from(saved, LocalDateTime.now());
    }

    // ─── Seller Management (STORE only, scoped to own Store) ────────────────────

    @Transactional(readOnly = true)
    public Page<VoucherManageResponse> listSellerVouchers(
        Long sellerUserId,
        VoucherStatus status,
        String keyword,
        Pageable pageable
    ) {
        Store store = resolveSellerStore(sellerUserId);
        LocalDateTime now = LocalDateTime.now();
        return voucherRepository
            .findSellerVouchers(store.getId(), status, trimToNull(keyword), pageable)
            .map(v -> VoucherManageResponse.from(v, now));
    }

    @Transactional(readOnly = true)
    public VoucherManageResponse getSellerVoucher(Long sellerUserId, Long id) {
        Store store = resolveSellerStore(sellerUserId);
        Voucher voucher = findSellerOwnedVoucher(id, store.getId());
        return VoucherManageResponse.from(voucher, LocalDateTime.now());
    }

    @Transactional
    public VoucherManageResponse createSellerVoucher(Long sellerUserId, VoucherCreateRequest request) {
        if (request.getScopeType() != VoucherScopeType.STORE) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_VOUCHER_SCOPE",
                "Seller can only create STORE vouchers"
            );
        }
        Store store = resolveSellerStore(sellerUserId);
        return createVoucherInternal(sellerUserId, store, VoucherScopeType.STORE, request);
    }

    @Transactional
    public VoucherManageResponse updateSellerVoucher(Long sellerUserId, Long id, VoucherUpdateRequest request) {
        if (request.getScopeType() != null && request.getScopeType() != VoucherScopeType.STORE) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_VOUCHER_SCOPE",
                "Seller cannot change voucher scope away from STORE"
            );
        }
        Store store = resolveSellerStore(sellerUserId);
        Voucher voucher = findSellerOwnedVoucher(id, store.getId());
        return updateVoucherInternal(voucher, request);
    }

    @Transactional
    public VoucherManageResponse updateSellerVoucherStatus(
        Long sellerUserId,
        Long id,
        VoucherStatusUpdateRequest request
    ) {
        Store store = resolveSellerStore(sellerUserId);
        Voucher voucher = findSellerOwnedVoucher(id, store.getId());
        voucher.setStatus(request.getStatus());
        Voucher saved = voucherRepository.saveAndFlush(voucher);
        return VoucherManageResponse.from(saved, LocalDateTime.now());
    }

    // ─── Customer Public Read ───────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Page<PublicVoucherResponse> listPublicAvailableVouchers(
        VoucherScopeType scopeType,
        Long storeId,
        Pageable pageable
    ) {
        LocalDateTime now = LocalDateTime.now();
        return voucherRepository
            .findPublicAvailableVouchers(scopeType, storeId, now, pageable)
            .map(PublicVoucherResponse::from);
    }

    @Transactional(readOnly = true)
    public PublicVoucherResponse getPublicVoucherByCode(String code) {
        String normalizedCode = normalizeCode(code);
        Voucher voucher = voucherRepository.findWithStoreByCodeIgnoreCase(normalizedCode)
            .orElseThrow(() -> new ResourceNotFoundException("VOUCHER_NOT_FOUND", "Voucher not found"));

        LocalDateTime now = LocalDateTime.now();
        if (!isPubliclyAvailable(voucher, now)) {
            throw new ResourceNotFoundException("VOUCHER_NOT_FOUND", "Voucher is not available");
        }
        return PublicVoucherResponse.from(voucher);
    }

    // ─── Reusable Validation & Calculation Foundation (for Task 13.3) ──────────

    /**
     * Validates whether a voucher can be applied to a given target store and base amount.
     */
    public void validateVoucherEligibility(
        Voucher voucher,
        Long targetStoreId,
        BigDecimal eligibleBaseAmount,
        long userAppliedCount,
        LocalDateTime now
    ) {
        if (voucher.getStatus() != VoucherStatus.ACTIVE) {
            throw new BusinessException(HttpStatus.CONFLICT, "VOUCHER_INACTIVE", "Voucher is not active");
        }
        if (voucher.getStartAt().isAfter(now)) {
            throw new BusinessException(HttpStatus.CONFLICT, "VOUCHER_NOT_STARTED", "Voucher is not yet active");
        }
        if (voucher.getEndAt().isBefore(now)) {
            throw new BusinessException(HttpStatus.CONFLICT, "VOUCHER_EXPIRED", "Voucher has expired");
        }
        if (voucher.getScopeType() == VoucherScopeType.STORE) {
            Long voucherStoreId = voucher.getStore() != null ? voucher.getStore().getId() : null;
            if (targetStoreId == null || !targetStoreId.equals(voucherStoreId)) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "VOUCHER_STORE_MISMATCH",
                    "Shop voucher does not belong to the target store"
                );
            }
            if (voucher.getStore().getDeletedAt() != null
                || voucher.getStore().getStatus() != StoreStatus.ACTIVE) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "VOUCHER_INACTIVE",
                    "Voucher store is not active"
                );
            }
        }
        if (voucher.getUsageLimit() != null && voucher.getUsedCount() >= voucher.getUsageLimit()) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "VOUCHER_USAGE_LIMIT_REACHED",
                "Voucher usage limit has been reached"
            );
        }
        if (userAppliedCount >= voucher.getUsageLimitPerUser()) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "VOUCHER_USER_LIMIT_REACHED",
                "You have reached the usage limit for this voucher"
            );
        }

        BigDecimal base = eligibleBaseAmount != null ? eligibleBaseAmount : BigDecimal.ZERO;
        if (base.compareTo(voucher.getMinOrderAmount()) < 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "VOUCHER_MIN_ORDER_NOT_MET",
                "Order amount does not meet the minimum requirement for this voucher"
            );
        }
    }

    /**
     * Calculates voucher discount rounded HALF_UP to 2 decimal places,
     * capped at maxDiscountAmount (if percentage) and at eligibleBaseAmount so totals never go negative.
     */
    public BigDecimal calculateDiscount(Voucher voucher, BigDecimal eligibleBaseAmount) {
        if (voucher == null || eligibleBaseAmount == null || eligibleBaseAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }

        BigDecimal base = eligibleBaseAmount.setScale(2, RoundingMode.HALF_UP);
        BigDecimal rawDiscount;

        if (voucher.getDiscountType() == VoucherDiscountType.FIXED_AMOUNT) {
            rawDiscount = voucher.getDiscountValue().setScale(2, RoundingMode.HALF_UP);
        } else {
            rawDiscount = base
                .multiply(voucher.getDiscountValue())
                .divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
            if (voucher.getMaxDiscountAmount() != null) {
                rawDiscount = rawDiscount.min(voucher.getMaxDiscountAmount().setScale(2, RoundingMode.HALF_UP));
            }
        }

        return rawDiscount.min(base).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }

    // ─── Internal Helpers ───────────────────────────────────────────────────────

    private VoucherManageResponse createVoucherInternal(
        Long creatorUserId,
        Store store,
        VoucherScopeType scopeType,
        VoucherCreateRequest request
    ) {
        String code = normalizeCode(request.getCode());
        if (voucherRepository.existsByCodeIgnoreCase(code)) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "VOUCHER_CODE_EXISTS",
                "Voucher code already exists: " + code
            );
        }

        BigDecimal minOrderAmount = request.getMinOrderAmount() != null
            ? request.getMinOrderAmount().setScale(2, RoundingMode.HALF_UP)
            : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        Integer usageLimitPerUser = request.getUsageLimitPerUser() != null ? request.getUsageLimitPerUser() : 1;

        validateVoucherParameters(
            request.getDiscountType(),
            request.getDiscountValue(),
            request.getMaxDiscountAmount(),
            minOrderAmount,
            request.getUsageLimit(),
            0,
            usageLimitPerUser,
            request.getStartAt(),
            request.getEndAt()
        );

        Voucher voucher = Voucher.builder()
            .code(code)
            .name(request.getName().trim())
            .description(trimToNull(request.getDescription()))
            .scopeType(scopeType)
            .store(store)
            .discountType(request.getDiscountType())
            .discountValue(request.getDiscountValue().setScale(2, RoundingMode.HALF_UP))
            .maxDiscountAmount(request.getMaxDiscountAmount() != null
                ? request.getMaxDiscountAmount().setScale(2, RoundingMode.HALF_UP)
                : null)
            .minOrderAmount(minOrderAmount)
            .usageLimit(request.getUsageLimit())
            .usedCount(0)
            .usageLimitPerUser(usageLimitPerUser)
            .startAt(request.getStartAt())
            .endAt(request.getEndAt())
            .status(request.getStatus() != null ? request.getStatus() : VoucherStatus.ACTIVE)
            .createdByUser(userRepository.getReferenceById(creatorUserId))
            .build();

        Voucher saved = voucherRepository.saveAndFlush(voucher);
        return VoucherManageResponse.from(saved, LocalDateTime.now());
    }

    private VoucherManageResponse updateVoucherInternal(Voucher voucher, VoucherUpdateRequest request) {
        String code = normalizeCode(request.getCode());
        if (voucherRepository.existsByCodeIgnoreCaseAndIdNot(code, voucher.getId())) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "VOUCHER_CODE_EXISTS",
                "Voucher code already exists: " + code
            );
        }

        BigDecimal minOrderAmount = request.getMinOrderAmount() != null
            ? request.getMinOrderAmount().setScale(2, RoundingMode.HALF_UP)
            : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        Integer usageLimitPerUser = request.getUsageLimitPerUser() != null
            ? request.getUsageLimitPerUser()
            : voucher.getUsageLimitPerUser();

        validateVoucherParameters(
            request.getDiscountType(),
            request.getDiscountValue(),
            request.getMaxDiscountAmount(),
            minOrderAmount,
            request.getUsageLimit(),
            voucher.getUsedCount(),
            usageLimitPerUser,
            request.getStartAt(),
            request.getEndAt()
        );

        voucher.setCode(code);
        voucher.setName(request.getName().trim());
        voucher.setDescription(trimToNull(request.getDescription()));
        voucher.setDiscountType(request.getDiscountType());
        voucher.setDiscountValue(request.getDiscountValue().setScale(2, RoundingMode.HALF_UP));
        voucher.setMaxDiscountAmount(request.getMaxDiscountAmount() != null
            ? request.getMaxDiscountAmount().setScale(2, RoundingMode.HALF_UP)
            : null);
        voucher.setMinOrderAmount(minOrderAmount);
        voucher.setUsageLimit(request.getUsageLimit());
        voucher.setUsageLimitPerUser(usageLimitPerUser);
        voucher.setStartAt(request.getStartAt());
        voucher.setEndAt(request.getEndAt());
        if (request.getStatus() != null) {
            voucher.setStatus(request.getStatus());
        }

        Voucher saved = voucherRepository.saveAndFlush(voucher);
        return VoucherManageResponse.from(saved, LocalDateTime.now());
    }

    private void validateVoucherParameters(
        VoucherDiscountType discountType,
        BigDecimal discountValue,
        BigDecimal maxDiscountAmount,
        BigDecimal minOrderAmount,
        Integer usageLimit,
        int currentUsedCount,
        Integer usageLimitPerUser,
        LocalDateTime startAt,
        LocalDateTime endAt
    ) {
        if (discountValue == null || discountValue.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_DISCOUNT_VALUE",
                "Discount value must be greater than 0"
            );
        }
        if (discountType == VoucherDiscountType.PERCENTAGE && discountValue.compareTo(ONE_HUNDRED) > 0) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_DISCOUNT_VALUE",
                "Percentage discount value must not exceed 100"
            );
        }
        if (maxDiscountAmount != null) {
            if (discountType == VoucherDiscountType.FIXED_AMOUNT) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_MAX_DISCOUNT",
                    "Max discount amount is only supported for PERCENTAGE vouchers"
                );
            }
            if (maxDiscountAmount.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_MAX_DISCOUNT",
                    "Max discount amount must be greater than 0"
                );
            }
        }
        if (minOrderAmount.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_MIN_ORDER_AMOUNT",
                "Minimum order amount must not be negative"
            );
        }
        if (usageLimit != null && (usageLimit <= 0 || usageLimit < currentUsedCount)) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_USAGE_LIMIT",
                "Usage limit must be positive and not less than used count"
            );
        }
        if (usageLimitPerUser == null || usageLimitPerUser <= 0) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_USAGE_LIMIT",
                "Usage limit per user must be at least 1"
            );
        }
        if (startAt == null || endAt == null || !startAt.isBefore(endAt)) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_VOUCHER_DATES",
                "End date must be after start date"
            );
        }
    }

    private Voucher findAdminManagedVoucher(Long id) {
        Voucher voucher = voucherRepository.findWithStoreById(id)
            .orElseThrow(() -> new ResourceNotFoundException("VOUCHER_NOT_FOUND", "Voucher not found"));
        if (voucher.getScopeType() == VoucherScopeType.STORE) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "Admin cannot manage store vouchers via this endpoint"
            );
        }
        return voucher;
    }

    private Voucher findSellerOwnedVoucher(Long voucherId, Long storeId) {
        Voucher voucher = voucherRepository.findWithStoreById(voucherId)
            .orElseThrow(() -> new ResourceNotFoundException("VOUCHER_NOT_FOUND", "Voucher not found"));
        if (voucher.getScopeType() != VoucherScopeType.STORE
            || voucher.getStore() == null
            || !voucher.getStore().getId().equals(storeId)) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "You do not have permission to access this voucher"
            );
        }
        return voucher;
    }

    private Store resolveSellerStore(Long sellerUserId) {
        return storeRepository.findByUserId(sellerUserId)
            .filter(s -> s.getDeletedAt() == null)
            .orElseThrow(() -> new ResourceNotFoundException("STORE_NOT_FOUND", "Store not found for current seller"));
    }

    private boolean isPubliclyAvailable(Voucher voucher, LocalDateTime now) {
        if (voucher.getStatus() != VoucherStatus.ACTIVE) {
            return false;
        }
        if (voucher.getStartAt().isAfter(now) || voucher.getEndAt().isBefore(now)) {
            return false;
        }
        if (voucher.getUsageLimit() != null && voucher.getUsedCount() >= voucher.getUsageLimit()) {
            return false;
        }
        if (voucher.getScopeType() == VoucherScopeType.STORE) {
            Store store = voucher.getStore();
            return store != null
                && store.getDeletedAt() == null
                && store.getStatus() == StoreStatus.ACTIVE
                && store.getUser() != null
                && store.getUser().getDeletedAt() == null
                && store.getUser().getStatus() == UserStatus.ACTIVE;
        }
        return true;
    }

    private String normalizeCode(String code) {
        if (code == null || code.trim().isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_VOUCHER_CODE", "Voucher code is required");
        }
        return code.trim().toUpperCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
