package com.southpawn.bari360.tenancy;

import java.math.BigDecimal;

public record TenancyEvent(Long tenancyId, String tenantPhone, String landlordPhone, String buildingName,
                           String flatLabel, BigDecimal monthlyRent) {}
