package com.kihtrak.cashbalancer.shared.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.Error;
import com.kihtrak.cashbalancer.shared.application.exception.RegistrationRequiredException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Handles missing accounts for endpoints that require a registered user. */
@RestControllerAdvice
public class RegistrationRequiredAdvice {

	/**
	 * Also handles profiles deleted between authentication and a profile operation.
	 *
	 * @return a 403 response identifying the need to register
	 */
	@ExceptionHandler(RegistrationRequiredException.class)
	public static ResponseEntity<Error> registrationRequired() {
		return ResponseEntity.status(403)
				.body(new Error("REGISTRATION_REQUIRED", "A registered account is required"));
	}
}
