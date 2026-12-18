package com.southpawn.bari360.applink.dto;

/** POST /subscription/send. action is a string: "1" opt in, "0" opt out. */
public record SubscriptionActionRequest(String applicationId, String password, String subscriberId, String action) {}
