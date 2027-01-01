package com.kihtrak.cashbalancer.groups.adapter.out.firebase;

import com.google.api.core.ApiFutures;
import com.google.cloud.Timestamp;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.FieldPath;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.QuerySnapshot;
import com.kihtrak.cashbalancer.groups.adapter.out.firebase.GroupReadData.GroupFields;
import com.kihtrak.cashbalancer.groups.adapter.out.firebase.GroupReadData.MemberFields;
import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository.GroupDetails;
import com.kihtrak.cashbalancer.groups.domain.Group;
import com.kihtrak.cashbalancer.infrastructure.firebase.FirestoreTestSupport;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.StaleRevisionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class FirestoreGroupRepositoryTests extends FirestoreTestSupport {

	private static final Instant CREATED_AT = Instant.parse("2026-01-01T00:00:00.123456Z");
	private static final UUID USER_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
	private static final UUID FORMER_ID = UUID.randomUUID();
	private static final UUID GUEST_ID = UUID.fromString("f0000000-0000-4000-8000-000000000002");
	private static final UUID GROUP_ID = UUID.randomUUID();

	@Mock
	private GroupReadDataToGroupDetailsConverter groupReadDataToGroupDetailsConverter;

	@Mock
	private GroupDetailsToMapConverter groupDetailsToMapConverter;

	@Mock
	private Group group;

	@Mock
	private GroupDetails expectedGroup;

	@Mock
	private DocumentSnapshot documentSnapshot;

	private FirestoreGroupRepository firestoreGroupRepository;

	/** Uses the executor selected by the Firestore test fixture. */
	@BeforeEach
	void setUp() {
		firestoreGroupRepository = new FirestoreGroupRepository(firestoreAtomicExecutor,
				groupReadDataToGroupDetailsConverter, groupDetailsToMapConverter);
	}

	@Nested
	class CreateGroup {

		/** Supplies a group ID and the serialized fields for the write. */
		@BeforeEach
		void prepareGroup() {
			when(group.groupId()).thenReturn(GROUP_ID);
			when(groupDetailsToMapConverter.convert(new GroupDetails(group, 1L, CREATED_AT)))
					.thenReturn(Map.of("name", "Trip"));
		}

		/** Converts the new group at revision 1 with the supplied creation timestamp. */
		@Test
		void savesGroup() throws Exception {
			firestoreGroupRepository.createGroup(group, CREATED_AT);

			DocumentReference document = firestoreForInjection.collection("groups").document(GROUP_ID.toString());
			assertThat(document.get().get().getString("name")).isEqualTo("Trip");
		}

		/** Creation cannot overwrite a group with the same ID. */
		@Test
		void rejectsDuplicate() {
			firestoreGroupRepository.createGroup(group, CREATED_AT);
			assertThatThrownBy(() -> firestoreGroupRepository.createGroup(group, CREATED_AT))
					.isInstanceOf(DuplicateRecordException.class);
		}

		/** A failed activity write aborts the group write in the same transaction. */
		@Test
		void rollsBackGroup() throws Exception {
			assertThatThrownBy(() -> firestoreAtomicExecutor.executeAtomically(() -> {
				firestoreGroupRepository.createGroup(group, CREATED_AT);
				throw new IllegalStateException("Activity write failed");
			})).isInstanceOf(IllegalStateException.class);

			DocumentReference document = firestoreForInjection.collection("groups").document(GROUP_ID.toString());
			assertThat(document.get().get().exists()).isFalse();
		}
	}

	@Nested
	class GetGroup {

		/** Converts the requested group document. */
		@Test
		void returnsStoredGroup() throws Exception {
			GroupFields fields = groupFields();
			DocumentReference reference = firestoreForInjection.collection("groups").document(GROUP_ID.toString());
			if (mockStore.isPresent()) {
				when(reference.get()).thenReturn(ApiFutures.immediateFuture(documentSnapshot));
				when(documentSnapshot.exists()).thenReturn(true);
				when(documentSnapshot.getId()).thenReturn(GROUP_ID.toString());
				when(documentSnapshot.toObject(GroupFields.class)).thenReturn(fields);
			} else {
				reference.set(fields).get();
			}
			when(groupReadDataToGroupDetailsConverter.convert(any())).thenReturn(expectedGroup);

			assertThat(firestoreGroupRepository.getGroup(GROUP_ID)).contains(expectedGroup);
		}

		/** A missing document skips conversion. */
		@Test
		void returnsEmptyForMissingGroup() {
			assertThat(firestoreGroupRepository.getGroup(GROUP_ID)).isEmpty();
			verifyNoMoreInteractions(groupReadDataToGroupDetailsConverter);
		}
	}

	/** The converter receives the stored membership flags and placeholder details. */
	@Test
	void loadsStoredMemberships() throws Exception {
		when(groupReadDataToGroupDetailsConverter.convert(any())).thenReturn(expectedGroup);
		GroupFields group = groupFields();
		if (mockStore.isPresent()) {
			mockMembershipQuery(group);
		} else {
			firestoreForInjection.collection("groups").document(GROUP_ID.toString()).set(group).get();
		}

		assertThat(firestoreGroupRepository.listGroupsForUser(USER_ID, false)).containsExactly(expectedGroup);

		ArgumentCaptor<GroupReadData> source = ArgumentCaptor.forClass(GroupReadData.class);
		verify(groupReadDataToGroupDetailsConverter).convert(source.capture());
		GroupReadData data = source.getValue();
		assertThat(data.groupId()).isEqualTo(GROUP_ID);
		assertThat(data.group()).usingRecursiveComparison().isEqualTo(group);
	}

	private GroupFields groupFields() {
		GroupFields group = new GroupFields();
		group.name = "Trip";
		group.currency = "USD";
		group.revision = 2;
		group.simplifyPayments = true;
		group.lastActivityAt = Timestamp.ofTimeSecondsAndNanos(100, 0);
		group.balances = Map.of(
				USER_ID.toString(), -25L,
				GUEST_ID.toString(), 25L
		);
		group.obligations = Map.of(USER_ID + "_" + GUEST_ID, 25L);
		MemberFields user = new MemberFields();
		user.active = true;
		MemberFields guest = new MemberFields();
		guest.active = true;
		guest.placeholder = true;
		guest.name = "Guest";
		group.members = Map.of(
				USER_ID.toString(), user,
				FORMER_ID.toString(), new MemberFields(),
				GUEST_ID.toString(), guest
		);
		return group;
	}

	private void mockMembershipQuery(GroupFields group) {
		String id = USER_ID.toString();
		Query memberships = mock(Query.class);
		QueryDocumentSnapshot document = mock(QueryDocumentSnapshot.class);
		when(document.getId()).thenReturn(GROUP_ID.toString());
		when(document.toObject(GroupFields.class)).thenReturn(group);
		QuerySnapshot groups = mock(QuerySnapshot.class);
		when(groups.iterator()).thenReturn(List.of(document).iterator());
		when(mockDatabase.collection("groups").whereEqualTo(FieldPath.of("members", id, "active"), true))
				.thenReturn(memberships);
		when(memberships.whereEqualTo(FieldPath.of("members", id, "placeholder"), false)).thenReturn(memberships);
		when(memberships.whereEqualTo(FieldPath.of("members", id, "archived"), false)).thenReturn(memberships);
		when(memberships.get()).thenReturn(ApiFutures.immediateFuture(groups));
	}

	@Nested
	class UpdateGroup {
		/** Seeds the existing revision before each update. */
		@BeforeEach
		void seedRevision() throws Exception {
			when(group.groupId()).thenReturn(GROUP_ID);
			firestoreForInjection.collection("groups").document(GROUP_ID.toString()).set(Map.of("revision", 1L)).get();
		}

		/** The new revision and activity time are serialized together. */
		@Test
		void advancesRevision() throws Exception {
			when(groupDetailsToMapConverter.convert(new GroupDetails(group, 2L, CREATED_AT)))
					.thenReturn(Map.of("revision", 2L));
			firestoreGroupRepository.updateGroup(group, CREATED_AT, 1L);
			DocumentReference document = firestoreForInjection.collection("groups").document(GROUP_ID.toString());
			assertThat(document.get().get().getLong("revision")).isEqualTo(2L);
		}

		/** A stale update cannot replace the stored group. */
		@Test
		void rejectsStaleRevision() {
			assertThatThrownBy(() -> firestoreGroupRepository.updateGroup(group, CREATED_AT, 0L))
					.isInstanceOf(StaleRevisionException.class);
		}
	}
}
