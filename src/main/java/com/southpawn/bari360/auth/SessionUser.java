package com.southpawn.bari360.auth;

import java.io.Serializable;

public record SessionUser(Long id, String phone, Role role) implements Serializable {
    public static final String KEY = "sessionUser";
}
