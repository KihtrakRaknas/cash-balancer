package com.kihtrak.cashbalancer.infrastructure.firebase.auth;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.MappedJwtClaimSetConverter;

import java.io.IOException;
import java.util.Map;

@Configuration(proxyBeanMethods = false)
@Profile("!local")
class FirebaseAuthenticationConfiguration {

	@Bean(destroyMethod = "delete")
	FirebaseApp firebaseApp(@Value("${firebase.project.id}") String projectId) throws IOException {
		var options = FirebaseOptions.builder()
				.setProjectId(projectId)
				.setCredentials(GoogleCredentials.getApplicationDefault())
				.build();
		return FirebaseApp.initializeApp(options);
	}

	@Bean
	JwtDecoder firebaseIdTokens(FirebaseApp app) {
		return decoder(FirebaseAuth.getInstance(app));
	}

	static JwtDecoder decoder(FirebaseAuth auth) {
		var converter = MappedJwtClaimSetConverter.withDefaults(Map.of());
		return token -> {
			try {
				var verified = auth.verifyIdToken(token);
				var claims = converter.convert(verified.getClaims());
				return Jwt.withTokenValue(token).header("typ", "JWT")
						.claims(values -> values.putAll(claims)).build();
			} catch (FirebaseAuthException exception) {
				throw new BadJwtException("Invalid Firebase ID token", exception);
			}
		};
	}
}
