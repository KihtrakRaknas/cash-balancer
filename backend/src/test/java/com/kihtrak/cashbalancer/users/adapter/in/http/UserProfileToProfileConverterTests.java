package com.kihtrak.cashbalancer.users.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.Profile;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class UserProfileToProfileConverterTests {

	private static final UUID USER_ID = UUID.fromString("60ca118b-552b-478c-8102-ccf643e6c84e");
	private static final String NAME = "Alice";
	private static final String USERNAME = "alice";
	private static final String VERIFIED_PHONE = "+12025550123";
	private static final UserProfile USER = new UserProfile(
			USER_ID, NAME, USERNAME, Optional.of(VERIFIED_PHONE), Optional.of("photo"));

	@InjectMocks
	private UserProfileToProfileConverter converter;

	/** Verifies that the response includes the verified phone and keeps the image storage key private. */
	@Test
	void convertIncludesTheVerifiedPhoneAndKeepsStorageKeysPrivate() {
		Profile expected = new Profile(USER_ID, NAME, USERNAME).phoneNumber(VERIFIED_PHONE);

		Profile response = converter.convert(USER);

		assertThat(response).isEqualTo(expected);
	}
}
