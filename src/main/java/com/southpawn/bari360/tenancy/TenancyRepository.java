package com.southpawn.bari360.tenancy;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TenancyRepository extends JpaRepository<Tenancy, Long> {
    List<Tenancy> findByTenantId(Long tenantId);

    List<Tenancy> findByFlatId(Long flatId);

    List<Tenancy> findByStatus(TenancyStatus status);
}
