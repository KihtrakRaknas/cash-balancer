package com.kihtrak.cashbalancer.users.adapter.in.http;

import com.kihtrak.cashbalancer.generated.api.UsernamesApi;
import com.kihtrak.cashbalancer.generated.model.Error;
import com.kihtrak.cashbalancer.generated.model.UsernameAvailability;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.users.application.UsernameService;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

@RestController
class UsernameController implements UsernamesApi {

	private final UsernameService service;

	UsernameController(UsernameService service) {
		this.service = service;
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<UsernameAvailability> checkUsernameAvailability(String username) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
				.body(new UsernameAvailability(service.isAvailable(username)));
	}

	@ExceptionHandler({MissingServletRequestParameterException.class, HandlerMethodValidationException.class,
			ConstraintViolationException.class})
	ResponseEntity<Error> invalidUsername() {
		return ResponseEntity.badRequest().body(new Error("INVALID_REQUEST", "Use 3 to 30 ASCII letters, digits or underscores for your username"));
	}

	@ExceptionHandler(ReadFailureException.class)
	ResponseEntity<Error> lookupFailed() {
		return ResponseEntity.internalServerError().body(new Error("INTERNAL_ERROR", "Username lookup failed"));
	}
}
