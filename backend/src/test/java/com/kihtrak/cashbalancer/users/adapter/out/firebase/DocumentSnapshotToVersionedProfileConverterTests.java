package com.kihtrak.cashbalancer.users.adapter.out.firebase;

import com.google.cloud.firestore.DocumentSnapshot;
import com.kihtrak.cashbalancer.users.application.port.out.UserRepository.VersionedProfile;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentSnapshotToVersionedProfileConverterTests {

	private static final UUID USER_ID = UUID.fromString("60ca118b-552b-478c-8102-ccf643e6c84e");
	private static final String DISPLAY_NAME = "Alice";
	private static final String USERNAME = "alice";
	private static final String VERIFIED_PHONE = "+12025550123";
	private static final String IMAGE_KEY = "photo";
	private static final long STORED_REVISION = 3L;
	private static final UserProfile EXPECTED_USER_PROFILE = new UserProfile(
			USER_ID, DISPLAY_NAME, USERNAME, Optional.of(VERIFIED_PHONE), Optional.of(IMAGE_KEY));
	private static final VersionedProfile EXPECTED_VERSIONED_PROFILE =
			new VersionedProfile(EXPECTED_USER_PROFILE, STORED_REVISION);

	@Mock
	private DocumentSnapshot document;

	@InjectMocks
	private DocumentSnapshotToVersionedProfileConverter converter;

	/** Verifies that the document ID, stored fields and revision form the expected profile. */
	@Test
	void convertReadsVersionedProfile() {
		when(document.getId()).thenReturn(USER_ID.toString());
		when(document.getString("name")).thenReturn(DISPLAY_NAME);
		when(document.getString("username")).thenReturn(USERNAME);
		when(document.getString("verifiedPhone")).thenReturn(VERIFIED_PHONE);
		when(document.getString("imageKey")).thenReturn(IMAGE_KEY);
		when(document.getLong("revision")).thenReturn(STORED_REVISION);

		assertThat(converter.convert(document)).isEqualTo(EXPECTED_VERSIONED_PROFILE);
	}
}
