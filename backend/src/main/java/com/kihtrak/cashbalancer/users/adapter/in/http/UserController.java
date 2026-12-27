package com.kihtrak.cashbalancer.users.adapter.in.http;

import com.kihtrak.cashbalancer.generated.api.UsersApi;
import com.kihtrak.cashbalancer.generated.model.DeviceRegistration;
import com.kihtrak.cashbalancer.generated.model.Error;
import com.kihtrak.cashbalancer.shared.application.exception.MissingAccountException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.users.application.AccountPrincipal;
import com.kihtrak.cashbalancer.users.application.DeviceService;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Objects;
import java.util.UUID;

@RestController
class UserController implements UsersApi {

	private final DeviceService deviceService;

	UserController(DeviceService deviceService) {
		this.deviceService = deviceService;
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> registerDevice(UUID deviceId, DeviceRegistration deviceRegistration) {
		Authentication authentication = Objects.requireNonNull(
				SecurityContextHolder.getContext().getAuthentication(),
				"Device registration requires authentication");
		AccountPrincipal accountPrincipal = Objects.requireNonNull(
				(AccountPrincipal) authentication.getPrincipal(),
				"Device registration requires an account principal");

		deviceService.registerDevice(accountPrincipal, deviceId,
				deviceRegistration.getPlatform(), deviceRegistration.getToken());
		return ResponseEntity.noContent().build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> unregisterDevice(UUID deviceId) {
		return ResponseEntity.status(501).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> deleteAccount() {
		return ResponseEntity.status(501).build();
	}

	@ExceptionHandler({MethodArgumentTypeMismatchException.class, MethodArgumentNotValidException.class,
			HttpMessageNotReadableException.class})
	private ResponseEntity<Error> invalidRegistration() {
		return ResponseEntity.badRequest().body(new Error("INVALID_REQUEST", "Invalid device registration"));
	}

	@ExceptionHandler(MissingAccountException.class)
	private ResponseEntity<Error> missingAccount() {
		return ResponseEntity.status(401).header("WWW-Authenticate", "Bearer")
				.body(new Error("UNAUTHENTICATED", "A registered account is required"));
	}

	@ExceptionHandler(WriteFailureException.class)
	private ResponseEntity<Error> registrationFailed() {
		return ResponseEntity.internalServerError().body(new Error("INTERNAL_ERROR", "Device registration failed"));
	}
}
