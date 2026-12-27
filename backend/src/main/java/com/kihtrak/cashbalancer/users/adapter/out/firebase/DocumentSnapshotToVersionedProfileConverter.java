package com.kihtrak.cashbalancer.users.adapter.out.firebase;

import com.google.cloud.firestore.DocumentSnapshot;
import com.kihtrak.cashbalancer.users.application.port.out.UserRepository.VersionedProfile;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.springframework.context.annotation.Profile;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Reads a versioned profile using the Firestore document ID as the user UUID. */
@Component
@Profile("!local")
final class DocumentSnapshotToVersionedProfileConverter implements Converter<DocumentSnapshot, VersionedProfile> {

	@Override
	public VersionedProfile convert(DocumentSnapshot document) {
		UserProfile profile = new UserProfile(UUID.fromString(document.getId()),
				Objects.requireNonNull(document.getString("name")),
				Objects.requireNonNull(document.getString("username")),
				Optional.ofNullable(document.getString("verifiedPhone")),
				Optional.ofNullable(document.getString("imageKey")));
		return new VersionedProfile(profile, document.getLong("revision"));
	}
}
