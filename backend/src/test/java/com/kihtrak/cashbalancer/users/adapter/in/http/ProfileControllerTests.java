package com.kihtrak.cashbalancer.users.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.Profile;
import com.kihtrak.cashbalancer.users.application.AccountPrincipal;
import com.kihtrak.cashbalancer.users.application.ProfileService;
import com.kihtrak.cashbalancer.users.domain.ExternalIdentity;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileControllerTests {

	private static final UUID USER_ID = UUID.fromString("60ca118b-552b-478c-8102-ccf643e6c84e");
	private static final ExternalIdentity IDENTITY = new ExternalIdentity("issuer", "subject");
	private static final UserProfile USER = new UserProfile(
			USER_ID, "Alice", "alice", Optional.empty(), Optional.empty());
	private static final AccountPrincipal CALLER =
			new AccountPrincipal(IDENTITY, Optional.of(USER_ID), Optional.empty());

	@Mock
	private ProfileService service;

	@Mock
	private Converter<UserProfile, Profile> profileConverter;

	@InjectMocks
	private ProfileController controller;

	@AfterEach
	void clearIdentity() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void getProfileReturnsTheAuthenticatedUsersProfile() {
		SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(CALLER, "test"));
		when(service.findProfile(CALLER)).thenReturn(Optional.of(USER));
		Profile profile = new Profile(USER_ID, USER.name(), USER.username());
		when(profileConverter.convert(USER)).thenReturn(profile);

		ResponseEntity<Profile> response = controller.getProfile();

		assertThat(response.getBody()).isSameAs(profile);
	}
}
