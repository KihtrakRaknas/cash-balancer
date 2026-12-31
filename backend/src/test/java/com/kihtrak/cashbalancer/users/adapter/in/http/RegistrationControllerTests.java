package com.kihtrak.cashbalancer.users.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.Profile;
import com.kihtrak.cashbalancer.generated.model.UserRegistration;
import com.kihtrak.cashbalancer.shared.application.AccountPrincipal;
import com.kihtrak.cashbalancer.shared.domain.ExternalIdentity;
import com.kihtrak.cashbalancer.users.application.RegistrationService;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.ResponseEntity;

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
	private RegistrationService registrationService;

	@Mock
	private Converter<UserProfile, Profile> userProfileToProfileConverter;

	@InjectMocks
	private RegistrationController registrationController;

	/** Registration uses the verified identity and phone from the current request. */
	@Test
	void registerUserUsesTheAuthenticatedIdentityAndVerifiedPhone() {
		when(registrationService.register(IDENTITY, VERIFIED_PHONE, NAME, USERNAME)).thenReturn(USER);
		Profile expected = new Profile(USER.userId(), NAME, USERNAME);
		when(userProfileToProfileConverter.convert(USER)).thenReturn(expected);

		ResponseEntity<Profile> response = registrationController.registerUser(new UserRegistration(NAME, USERNAME), CALLER);

		assertThat(response.getStatusCode().value()).isEqualTo(201);
		assertThat(response.getBody()).isSameAs(expected);
	}
}
