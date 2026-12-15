package com.southpawn.bari360.applink;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MessageTemplatesTest {
    @Test
    void texts() {
        assertEquals("Bari360 sign-in code: 123456. Valid for 5 minutes.", MessageTemplates.signInCode("123456"));
        assertEquals("Your Bari360 landlord plan is active.", MessageTemplates.planActive());
    }
}
