package com.kihtrak.cashbalancer.users.adapter.out.firebase;

import com.kihtrak.cashbalancer.users.domain.ExternalIdentity;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class UserDocumentToMapConverterTests {

	private static final UserProfile USER = new UserProfile(
			UUID.fromString("60ca118b-552b-478c-8102-ccf643e6c84e"), "Alice", "alice",
			Optional.empty(), Optional.empty());
	private static final ExternalIdentity IDENTITY = new ExternalIdentity("issuer", "subject");
	private static final UserDocument DOCUMENT = new UserDocument(USER, 3L, IDENTITY);

	@InjectMocks
	private UserDocumentToMapConverter converter;

	/** Verifies the exact fields written when phone and image are absent. */
	@Test
	void convertWritesOnlyPresentFields() {
		Map<String, Object> fields = converter.convert(DOCUMENT);

		assertThat(fields).containsExactlyInAnyOrderEntriesOf(Map.of(
				"name", USER.name(),
				"username", USER.username(),
				"revision", DOCUMENT.revision(),
				"identityIssuer", IDENTITY.issuer(),
				"identitySubject", IDENTITY.subject()));
	}
}
