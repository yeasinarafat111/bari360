package com.southpawn.bari360.web;

import java.util.HashMap;
import java.util.Map;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;

/** First validation message per field, for the form-field fragment. */
final class FormErrors {
    private FormErrors() {}

    static Map<String, String> of(BindingResult result) {
        Map<String, String> map = new HashMap<>();
        for (FieldError e : result.getFieldErrors()) map.putIfAbsent(e.getField(), e.getDefaultMessage());
        return map;
    }
}
