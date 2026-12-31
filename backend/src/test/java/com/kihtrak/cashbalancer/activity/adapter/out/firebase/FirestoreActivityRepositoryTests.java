package com.kihtrak.cashbalancer.activity.adapter.out.firebase;

import com.google.api.core.ApiFutures;
import com.google.cloud.Timestamp;
import com.google.cloud.firestore.FieldPath;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.QuerySnapshot;
import com.kihtrak.cashbalancer.activity.application.port.out.ActivityRepository.Page;
import com.kihtrak.cashbalancer.activity.application.port.out.ActivityRepository.Position;
import com.kihtrak.cashbalancer.activity.domain.Activity;
import com.kihtrak.cashbalancer.activity.domain.ActivityMetadata;
import com.kihtrak.cashbalancer.infrastructure.firebase.FirestoreTestSupport;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class FirestoreActivityRepositoryTests extends FirestoreTestSupport {

	private static final UUID GROUP_ID = UUID.randomUUID();
	private static final UUID OTHER_GROUP_ID = UUID.randomUUID();
	private static final UUID ACTOR_ID = UUID.randomUUID();
	private static final Instant TIME = Instant.parse("2026-01-01T00:00:00.123456Z");
	private static final UUID HIGH_ID = new UUID(-1, 0);
	private static final UUID LOW_ID = new UUID(0, 1);
	private static final Activity FIRST = new Activity.ParticipantLeft(new ActivityMetadata(HIGH_ID, ACTOR_ID, TIME), ACTOR_ID, "Alice");
	private static final Activity SECOND = new Activity.ParticipantLeft(new ActivityMetadata(LOW_ID, ACTOR_ID, TIME), ACTOR_ID, "Bob");
	private static final Position CURSOR = new Position(TIME, HIGH_ID);

	private static final String PATH = "groups/" + GROUP_ID + "/activity";
	private static final Timestamp TIMESTAMP = Timestamp.ofTimeSecondsAndNanos(TIME.getEpochSecond(), TIME.getNano());

	@Mock
	private ActivityToMapConverter activityToMapConverter;
	@Mock
	private DocumentSnapshotToActivityConverter documentSnapshotToActivityConverter;
	@Mock
	private Query query;
	@Mock
	private QuerySnapshot querySnapshot;
	@Mock
	private QueryDocumentSnapshot highDocument;
	@Mock
	private QueryDocumentSnapshot lowDocument;

	private FirestoreActivityRepository firestoreActivityRepository;

	/** Uses the executor selected by the emulator or Mockito fixture. */
	@BeforeEach
	void setUp() {
		firestoreActivityRepository = new FirestoreActivityRepository(firestoreAtomicExecutor,
				activityToMapConverter, documentSnapshotToActivityConverter);
		when(activityToMapConverter.convert(any())).thenAnswer(call -> {
			Activity.ParticipantLeft event = call.getArgument(0);
			return Map.of(
					"name", event.name(),
					"createdAt", TIMESTAMP
			);
		});
	}

	@Nested
	class CreateActivity {

		/** A duplicate ID cannot replace the original activity. */
		@Test
		void rejectsDuplicate() throws Exception {
			firestoreActivityRepository.createActivity(GROUP_ID, FIRST);
			Activity replacement = new Activity.ParticipantLeft(FIRST.metadata(), ACTOR_ID, "Replacement");

			assertThatThrownBy(() -> firestoreActivityRepository.createActivity(GROUP_ID, replacement))
					.isInstanceOf(DuplicateRecordException.class);
			assertThat(firestoreForInjection.collection(PATH).document(HIGH_ID.toString()).get().get().getString("name"))
					.isEqualTo("Alice");
		}

		/** An aborted atomic operation leaves no activity behind. */
		@Test
		void rollsBackAppend() throws Exception {
			assertThatThrownBy(() -> firestoreAtomicExecutor.executeAtomically(() -> {
				firestoreActivityRepository.createActivity(GROUP_ID, FIRST);
				throw new IllegalStateException("Abort");
			})).isInstanceOf(IllegalStateException.class);

			assertThat(firestoreForInjection.collection(PATH).document(HIGH_ID.toString()).get().get().exists()).isFalse();
		}
	}

	@Nested
	class ListGroupActivity {

		/** Equal timestamps use descending document IDs and the last returned ID becomes the cursor. */
		@Test
		void ordersTiedEntries() {
			firestoreActivityRepository.createActivity(GROUP_ID, SECOND);
			firestoreActivityRepository.createActivity(GROUP_ID, FIRST);
			prepareQuery(Optional.empty());

			Page page = firestoreActivityRepository.listGroupActivity(GROUP_ID, 1, Optional.empty());

			assertThat(page).isEqualTo(new Page(List.of(FIRST), Optional.of(CURSOR)));
		}

		/** The last full page excludes the cursor and activities in other groups. */
		@Test
		void continuesAfterCursor() {
			firestoreActivityRepository.createActivity(GROUP_ID, SECOND);
			firestoreActivityRepository.createActivity(GROUP_ID, FIRST);
			firestoreActivityRepository.createActivity(OTHER_GROUP_ID, SECOND);
			prepareQuery(Optional.of(CURSOR));

			Page page = firestoreActivityRepository.listGroupActivity(GROUP_ID, 1, Optional.of(CURSOR));

			assertThat(page).isEqualTo(new Page(List.of(SECOND), Optional.empty()));
		}
	}

	private void prepareQuery(Optional<Position> after) {
		if (mockStore.isPresent()) {
			when(mockDatabase.collection(PATH).orderBy("createdAt", Query.Direction.DESCENDING)).thenReturn(query);
			when(query.orderBy(FieldPath.documentId(), Query.Direction.DESCENDING)).thenReturn(query);
			if (after.isPresent()) {
				when(query.startAfter(TIMESTAMP, HIGH_ID.toString())).thenReturn(query);
				when(querySnapshot.getDocuments()).thenReturn(List.of(lowDocument));
			} else {
				when(highDocument.getId()).thenReturn(HIGH_ID.toString());
				when(querySnapshot.getDocuments()).thenReturn(List.of(highDocument, lowDocument));
			}
			when(lowDocument.getId()).thenReturn(LOW_ID.toString());
			when(query.limit(2)).thenReturn(query);
			when(query.get()).thenReturn(ApiFutures.immediateFuture(querySnapshot));
		}
		when(documentSnapshotToActivityConverter.convert(any())).thenAnswer(call -> {
			QueryDocumentSnapshot document = call.getArgument(0);
			return document.getId().equals(HIGH_ID.toString()) ? FIRST : SECOND;
		});
	}
}
