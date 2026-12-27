package component;

import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.FirestoreOptions;
import com.google.cloud.storage.Blob;
import com.google.cloud.storage.BlobInfo;
import com.google.cloud.storage.Storage;
import com.kihtrak.cashbalancer.shared.adapter.out.firebase.StorageEmulator;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;
import org.springframework.test.context.DynamicPropertyRegistrar;

import java.net.URI;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;

/** Wires Firebase adapters to isolated emulator resources for one Cucumber scenario. */
@TestConfiguration(proxyBeanMethods = false)
@Profile("component-emulator")
class EmulatorConfiguration {

	private final String project = "demo-cb-" + UUID.randomUUID().toString().substring(0, 21);
	private final String bucket = project + ".appspot.com";

	/**
	 * Overrides the configured bucket for the cloud storage adapter.
	 *
	 * @return registration of this scenario's bucket
	 */
	@Bean
	DynamicPropertyRegistrar emulatorProperties() {
		return registry -> registry.add("firebase.storage.bucket", () -> bucket);
	}

	/**
	 * Verifies that Firestore is reachable before running the scenario.
	 *
	 * @return client scoped to this scenario's Firestore project
	 * @throws Exception if the emulator is unavailable
	 */
	@Bean
	Firestore firestore() throws Exception {
		String host = System.getenv("FIRESTORE_EMULATOR_HOST");
		if (host == null || host.isBlank()) {
			throw new IllegalStateException("Set FIRESTORE_EMULATOR_HOST to the running Firestore emulator");
		}
		Firestore firestore = FirestoreOptions.newBuilder().setProjectId(project)
				.setEmulatorHost(host).build().getService();
		try {
			firestore.document("testSupport/probe").get().get(3, TimeUnit.SECONDS);
			return firestore;
		} catch (Exception failure) {
			firestore.close();
			throw new IllegalStateException("Cannot reach Firestore emulator at " + host, failure);
		}
	}

	/**
	 * Connects to the Storage emulator using the SDK's resumable upload API.
	 *
	 * @return credential-free client for this scenario
	 */
	@Bean(destroyMethod = "close")
	Storage storage() {
		Storage client = StorageEmulator.connect(bucket).orElseThrow(() ->
				new IllegalStateException("Set FIREBASE_STORAGE_EMULATOR_HOST to the running Storage emulator"));
		Storage storage = StorageEmulator.adaptUploads(client);
		// The emulator has no signing credentials. Check the real object before issuing a test URL.
		doAnswer(call -> {
			BlobInfo image = call.getArgument(0);
			if (client.get(image.getBlobId()) == null) {
				throw new IllegalStateException("Missing emulator image");
			}
			return URI.create("https://images.invalid/" + UUID.randomUUID()).toURL();
		}).when(storage).signUrl(any(BlobInfo.class), anyLong(), any(TimeUnit.class), any(Storage.SignUrlOption.class));
		return storage;
	}

	/**
	 * Removes uploaded objects before Spring closes the client.
	 *
	 * @param storage emulator client
	 * @return cleanup callback limited to this scenario's bucket
	 */
	@Bean
	DisposableBean clearScenarioBucket(Storage storage) {
		return () -> {
			for (Blob image : storage.list(bucket).iterateAll()) {
				storage.delete(image.getBlobId());
			}
		};
	}
}
