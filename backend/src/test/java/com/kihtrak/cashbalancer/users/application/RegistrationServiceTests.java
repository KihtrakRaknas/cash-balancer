package com.kihtrak.cashbalancer.users.application;

import com.kihtrak.cashbalancer.shared.domain.ExternalIdentity;
import com.kihtrak.cashbalancer.users.application.port.out.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class RegistrationServiceTests {

	private static final ExternalIdentity IDENTITY = new ExternalIdentity("issuer", "subject");
	private static final Optional<String> VERIFIED_PHONE = Optional.of("+12025550123");
	private static final String NAME = "Alice";
	private static final String USERNAME = "alice";

	@Mock
	private UserRepository users;

	@InjectMocks
	private RegistrationService service;

	@Test
	void registerLinksTheNewProfileToTheVerifiedIdentity() {
		var user = service.register(IDENTITY, VERIFIED_PHONE, NAME, USERNAME);

		verify(users).createUser(IDENTITY, user);
		assertThat(user.userId()).isNotNull();
		assertThat(user.verifiedPhone()).isEqualTo(VERIFIED_PHONE);
	}
}
