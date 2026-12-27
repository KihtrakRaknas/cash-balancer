package com.kihtrak.cashbalancer.users.adapter.out.firebase;

import com.kihtrak.cashbalancer.users.domain.ExternalIdentity;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.springframework.context.annotation.Profile;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/** Builds the Firestore field map, omitting absent phone and image fields. */
@Component
@Profile("!local")
final class UserDocumentToMapConverter implements Converter<UserDocument, Map<String, Object>> {

	@Override
	public Map<String, Object> convert(UserDocument document) {
		UserProfile profile = document.profile();
		ExternalIdentity identity = document.identity();
		Map<String, Object> fields = new HashMap<>();

		fields.put("name", profile.name());
		fields.put("username", profile.username());
		fields.put("revision", document.revision());
		fields.put("identityIssuer", identity.issuer());
		fields.put("identitySubject", identity.subject());
		if (profile.verifiedPhone().isPresent()) {
			fields.put("verifiedPhone", profile.verifiedPhone().get());
		}
		if (profile.imageKey().isPresent()) {
			fields.put("imageKey", profile.imageKey().get());
		}

		return fields;
	}
}
