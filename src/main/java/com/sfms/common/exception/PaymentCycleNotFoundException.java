package com.sfms.common.exception;


import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
public class PaymentCycleNotFoundException extends RuntimeException {
    public PaymentCycleNotFoundException(String message) {
        super(message);
    }
}
