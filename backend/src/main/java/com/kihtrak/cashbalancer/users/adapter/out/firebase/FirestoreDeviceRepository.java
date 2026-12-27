package com.kihtrak.cashbalancer.users.adapter.out.firebase;

import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.kihtrak.cashbalancer.infrastructure.firebase.FirestoreRepository;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.users.application.port.out.DeviceRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;

/** Stores one push registration per installation in Firestore. */
@Repository
@Profile("!local")
class FirestoreDeviceRepository extends FirestoreRepository implements DeviceRepository {

	FirestoreDeviceRepository(Firestore firestore) {
		super(firestore);
	}

	@Override
	public void register(UUID userId, Registration registration) {
		try {
			deviceDocument(registration.deviceId()).set(Map.of(
					"userId", userId.toString(),
					"platform", registration.platform(),
					"token", registration.token())).get();
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			throw new WriteFailureException("Device registration interrupted", interrupted);
		} catch (ExecutionException | RuntimeException failure) {
			throw new WriteFailureException("Device registration failed", failure);
		}
	}

	@Override
	public void unregister(UUID userId, UUID deviceId) {
		write(transaction -> {
			DocumentReference device = deviceDocument(deviceId);
			DocumentSnapshot registration = transaction.get(device).get();
			if (registration.exists() && userId.toString().equals(registration.getString("userId"))) {
				transaction.delete(device);
			}
			return null;
		});
	}

	private DocumentReference deviceDocument(UUID deviceId) {
		return firestore.collection("devices").document(deviceId.toString());
	}
}
