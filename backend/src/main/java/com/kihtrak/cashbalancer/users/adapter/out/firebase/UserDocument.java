package com.kihtrak.cashbalancer.users.adapter.out.firebase;

import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.domain.ExternalIdentity;
import com.kihtrak.cashbalancer.users.domain.UserProfile;

import java.util.UUID;

/**
 * Values used to write a complete Firestore user document.
 *
 * @param profile account details
 * @param identity linked authentication issuer and subject
 */
record UserDocument(UserProfile profile, ExternalIdentity identity) {

	/**
	 * Parses the account UUID stored as the Firestore document ID.
	 *
	 * @param documentId ID of a user document
	 * @return the account UUID
	 * @throws ReadFailureException if the document ID cannot be parsed as a UUID
	 */
	static UUID parseUserId(String documentId) {
		try {
			return UUID.fromString(documentId);
		} catch (IllegalArgumentException failure) {
			throw new ReadFailureException("Invalid user document UUID", failure);
		}
	}
}
