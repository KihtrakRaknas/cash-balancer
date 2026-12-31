package com.kihtrak.cashbalancer.users.application;

import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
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
	 * @param userId registered account ID
	 * @param deviceId installation UUID
	 * @param platform client platform
	 * @param token current push notification token
	 * @throws WriteFailureException if the registration cannot be saved
	 */
	public void registerDevice(UUID userId, UUID deviceId, String platform, String token) {
		deviceRepository.register(userId, new DeviceRepository.Registration(deviceId, platform, token));
	}

	/**
	 * Removes the installation only if it still belongs to the signed-in account.
	 * Missing registrations and registrations owned by another account are unchanged.
	 *
	 * @param userId registered account ID
	 * @param deviceId installation UUID
	 * @throws ReadFailureException if checking device ownership fails
	 * @throws WriteFailureException if the removal cannot be confirmed
	 */
	public void unregisterDevice(UUID userId, UUID deviceId) {
		deviceRepository.unregister(userId, deviceId);
	}
}
