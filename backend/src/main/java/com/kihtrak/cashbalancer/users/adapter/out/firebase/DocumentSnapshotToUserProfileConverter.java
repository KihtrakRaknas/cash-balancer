package com.kihtrak.cashbalancer.users.adapter.out.firebase;

import com.google.cloud.firestore.DocumentSnapshot;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.springframework.context.annotation.Profile;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/** Reads a profile using the Firestore document ID as the user UUID. */
@Component
@Profile("!local")
final class DocumentSnapshotToUserProfileConverter implements Converter<DocumentSnapshot, UserProfile> {

	/**
	 * Converts an existing user document into a profile.
	 *
	 * @param document stored user document
	 * @return the profile identified by the document UUID
	 * @throws ReadFailureException if the ID is invalid, a required field is missing,
	 *         or a profile field has the wrong type
	 */
	@Override
	public UserProfile convert(DocumentSnapshot document) {
		UUID userId = UserDocument.parseUserId(document.getId());
		String name = readRequiredString(document, "name");
		String username = readRequiredString(document, "username");
		Optional<String> verifiedPhone = readString(document, "verifiedPhone");
		Optional<String> imageKey = readString(document, "imageKey");
		return new UserProfile(userId, name, username, verifiedPhone, imageKey);
	}

	private String readRequiredString(DocumentSnapshot document, String field) {
		return readString(document, field).orElseThrow(
				() -> new ReadFailureException("Missing user profile field " + field));
	}

	private Optional<String> readString(DocumentSnapshot document, String field) {
		try {
			return Optional.ofNullable(document.getString(field));
		} catch (ClassCastException failure) {
			throw new ReadFailureException("Expected a string for user profile field " + field, failure);
		}
	}
}
