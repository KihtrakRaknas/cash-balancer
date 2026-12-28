package com.kihtrak.cashbalancer.users.adapter.out.memory;

import com.kihtrak.cashbalancer.infrastructure.memory.InMemoryRepository;
import com.kihtrak.cashbalancer.users.application.port.out.DeviceRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Process-local push registrations keyed by installation ID. */
@Repository
@Profile("local")
class InMemoryDeviceRepository extends InMemoryRepository implements DeviceRepository {

	private record OwnedRegistration(UUID userId, Registration registration) {}

	private final Map<UUID, OwnedRegistration> devices = createMap();

	@Override
	public synchronized void register(UUID userId, Registration registration) {
		devices.put(registration.deviceId(), new OwnedRegistration(userId, registration));
	}

	@Override
	public synchronized void unregister(UUID userId, UUID deviceId) {
		if (findRegistration(userId, deviceId).isPresent()) {
			devices.remove(deviceId);
		}
	}

	/**
	 * Looks up an installation for its current owner.
	 *
	 * @param userId account that must own the installation
	 * @param deviceId installation to look up
	 * @return the registration if the account owns it, otherwise empty
	 */
	synchronized Optional<Registration> findRegistration(UUID userId, UUID deviceId) {
		return Optional.ofNullable(devices.get(deviceId))
				.filter(device -> device.userId().equals(userId))
				.map(OwnedRegistration::registration);
	}
}
