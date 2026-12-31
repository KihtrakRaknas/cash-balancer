package com.kihtrak.cashbalancer.users.adapter.in.http;

import com.kihtrak.cashbalancer.generated.api.RegistrationApi;
import com.kihtrak.cashbalancer.generated.model.Error;
import com.kihtrak.cashbalancer.generated.model.Profile;
import com.kihtrak.cashbalancer.generated.model.UserRegistration;
import com.kihtrak.cashbalancer.shared.application.AccountPrincipal;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.users.application.RegistrationService;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import jakarta.validation.ConstraintViolationException;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;

@RestController
class RegistrationController implements RegistrationApi {

	private final RegistrationService registrationService;
	private final Converter<UserProfile, Profile> userProfileToProfileConverter;

	RegistrationController(RegistrationService registrationService,
			Converter<UserProfile, Profile> userProfileToProfileConverter) {
		this.registrationService = registrationService;
		this.userProfileToProfileConverter = userProfileToProfileConverter;
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Profile> registerUser(UserRegistration request, AccountPrincipal principal) {
		UserProfile user = registrationService.register(principal.identity(), principal.verifiedPhone(),
				request.getName(), request.getUsername());
		return ResponseEntity.status(201).body(userProfileToProfileConverter.convert(user));
	}

	@ExceptionHandler({MethodArgumentNotValidException.class, ConstraintViolationException.class,
			HttpMessageNotReadableException.class})
	ResponseEntity<Error> invalidRequest() {
		return ResponseEntity.badRequest().body(new Error("INVALID_REQUEST", "Invalid registration details"));
	}

	@ExceptionHandler(DuplicateRecordException.class)
	ResponseEntity<Error> conflict() {
		return ResponseEntity.status(409).body(new Error("CONFLICT", "Account or username already registered"));
	}

	@ExceptionHandler({ReadFailureException.class, WriteFailureException.class})
	ResponseEntity<Error> registrationFailed() {
		return ResponseEntity.internalServerError().body(new Error("INTERNAL_ERROR", "Registration failed"));
	}
}
