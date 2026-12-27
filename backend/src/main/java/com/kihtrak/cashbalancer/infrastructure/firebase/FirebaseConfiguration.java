package com.kihtrak.cashbalancer.infrastructure.firebase;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageOptions;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.cloud.FirestoreClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import java.io.IOException;

@Configuration(proxyBeanMethods = false)
@Profile("!local & !component-emulator")
class FirebaseConfiguration {

	@Bean(destroyMethod = "delete")
	FirebaseApp firebaseApp(@Value("${firebase.project.id}") String projectId) throws IOException {
		var options = FirebaseOptions.builder()
				.setProjectId(projectId)
				.setCredentials(GoogleCredentials.getApplicationDefault())
				.build();
		return FirebaseApp.initializeApp(options);
	}

	/**
	 * Creates a Cloud Storage client using application default credentials.
	 *
	 * @param projectId Firebase project ID
	 * @return the storage client for the configured project
	 */
	@Bean
	Storage storage(@Value("${firebase.project.id}") String projectId) {
		return StorageOptions.newBuilder().setProjectId(projectId).build().getService();
	}

	// FirebaseApp.delete() closes its managed Firestore client.
	@Bean(destroyMethod = "")
	Firestore firestore(FirebaseApp app) {
		return FirestoreClient.getFirestore(app);
	}
}
