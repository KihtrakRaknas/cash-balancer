package com.kihtrak.cashbalancer.users.adapter.out.memory;

import com.kihtrak.cashbalancer.users.application.port.out.DeviceRepository.Registration;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class InMemoryDeviceRepositoryTests {

	private static final UUID USER_ID = UUID.fromString("60ca118b-552b-478c-8102-ccf643e6c84e");
	private static final UUID NEW_OWNER_ID = UUID.fromString("be4094b8-1a49-44cf-9441-df0370d7344c");
	private static final UUID DEVICE_ID = UUID.fromString("2be8a631-fdae-4afd-ae38-e40b890c1f81");
	private static final Registration ORIGINAL = new Registration(DEVICE_ID, "ios", "original-token");
	private static final Registration REPLACEMENT = new Registration(DEVICE_ID, "ios", "replacement-token");

	@InjectMocks
	private InMemoryDeviceRepository inMemoryDeviceRepository;

	@Nested
	class Register {

		/** Token rotation replaces the previous registration. */
		@Test
		void replacesToken() {
			inMemoryDeviceRepository.register(USER_ID, ORIGINAL);
			inMemoryDeviceRepository.register(USER_ID, REPLACEMENT);

			assertThat(inMemoryDeviceRepository.findRegistration(USER_ID, DEVICE_ID)).contains(REPLACEMENT);
		}

		/** Reusing an installation transfers ownership to the new account. */
		@Test
		void transfersOwnership() {
			inMemoryDeviceRepository.register(USER_ID, ORIGINAL);
			inMemoryDeviceRepository.register(NEW_OWNER_ID, REPLACEMENT);

			assertThat(inMemoryDeviceRepository.findRegistration(USER_ID, DEVICE_ID)).isEmpty();
			assertThat(inMemoryDeviceRepository.findRegistration(NEW_OWNER_ID, DEVICE_ID)).contains(REPLACEMENT);
		}
	}

	@Nested
	class Unregister {

		/** The current owner can remove the registration. */
		@Test
		void removesOwnedRegistration() {
			inMemoryDeviceRepository.register(USER_ID, ORIGINAL);

			inMemoryDeviceRepository.unregister(USER_ID, DEVICE_ID);

			assertThat(inMemoryDeviceRepository.findRegistration(USER_ID, DEVICE_ID)).isEmpty();
		}

		/** A delayed sign-out cannot remove the new owner's token. */
		@Test
		void preservesNewOwnersRegistration() {
			inMemoryDeviceRepository.register(USER_ID, ORIGINAL);
			inMemoryDeviceRepository.register(NEW_OWNER_ID, REPLACEMENT);

			inMemoryDeviceRepository.unregister(USER_ID, DEVICE_ID);

			assertThat(inMemoryDeviceRepository.findRegistration(NEW_OWNER_ID, DEVICE_ID)).contains(REPLACEMENT);
		}

		/** Removing an absent registration is a no-op. */
		@Test
		void ignoresMissingRegistration() {
			inMemoryDeviceRepository.unregister(USER_ID, DEVICE_ID);

			assertThat(inMemoryDeviceRepository.findRegistration(USER_ID, DEVICE_ID)).isEmpty();
		}
	}
}
