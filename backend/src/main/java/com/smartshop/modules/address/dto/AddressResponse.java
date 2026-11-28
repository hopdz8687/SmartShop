package com.smartshop.modules.address.dto;

import com.smartshop.modules.address.entity.Address;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class AddressResponse {

    private Long id;
    private String recipientName;
    private String phone;
    private String province;
    private String district;
    private String ward;
    private String addressDetail;
    private Boolean isDefault;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static AddressResponse from(Address address) {
        return AddressResponse.builder()
            .id(address.getId())
            .recipientName(address.getRecipientName())
            .phone(address.getPhone())
            .province(address.getProvince())
            .district(address.getDistrict())
            .ward(address.getWard())
            .addressDetail(address.getAddressDetail())
            .isDefault(address.getIsDefault())
            .createdAt(address.getCreatedAt())
            .updatedAt(address.getUpdatedAt())
            .build();
    }
}
