package com.southpawn.bari360.auth;

/** Hook called when a sign-in code is issued. Dev logs it so you can sign in without an SMS; prod does nothing. */
public interface SignInCodeLog {
    void issued(String phone, String code);
}
