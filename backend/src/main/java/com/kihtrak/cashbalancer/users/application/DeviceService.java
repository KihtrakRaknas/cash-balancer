package com.kihtrak.cashbalancer.users.application;

import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.RecordNotFoundException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.users.application.port.out.DeviceRepository;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class DeviceService {

	private final DeviceRepository deviceRepository;

	public DeviceService(DeviceRepository deviceRepository) {
		this.deviceRepository = deviceRepository;
	}

	/**
	 * Assigns an installation's current push token to the signed-in account.
	 *
	 * @param accountPrincipal authenticated identity and account mapping
	 * @param deviceId installation UUID
	 * @param platform client platform
	 * @param token current push notification token
	 * @throws RecordNotFoundException if the identity has no registered account
	 * @throws WriteFailureException if the registration cannot be saved
	 */
	public void registerDevice(AccountPrincipal accountPrincipal, UUID deviceId, String platform, String token) {
		UUID userId = accountPrincipal.userId()
				.orElseThrow(() -> new RecordNotFoundException("Account not found"));
		deviceRepository.register(userId, new DeviceRepository.Registration(deviceId, platform, token));
	}

	/**
	 * Removes the installation only if it still belongs to the signed-in account.
	 * Missing registrations and registrations owned by another account are unchanged.
	 *
	 * @param accountPrincipal authenticated identity and account mapping
	 * @param deviceId installation UUID
	 * @throws RecordNotFoundException if the identity has no registered account
	 * @throws ReadFailureException if checking device ownership fails
	 * @throws WriteFailureException if the removal cannot be confirmed
	 */
	public void unregisterDevice(AccountPrincipal accountPrincipal, UUID deviceId) {
		UUID userId = accountPrincipal.userId()
				.orElseThrow(() -> new RecordNotFoundException("Account not found"));
		deviceRepository.unregister(userId, deviceId);
	}
}
