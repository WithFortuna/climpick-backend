package com.limbing.limbing.common.exception;

import org.springframework.http.HttpStatus;

public interface ErrorType {
    HttpStatus status();

    String code();

    String message();
}
