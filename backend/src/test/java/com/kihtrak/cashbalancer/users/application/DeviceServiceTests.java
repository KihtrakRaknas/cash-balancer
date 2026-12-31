package com.kihtrak.cashbalancer.users.application;

import com.kihtrak.cashbalancer.users.application.port.out.DeviceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class DeviceServiceTests {

	private static final UUID USER_ID = UUID.fromString("60ca118b-552b-478c-8102-ccf643e6c84e");
	private static final UUID DEVICE_ID = UUID.fromString("2be8a631-fdae-4afd-ae38-e40b890c1f81");
	private static final String PLATFORM = "ios";
	private static final String TOKEN = "push-token";
	private static final DeviceRepository.Registration EXPECTED_REGISTRATION =
			new DeviceRepository.Registration(DEVICE_ID, PLATFORM, TOKEN);

	@Mock
	private DeviceRepository deviceRepository;

	@InjectMocks
	private DeviceService deviceService;

	/** Associates the installation with the signed-in user's account. */
	@Test
	void registersForAuthenticatedAccount() {
		deviceService.registerDevice(USER_ID, DEVICE_ID, PLATFORM, TOKEN);

		verify(deviceRepository).register(USER_ID, EXPECTED_REGISTRATION);
	}

	/** Limits removal to the signed-in account and the requested installation. */
	@Test
	void unregistersForAuthenticatedAccount() {
		deviceService.unregisterDevice(USER_ID, DEVICE_ID);

		verify(deviceRepository).unregister(USER_ID, DEVICE_ID);
	}
}
