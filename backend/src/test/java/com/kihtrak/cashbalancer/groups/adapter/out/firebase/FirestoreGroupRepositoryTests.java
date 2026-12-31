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
import com.kihtrak.cashbalancer.infrastructure.firebase.FirestoreTestSupport;
import com.kihtrak.cashbalancer.users.application.port.out.UserRepository;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class FirestoreGroupRepositoryTests extends FirestoreTestSupport {

	private static final UUID USER_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
	private static final UUID FORMER_ID = UUID.randomUUID();
	private static final UUID GUEST_ID = UUID.fromString("f0000000-0000-4000-8000-000000000002");
	private static final UUID GROUP_ID = UUID.randomUUID();
	private static final UserProfile USER = new UserProfile(USER_ID, "Alice", "alice", Optional.empty(), Optional.of("avatar"));
	private static final UserProfile FORMER = new UserProfile(FORMER_ID, "Bob", "bob", Optional.empty(), Optional.empty());

	@Mock
	private UserRepository userRepository;

	@Mock
	private GroupReadDataToGroupDetailsConverter groupReadDataToGroupDetailsConverter;

	@Mock
	private GroupDetails expectedGroup;

	@Mock
	private DocumentSnapshot documentSnapshot;

	private FirestoreGroupRepository firestoreGroupRepository;

	/** Uses the executor selected by the Firestore test fixture. */
	@BeforeEach
	void setUp() {
		firestoreGroupRepository = new FirestoreGroupRepository(firestoreAtomicExecutor, userRepository,
				groupReadDataToGroupDetailsConverter);
	}

	@Nested
	class GetGroup {

		/** Resolves the requested document and its linked participant profiles. */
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
			when(userRepository.findById(USER_ID)).thenReturn(Optional.of(USER));
			when(userRepository.findById(FORMER_ID)).thenReturn(Optional.of(FORMER));
			when(groupReadDataToGroupDetailsConverter.convert(any())).thenReturn(expectedGroup);

			assertThat(firestoreGroupRepository.getGroup(GROUP_ID)).contains(expectedGroup);
			verify(userRepository).findById(USER_ID);
			verify(userRepository).findById(FORMER_ID);
			verifyNoMoreInteractions(userRepository);
		}

		/** A missing document does not trigger profile lookups. */
		@Test
		void returnsEmptyForMissingGroup() {
			assertThat(firestoreGroupRepository.getGroup(GROUP_ID)).isEmpty();
			verifyNoMoreInteractions(userRepository, groupReadDataToGroupDetailsConverter);
		}
	}

	/** The converter receives the complete stored group and current and former linked profiles. */
	@Test
	void loadsLinkedProfiles() throws Exception {
		when(groupReadDataToGroupDetailsConverter.convert(any())).thenReturn(expectedGroup);
		when(userRepository.findById(USER_ID)).thenReturn(Optional.of(USER));
		when(userRepository.findById(FORMER_ID)).thenReturn(Optional.of(FORMER));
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
		assertThat(data.profiles()).containsOnlyKeys(USER_ID, FORMER_ID);
		verify(userRepository).findById(USER_ID);
		verify(userRepository).findById(FORMER_ID);
		verifyNoMoreInteractions(userRepository);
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
}
