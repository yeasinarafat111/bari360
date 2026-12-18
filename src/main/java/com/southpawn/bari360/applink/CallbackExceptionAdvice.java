package com.southpawn.bari360.applink;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * A body that is not valid JSON (or not JSON at all) is acknowledged and discarded, never a 400/500.
 * Only the exception class is logged: the parser message can quote the body, which may hold the password.
 */
@RestControllerAdvice(assignableTypes = ApplinkCallbackController.class)
public class CallbackExceptionAdvice {

    private static final Logger log = LoggerFactory.getLogger(CallbackExceptionAdvice.class);

    @ExceptionHandler({HttpMessageNotReadableException.class, HttpMediaTypeNotSupportedException.class})
    public ResponseEntity<Map<String, String>> malformed(Exception e) {
        log.warn("callback discarded: unreadable body ({})", e.getClass().getSimpleName());
        return ResponseEntity.ok(ApplinkCallbackController.ACK);
    }
}
