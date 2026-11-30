package com.smartshop.modules.shipment.repository;

import com.smartshop.modules.shipment.entity.ShippingProvider;
import com.smartshop.modules.shipment.entity.ShippingProviderStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ShippingProviderRepository extends JpaRepository<ShippingProvider, Long> {

    Optional<ShippingProvider> findByIdAndStatus(Long id, ShippingProviderStatus status);

    List<ShippingProvider> findByStatusOrderByIdAsc(ShippingProviderStatus status);
}
