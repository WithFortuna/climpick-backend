package com.limbing.limbing.common.security.internal.error;

import org.springframework.http.HttpStatus;

import com.limbing.limbing.common.exception.ErrorType;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Getter
public enum SecurityErrorType implements ErrorType {
	ONBOARDING_REQUIRED(
		HttpStatus.FORBIDDEN,
		"USER_ONBOARDING_REQUIRED",
		"Onboarding is required"
	),
	;
	private final HttpStatus status;
	private final String code;
	private final String message;

	@Override
	public HttpStatus status() {
		return status;
	}

	@Override
	public String code() {
		return code;
	}

	@Override
	public String message() {
		return message;
	}
}
