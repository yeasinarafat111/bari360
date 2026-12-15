package com.southpawn.bari360.applink.dto;

import java.util.List;

public record ChargingInfoRequest(String applicationId, String password, List<String> subscriberIds) {}
