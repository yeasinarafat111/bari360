package com.southpawn.bari360.auth;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SignInCodeRepository extends JpaRepository<SignInCode, String> {
}
