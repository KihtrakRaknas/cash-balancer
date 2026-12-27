package com.kihtrak.cashbalancer.auth.adapter.out.firebase;

import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.MappedJwtClaimSetConverter;

import java.util.Map;

@Configuration(proxyBeanMethods = false)
@Profile("!local & !component-emulator")
class FirebaseAuthenticationConfiguration {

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
