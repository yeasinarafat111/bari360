package com.southpawn.bari360.applink.dto;

import java.util.List;

public record SmsSendRequest(String version, String applicationId, String password, String message,
                             List<String> destinationAddresses) {}
