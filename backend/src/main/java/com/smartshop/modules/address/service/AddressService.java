package com.smartshop.modules.address.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.address.dto.AddressRequest;
import com.smartshop.modules.address.dto.AddressResponse;
import com.smartshop.modules.address.entity.Address;
import com.smartshop.modules.address.repository.AddressRepository;
import com.smartshop.modules.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class AddressService {

    private final AddressRepository addressRepository;
    private final UserRepository userRepository;

    public AddressService(AddressRepository addressRepository, UserRepository userRepository) {
        this.addressRepository = addressRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<AddressResponse> getMyAddresses(Long userId) {
        return addressRepository.findByUserIdOrderByIsDefaultDescUpdatedAtDescIdDesc(userId)
            .stream()
            .map(AddressResponse::from)
            .toList();
    }

    @Transactional
    public AddressResponse createAddress(Long userId, AddressRequest request) {
        boolean isFirstAddress = addressRepository.countByUserId(userId) == 0;
        boolean shouldBeDefault = isFirstAddress || Boolean.TRUE.equals(request.getIsDefault());

        if (shouldBeDefault) {
            addressRepository.clearDefaultForUser(userId, LocalDateTime.now());
        }

        Address address = Address.builder()
            .user(userRepository.getReferenceById(userId))
            .recipientName(request.getRecipientName().trim())
            .phone(request.getPhone().trim())
            .province(request.getProvince().trim())
            .district(trimToNull(request.getDistrict()))
            .ward(request.getWard().trim())
            .addressDetail(request.getAddressDetail().trim())
            .isDefault(shouldBeDefault)
            .build();

        Address saved = addressRepository.saveAndFlush(address);
        return AddressResponse.from(saved);
    }

    @Transactional
    public AddressResponse updateAddress(Long userId, Long addressId, AddressRequest request) {
        Address address = findOwnedAddress(userId, addressId);

        if (Boolean.TRUE.equals(address.getIsDefault()) && Boolean.FALSE.equals(request.getIsDefault())) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "DEFAULT_ADDRESS_REQUIRED",
                "Cannot unset default address without selecting another default address"
            );
        }

        if (Boolean.TRUE.equals(request.getIsDefault())) {
            addressRepository.clearDefaultForUser(userId, LocalDateTime.now());
            address = findOwnedAddress(userId, addressId);
            address.setIsDefault(true);
        }

        address.setRecipientName(request.getRecipientName().trim());
        address.setPhone(request.getPhone().trim());
        address.setProvince(request.getProvince().trim());
        address.setDistrict(trimToNull(request.getDistrict()));
        address.setWard(request.getWard().trim());
        address.setAddressDetail(request.getAddressDetail().trim());

        Address saved = addressRepository.saveAndFlush(address);
        return AddressResponse.from(saved);
    }

    @Transactional
    public AddressResponse setDefaultAddress(Long userId, Long addressId) {
        findOwnedAddress(userId, addressId);

        LocalDateTime now = LocalDateTime.now();
        addressRepository.clearDefaultForUser(userId, now);
        int updated = addressRepository.markAsDefault(addressId, userId, now);
        if (updated == 0) {
            throw new ResourceNotFoundException("ADDRESS_NOT_FOUND", "Address not found");
        }

        Address reloaded = addressRepository.findById(addressId)
            .orElseThrow(() -> new ResourceNotFoundException("ADDRESS_NOT_FOUND", "Address not found"));
        return AddressResponse.from(reloaded);
    }

    @Transactional
    public void deleteAddress(Long userId, Long addressId) {
        Address address = findOwnedAddress(userId, addressId);
        boolean wasDefault = Boolean.TRUE.equals(address.getIsDefault());

        addressRepository.delete(address);
        addressRepository.flush();

        if (wasDefault) {
            addressRepository.findFirstByUserIdOrderByUpdatedAtDescIdDesc(userId)
                .ifPresent(next -> {
                    next.setIsDefault(true);
                    addressRepository.saveAndFlush(next);
                });
        }
    }

    private Address findOwnedAddress(Long userId, Long addressId) {
        Address address = addressRepository.findById(addressId)
            .orElseThrow(() -> new ResourceNotFoundException("ADDRESS_NOT_FOUND", "Address not found"));
        if (!address.getUser().getId().equals(userId)) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "You do not have permission to access this address"
            );
        }
        return address;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
