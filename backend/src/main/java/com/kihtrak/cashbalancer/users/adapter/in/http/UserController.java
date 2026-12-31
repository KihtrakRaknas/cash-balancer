package com.kihtrak.cashbalancer.users.adapter.in.http;

import com.kihtrak.cashbalancer.generated.api.UsersApi;
import com.kihtrak.cashbalancer.generated.model.DeviceRegistration;
import com.kihtrak.cashbalancer.generated.model.Error;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.users.application.DeviceService;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.UUID;

@RestController
class UserController implements UsersApi {

	private final DeviceService deviceService;

	UserController(DeviceService deviceService) {
		this.deviceService = deviceService;
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> registerDevice(
			UUID deviceId, DeviceRegistration deviceRegistration, UUID userId) {
		deviceService.registerDevice(userId, deviceId,
				deviceRegistration.getPlatform(), deviceRegistration.getToken());
		return ResponseEntity.noContent().build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> unregisterDevice(UUID deviceId, UUID userId) {
		deviceService.unregisterDevice(userId, deviceId);
		return ResponseEntity.noContent().build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> deleteAccount(UUID userId) {
		return ResponseEntity.status(501).build();
	}

	@ExceptionHandler({MethodArgumentTypeMismatchException.class, MethodArgumentNotValidException.class,
			HttpMessageNotReadableException.class})
	private ResponseEntity<Error> invalidRegistration() {
		return ResponseEntity.badRequest().body(new Error("INVALID_REQUEST", "Invalid device registration"));
	}

	@ExceptionHandler({ReadFailureException.class, WriteFailureException.class})
	private ResponseEntity<Error> deviceUpdateFailed() {
		return ResponseEntity.internalServerError().body(new Error("INTERNAL_ERROR", "Device registration update failed"));
	}
}
