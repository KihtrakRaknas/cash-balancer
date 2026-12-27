package com.kihtrak.cashbalancer.users.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.DeviceRegistration;
import com.kihtrak.cashbalancer.users.application.AccountPrincipal;
import com.kihtrak.cashbalancer.users.application.DeviceService;
import com.kihtrak.cashbalancer.users.domain.ExternalIdentity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class UserControllerTests {

	private static final UUID USER_ID = UUID.fromString("60ca118b-552b-478c-8102-ccf643e6c84e");
	private static final UUID DEVICE_ID = UUID.fromString("2be8a631-fdae-4afd-ae38-e40b890c1f81");
	private static final String PLATFORM = "ios";
	private static final String TOKEN = "push-token";
	private static final AccountPrincipal ACCOUNT_PRINCIPAL = new AccountPrincipal(
			new ExternalIdentity("issuer", "subject"), Optional.of(USER_ID), Optional.empty());

	@Mock
	private DeviceService deviceService;

	@InjectMocks
	private UserController userController;

	/** Clears authentication between tests. */
	@AfterEach
	void clearIdentity() {
		SecurityContextHolder.clearContext();
	}

	/** Forwards the installation and credentials and returns an empty success response. */
	@Test
	void registerDeviceReturnsNoContent() {
		SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(ACCOUNT_PRINCIPAL, "test"));
		DeviceRegistration request = new DeviceRegistration(TOKEN, PLATFORM);

		ResponseEntity<Void> response = userController.registerDevice(DEVICE_ID, request);

		verify(deviceService).registerDevice(ACCOUNT_PRINCIPAL, DEVICE_ID, PLATFORM, TOKEN);
		assertThat(response.getStatusCode().value()).isEqualTo(204);
		assertThat(response.getBody()).isNull();
	}

	/** Forwards the authenticated account and installation and returns no content. */
	@Test
	void unregisterDeviceReturnsNoContent() {
		SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(ACCOUNT_PRINCIPAL, "test"));

		ResponseEntity<Void> response = userController.unregisterDevice(DEVICE_ID);

		verify(deviceService).unregisterDevice(ACCOUNT_PRINCIPAL, DEVICE_ID);
		assertThat(response.getStatusCode().value()).isEqualTo(204);
		assertThat(response.getBody()).isNull();
	}
}
