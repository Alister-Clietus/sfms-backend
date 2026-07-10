package com.sfms.common.exception;


import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class ConfigParameterConflictException extends RuntimeException {

    public ConfigParameterConflictException(String message) {
        super(message);
    }
}