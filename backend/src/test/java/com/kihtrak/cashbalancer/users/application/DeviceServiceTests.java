package com.kihtrak.cashbalancer.users.application;

import com.kihtrak.cashbalancer.shared.application.exception.RecordNotFoundException;
import com.kihtrak.cashbalancer.users.application.port.out.DeviceRepository;
import com.kihtrak.cashbalancer.users.domain.ExternalIdentity;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class DeviceServiceTests {

	private static final UUID USER_ID = UUID.fromString("60ca118b-552b-478c-8102-ccf643e6c84e");
	private static final UUID DEVICE_ID = UUID.fromString("2be8a631-fdae-4afd-ae38-e40b890c1f81");
	private static final String PLATFORM = "ios";
	private static final String TOKEN = "push-token";
	private static final ExternalIdentity IDENTITY = new ExternalIdentity("issuer", "subject");
	private static final AccountPrincipal REGISTERED = new AccountPrincipal(IDENTITY, Optional.of(USER_ID), Optional.empty());
	private static final AccountPrincipal UNREGISTERED = new AccountPrincipal(IDENTITY, Optional.empty(), Optional.empty());
	private static final DeviceRepository.Registration EXPECTED_REGISTRATION =
			new DeviceRepository.Registration(DEVICE_ID, PLATFORM, TOKEN);

	@Mock
	private DeviceRepository deviceRepository;

	@InjectMocks
	private DeviceService deviceService;

	@Nested
	class RegisterDevice {

		/** Associates the installation with the signed-in user's account. */
		@Test
		void registersForAuthenticatedAccount() {
			deviceService.registerDevice(REGISTERED, DEVICE_ID, PLATFORM, TOKEN);

			verify(deviceRepository).register(USER_ID, EXPECTED_REGISTRATION);
		}

		/** An unregistered identity cannot replace another account's token. */
		@Test
		void rejectsUnregisteredIdentity() {
			assertThatThrownBy(() -> deviceService.registerDevice(UNREGISTERED, DEVICE_ID, PLATFORM, TOKEN))
					.isInstanceOf(RecordNotFoundException.class);

			verifyNoInteractions(deviceRepository);
		}
	}

	@Nested
	class UnregisterDevice {

		/** Limits removal to the signed-in account and the requested installation. */
		@Test
		void unregistersForAuthenticatedAccount() {
			deviceService.unregisterDevice(REGISTERED, DEVICE_ID);

			verify(deviceRepository).unregister(USER_ID, DEVICE_ID);
		}

		/** An identity without a profile cannot remove a registration. */
		@Test
		void rejectsUnregisteredIdentity() {
			assertThatThrownBy(() -> deviceService.unregisterDevice(UNREGISTERED, DEVICE_ID))
					.isInstanceOf(RecordNotFoundException.class);

			verifyNoInteractions(deviceRepository);
		}
	}
}
