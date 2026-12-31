package com.kihtrak.cashbalancer.users.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.DeviceRegistration;
import com.kihtrak.cashbalancer.users.application.DeviceService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class UserControllerTests {

	private static final UUID USER_ID = UUID.fromString("60ca118b-552b-478c-8102-ccf643e6c84e");
	private static final UUID DEVICE_ID = UUID.fromString("2be8a631-fdae-4afd-ae38-e40b890c1f81");
	private static final String PLATFORM = "ios";
	private static final String TOKEN = "push-token";

	@Mock
	private DeviceService deviceService;

	@InjectMocks
	private UserController userController;

	/** Forwards the installation and credentials and returns an empty success response. */
	@Test
	void registerDeviceReturnsNoContent() {
		DeviceRegistration request = new DeviceRegistration(TOKEN, PLATFORM);

		ResponseEntity<Void> response = userController.registerDevice(DEVICE_ID, request, USER_ID);

		verify(deviceService).registerDevice(USER_ID, DEVICE_ID, PLATFORM, TOKEN);
		assertThat(response.getStatusCode().value()).isEqualTo(204);
		assertThat(response.getBody()).isNull();
	}

	/** Forwards the authenticated account and installation and returns no content. */
	@Test
	void unregisterDeviceReturnsNoContent() {
		ResponseEntity<Void> response = userController.unregisterDevice(DEVICE_ID, USER_ID);

		verify(deviceService).unregisterDevice(USER_ID, DEVICE_ID);
		assertThat(response.getStatusCode().value()).isEqualTo(204);
		assertThat(response.getBody()).isNull();
	}
}
