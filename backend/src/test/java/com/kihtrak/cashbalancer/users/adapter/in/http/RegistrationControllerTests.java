package com.kihtrak.cashbalancer.users.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.UserRegistration;
import com.kihtrak.cashbalancer.users.application.AccountPrincipal;
import com.kihtrak.cashbalancer.users.application.RegistrationService;
import com.kihtrak.cashbalancer.users.domain.ExternalIdentity;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RegistrationControllerTests {

	private static final ExternalIdentity IDENTITY = new ExternalIdentity("issuer", "subject");
	private static final Optional<String> VERIFIED_PHONE = Optional.of("+12025550123");
	private static final String NAME = "Alice";
	private static final String USERNAME = "alice";
	private static final AccountPrincipal CALLER = new AccountPrincipal(IDENTITY, Optional.empty(), VERIFIED_PHONE);
	private static final UserProfile USER = new UserProfile(
			UUID.fromString("60ca118b-552b-478c-8102-ccf643e6c84e"), NAME, USERNAME, VERIFIED_PHONE, Optional.empty());

	@Mock
	private RegistrationService service;

	private RegistrationController controller;

	@BeforeEach
	void setUp() {
		controller = new RegistrationController(service, new UserProfileToProfileConverter());
	}

	@AfterEach
	void clearIdentity() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void registerUserUsesTheAuthenticatedIdentityAndVerifiedPhone() {
		SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(CALLER, "test"));
		when(service.register(IDENTITY, VERIFIED_PHONE, NAME, USERNAME)).thenReturn(USER);

		var response = controller.registerUser(new UserRegistration(NAME, USERNAME));

		assertThat(response.getBody().getUserId()).isEqualTo(USER.userId());
	}
}
