package com.smartshop.modules.shipment.dto;

import com.smartshop.modules.shipment.entity.ShippingProvider;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ShippingProviderResponse {

    private Long id;
    private String name;
    private String code;
    private String website;

    public static ShippingProviderResponse from(ShippingProvider provider) {
        return ShippingProviderResponse.builder()
            .id(provider.getId())
            .name(provider.getName())
            .code(provider.getCode())
            .website(provider.getWebsite())
            .build();
    }
}
