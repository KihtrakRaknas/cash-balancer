package com.kihtrak.cashbalancer.users.adapter.out.firebase;

import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.kihtrak.cashbalancer.infrastructure.firebase.FirestoreAtomicExecutor;
import com.kihtrak.cashbalancer.infrastructure.firebase.FirestoreRepository;
import com.kihtrak.cashbalancer.users.application.port.out.DeviceRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.UUID;

/** Stores one push registration per installation in Firestore. */
@Repository
@Profile("!local")
class FirestoreDeviceRepository extends FirestoreRepository implements DeviceRepository {

	FirestoreDeviceRepository(FirestoreAtomicExecutor firestoreAtomicExecutor) {
		super(firestoreAtomicExecutor);
	}

	@Override
	public void register(UUID userId, Registration registration) {
		Map<String, Object> fields = Map.of(
				"userId", userId.toString(),
				"platform", registration.platform(),
				"token", registration.token()
		);
		DocumentReference device = deviceDocument(registration.deviceId());
		write(writer -> writer.set(device, fields));
	}

	@Override
	public void unregister(UUID userId, UUID deviceId) {
		// Keep the ownership check and delete atomic so a delayed sign-out cannot
		// delete a new registration if another user signs in between the two steps.
		firestoreAtomicExecutor.executeAtomically(() -> {
			DocumentReference device = deviceDocument(deviceId);
			DocumentSnapshot registration = readDocument(device);
			if (registration.exists() && userId.toString().equals(registration.getString("userId"))) {
				write(writer -> writer.delete(device));
			}
		});
	}

	private DocumentReference deviceDocument(UUID deviceId) {
		return firestore.collection("devices").document(deviceId.toString());
	}
}
