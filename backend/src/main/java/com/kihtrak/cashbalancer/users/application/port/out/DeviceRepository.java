package com.kihtrak.cashbalancer.users.application.port.out;

import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;

import java.util.List;
import java.util.UUID;

/** Stores push notification registrations by installation and account. */
public interface DeviceRepository {

	/**
	 * Push registration for one installation.
	 *
	 * @param deviceId installation ID
	 * @param platform client platform
	 * @param token current push notification token
	 */
	record Registration(UUID deviceId, String platform, String token) {}

	/**
	 * Replaces the previous token and owner for this installation.
	 *
	 * @param userId account receiving notifications
	 * @param registration current installation details
	 * @throws WriteFailureException if the repository cannot save the registration
	 */
	void register(UUID userId, Registration registration) throws WriteFailureException;

	/**
	 * Removes the installation's registration for the specified account.
	 *
	 * @param userId account owning the registration
	 * @param deviceId installation to unregister
	 * @throws WriteFailureException if the repository cannot remove the registration
	 */
	void unregister(UUID userId, UUID deviceId) throws WriteFailureException;
}
