package com.kihtrak.cashbalancer.activity.adapter.out.firebase;

import com.google.cloud.Timestamp;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.FieldPath;
import com.google.cloud.firestore.Query;
import com.kihtrak.cashbalancer.activity.application.port.out.ActivityRepository;
import com.kihtrak.cashbalancer.activity.domain.Activity;
import com.kihtrak.cashbalancer.infrastructure.firebase.FirestoreAtomicExecutor;
import com.kihtrak.cashbalancer.infrastructure.firebase.FirestoreRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@Profile("!local")
class FirestoreActivityRepository extends FirestoreRepository implements ActivityRepository {

	private final ActivityToMapConverter activityToMapConverter;
	private final DocumentSnapshotToActivityConverter documentSnapshotToActivityConverter;

	FirestoreActivityRepository(FirestoreAtomicExecutor firestoreAtomicExecutor,
			ActivityToMapConverter activityToMapConverter,
			DocumentSnapshotToActivityConverter documentSnapshotToActivityConverter) {
		super(firestoreAtomicExecutor);
		this.activityToMapConverter = activityToMapConverter;
		this.documentSnapshotToActivityConverter = documentSnapshotToActivityConverter;
	}

	/** Activity IDs are unique within the owning group's subcollection. */
	private CollectionReference activityCollection(UUID groupId) {
		return firestore.collection("groups/" + groupId + "/activity");
	}

	@Override
	public void createActivity(UUID groupId, Activity activity) {
		DocumentReference document = activityCollection(groupId).document(activity.metadata().activityId().toString());
		write(batch -> batch.create(document, activityToMapConverter.convert(activity)));
	}

	@Override
	public Page listGroupActivity(UUID groupId, int limit, Optional<Position> after) {
		Query query = activityCollection(groupId)
				.orderBy("createdAt", Query.Direction.DESCENDING)
				.orderBy(FieldPath.documentId(), Query.Direction.DESCENDING);
		if (after.isPresent()) {
			Position position = after.get();
			Instant time = position.createdAt();
			Timestamp timestamp = Timestamp.ofTimeSecondsAndNanos(time.getEpochSecond(), time.getNano());
			query = query.startAfter(timestamp, position.activityId().toString());
		}
		List<Activity> entries = readQuery(query.limit(limit + 1)).getDocuments().stream()
				.map(documentSnapshotToActivityConverter::convert).toList();
		return Page.fromOrderedEntries(entries, limit);
	}
}
