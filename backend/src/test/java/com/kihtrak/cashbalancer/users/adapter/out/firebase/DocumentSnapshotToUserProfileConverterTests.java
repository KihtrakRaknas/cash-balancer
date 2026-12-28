package com.kihtrak.cashbalancer.users.adapter.out.firebase;

import com.google.cloud.firestore.DocumentSnapshot;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentSnapshotToUserProfileConverterTests {

	private static final UUID USER_ID = UUID.fromString("60ca118b-552b-478c-8102-ccf643e6c84e");
	private static final String DISPLAY_NAME = "Alice";
	private static final String USERNAME = "alice";
	private static final String VERIFIED_PHONE = "+12025550123";
	private static final String IMAGE_KEY = "photo";
	private static final UserProfile EXPECTED_USER_PROFILE = new UserProfile(
			USER_ID, DISPLAY_NAME, USERNAME, Optional.of(VERIFIED_PHONE), Optional.of(IMAGE_KEY));

	@Mock
	private DocumentSnapshot document;

	@InjectMocks
	private DocumentSnapshotToUserProfileConverter documentSnapshotToUserProfileConverter;

	@Nested
	class Convert {

		/** Verifies that the document ID and stored fields form the expected profile. */
		@Test
		void convertReadsUserProfile() {
			when(document.getId()).thenReturn(USER_ID.toString());
			when(document.getString("name")).thenReturn(DISPLAY_NAME);
			when(document.getString("username")).thenReturn(USERNAME);
			when(document.getString("verifiedPhone")).thenReturn(VERIFIED_PHONE);
			when(document.getString("imageKey")).thenReturn(IMAGE_KEY);

			assertThat(documentSnapshotToUserProfileConverter.convert(document)).isEqualTo(EXPECTED_USER_PROFILE);
		}

		@Test
		void rejectsInvalidDocumentId() {
			when(document.getId()).thenReturn("invalid");

			assertThatThrownBy(() -> documentSnapshotToUserProfileConverter.convert(document))
					.isInstanceOf(ReadFailureException.class).hasCauseInstanceOf(IllegalArgumentException.class);
		}

		@Test
		void rejectsMissingName() {
			when(document.getId()).thenReturn(USER_ID.toString());

			assertThatThrownBy(() -> documentSnapshotToUserProfileConverter.convert(document))
					.isInstanceOf(ReadFailureException.class).hasMessageContaining("name");
		}

		@Test
		void rejectsMissingUsername() {
			when(document.getId()).thenReturn(USER_ID.toString());
			when(document.getString("name")).thenReturn(DISPLAY_NAME);

			assertThatThrownBy(() -> documentSnapshotToUserProfileConverter.convert(document))
					.isInstanceOf(ReadFailureException.class).hasMessageContaining("username");
		}

		@Test
		void preservesFieldTypeFailure() {
			ClassCastException failure = new ClassCastException();
			when(document.getId()).thenReturn(USER_ID.toString());
			when(document.getString("name")).thenReturn(DISPLAY_NAME);
			when(document.getString("username")).thenReturn(USERNAME);
			when(document.getString("verifiedPhone")).thenReturn(VERIFIED_PHONE);
			when(document.getString("imageKey")).thenThrow(failure);

			assertThatThrownBy(() -> documentSnapshotToUserProfileConverter.convert(document))
					.isInstanceOf(ReadFailureException.class).hasMessageContaining("imageKey").hasCause(failure);
		}

		@Test
		void propagatesUnexpectedExceptions() {
			IllegalStateException failure = new IllegalStateException();
			when(document.getId()).thenReturn(USER_ID.toString());
			when(document.getString("name")).thenThrow(failure);

			assertThatThrownBy(() -> documentSnapshotToUserProfileConverter.convert(document)).isSameAs(failure);
		}
	}
}
