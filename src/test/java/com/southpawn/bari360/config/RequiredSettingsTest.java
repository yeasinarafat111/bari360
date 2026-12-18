package com.southpawn.bari360.config;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

class RequiredSettingsTest {

    static Map<String, String> complete() {
        var m = new HashMap<String, String>();
        for (String n : RequiredSettings.NAMES) m.put(n, "x");
        m.put("APP_BASE_URL", "https://bari360.example");
        return m;
    }

    @Test
    void completeSettingsHaveNoProblems() {
        assertTrue(RequiredSettings.problems(complete()::get).isEmpty());
    }

    @Test
    void everyMissingOrBlankSettingIsListedByName() {
        var m = complete();
        m.remove("APPLINK_PASSWORD");
        m.put("DB_URL", "  ");
        var problems = RequiredSettings.problems(m::get);
        assertEquals(2, problems.size());
        assertTrue(problems.contains("APPLINK_PASSWORD is missing"));
        assertTrue(problems.contains("DB_URL is missing"));
    }

    @Test
    void appBaseUrlMustBeHttpsWithoutTrailingSlash() {
        var m = complete();
        m.put("APP_BASE_URL", "http://bari360.example");
        assertEquals(1, RequiredSettings.problems(m::get).size());
        m.put("APP_BASE_URL", "https://bari360.example/");
        assertEquals(1, RequiredSettings.problems(m::get).size());
    }

    @Test
    void validatorFailsFastInProdOnly() {
        var validator = new ProdEnvironmentValidator();
        var prod = new MockEnvironment();
        prod.setActiveProfiles("prod");
        var e = assertThrows(IllegalStateException.class,
                () -> validator.postProcessEnvironment(prod, new SpringApplication()));
        assertTrue(e.getMessage().contains("APPLINK_APP_ID is missing"));
        assertTrue(e.getMessage().contains("APP_BASE_URL is missing"));

        var dev = new MockEnvironment();
        dev.setActiveProfiles("dev");
        assertDoesNotThrow(() -> validator.postProcessEnvironment(dev, new SpringApplication()));
    }
}
