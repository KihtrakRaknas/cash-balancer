package com.kihtrak.cashbalancer.groups.application;

import com.kihtrak.cashbalancer.activity.application.port.out.ActivityRepository;
import com.kihtrak.cashbalancer.activity.domain.Activity;
import com.kihtrak.cashbalancer.activity.domain.Change;
import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository.GroupDetails;
import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository;
import com.kihtrak.cashbalancer.groups.domain.Group;
import com.kihtrak.cashbalancer.shared.application.ImageDownload;
import com.kihtrak.cashbalancer.shared.application.ImageService;
import com.kihtrak.cashbalancer.shared.application.ImageType;
import com.kihtrak.cashbalancer.shared.application.exception.ForbiddenException;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.RecordNotFoundException;
import com.kihtrak.cashbalancer.shared.application.exception.StaleRevisionException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.shared.application.port.out.AtomicExecutor;
import com.kihtrak.cashbalancer.shared.application.port.out.ImageStorage;
import com.kihtrak.cashbalancer.transactions.application.port.out.TransactionRepository;
import com.kihtrak.cashbalancer.users.application.port.out.UserRepository;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.eclipse.collections.impl.factory.Lists;
import org.eclipse.collections.impl.factory.Maps;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupServiceTests {

	private static final UUID GROUP_ID = UUID.fromString("c98319db-72ba-4b18-bb8b-27269ee42c4c");
	private static final UUID ACTOR_ID = UUID.fromString("a68a51b4-b2b0-4873-b8c0-795637457f84");
	private static final Group GROUP = new Group(GROUP_ID, "Trip", Optional.empty(), Currency.getInstance("USD"),
			true, Optional.empty(), Maps.immutable.of(ACTOR_ID, Group.Member.builder()
					.active(true)
					.placeholderName(Optional.empty())
					.build()),
			new Group.Balances(Maps.immutable.of(ACTOR_ID, 0L), Lists.immutable.empty()));
	private static final long REVISION = 2L;
	private static final Group.Member MEMBER = Group.Member.builder()
			.active(true)
			.placeholderName(Optional.empty())
			.build();
	private static final UUID OTHER_ID = UUID.randomUUID();
	private static final Group TRIP = new Group(GROUP_ID, "Trip", Optional.empty(), Currency.getInstance("USD"),
			true, Optional.of("photo"), Maps.immutable.of(ACTOR_ID, MEMBER),
			new Group.Balances(Maps.immutable.of(ACTOR_ID, -42L, OTHER_ID, 42L), Lists.immutable.empty()));
	private static final Group HOME = new Group(UUID.randomUUID(), "Home", Optional.empty(), Currency.getInstance("USD"),
			true, Optional.empty(), Maps.immutable.of(ACTOR_ID, MEMBER),
			new Group.Balances(Maps.immutable.empty(), Lists.immutable.empty()));
	private static final List<GroupDetails> GROUPS = List.of(
			new GroupDetails(TRIP, REVISION, Instant.EPOCH), new GroupDetails(HOME, REVISION, Instant.EPOCH));
	private static final ImageDownload AVATAR = new ImageDownload(URI.create("https://example.com/avatar"),
			OffsetDateTime.parse("2026-01-01T00:00Z"));
	private static final ImageDownload PHOTO = new ImageDownload(URI.create("https://example.com/photo"), AVATAR.expiresAt());

	private static final UUID GUEST_ID = UUID.randomUUID();
	private static final UserProfile PROFILE = new UserProfile(ACTOR_ID, "Alice", "alice", Optional.empty(), Optional.of("avatar"));
	private static final UserProfile FORMER = new UserProfile(OTHER_ID, "Bob", "bob", Optional.empty(), Optional.empty());
	private static final UserProfile CREATOR = new UserProfile(ACTOR_ID, "Alice", "alice", Optional.empty(), Optional.empty());

	@Mock
	private Clock clock;

	@Mock
	private UserRepository userRepository;

	@Mock
	private AtomicExecutor atomicExecutor;

	@Mock
	private GroupRepository groupRepository;

	@Mock
	private ActivityRepository activityRepository;

	@Mock
	private TransactionRepository transactionRepository;

	@Mock
	private ImageService imageService;

	@Mock
	private ImageStorage imageStorage;

	@InjectMocks
	private GroupService groupService;

	@Nested
	class GetGroup {

		/** Combines the member's summary with balances and payment suggestions. */
		@Test
		void returnsMemberOverview() {
			when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(PROFILE));
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(GROUPS.getFirst()));
			when(imageStorage.generateDownloadUrl("avatar")).thenReturn(AVATAR);
			when(imageStorage.generateDownloadUrl("photo")).thenReturn(PHOTO);
			when(transactionRepository.countPendingReviews(GROUP_ID, ACTOR_ID)).thenReturn(2L);

			GroupOverview overview = groupService.getGroup(GROUP_ID, ACTOR_ID);

			assertThat(overview.summary().myBalanceMinor()).isEqualTo(-42);
			assertThat(overview.summary().pendingReviewCount()).isEqualTo(2);
			assertThat(overview.summary().image()).contains(PHOTO);
			assertThat(overview.balances()).isEqualTo(TRIP.balances().netMinor());
			assertThat(overview.paymentObligations()).containsExactly(new Group.Obligation(ACTOR_ID, OTHER_ID, 42));
		}

		/** A missing linked profile cannot silently turn an account into a placeholder. */
		@Test
		void rejectsMissingLinkedProfile() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(GROUPS.getFirst()));
			when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.empty());

			assertThatThrownBy(() -> groupService.getGroup(GROUP_ID, ACTOR_ID))
					.isInstanceOf(ReadFailureException.class);
		}

		/** Former accounts use their current profile while placeholders use only their stored name. */
		@Test
		void resolvesFormerMembersAndPlaceholders() {
			Group.Member former = MEMBER.toBuilder().active(false).build();
			Group.Member guest = Group.Member.builder()
					.active(true)
					.placeholderName(Optional.of("Guest"))
					.build();
			Group group = Group.builder()
					.groupId(GROUP_ID)
					.name(GROUP.name())
					.currency(GROUP.currency())
					.description(Optional.empty())
					.imageKey(Optional.empty())
					.members(Maps.immutable.of(ACTOR_ID, MEMBER, OTHER_ID, former, GUEST_ID, guest))
					.balances(GROUP.balances())
					.build();
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(new GroupDetails(group, REVISION, Instant.EPOCH)));
			when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(CREATOR));
			when(userRepository.findById(OTHER_ID)).thenReturn(Optional.of(FORMER));

			GroupOverview result = groupService.getGroup(GROUP_ID, ACTOR_ID);

			assertThat(result.summary().members()).filteredOn(member -> !member.active())
					.extracting(GroupSummaryItem.MemberSummary::name).containsExactly("Bob");
			assertThat(result.summary().members()).filteredOn(GroupSummaryItem.MemberSummary::placeholder)
					.singleElement().satisfies(member -> {
						assertThat(member.name()).isEqualTo("Guest");
						assertThat(member.image()).isEmpty();
					});
			verify(userRepository).findById(ACTOR_ID);
			verify(userRepository).findById(OTHER_ID);
			verifyNoMoreInteractions(userRepository);
		}

		/** A missing group is distinguishable from an existing group with restricted access. */
		@Test
		void rejectsMissingGroup() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.empty());

			assertThatThrownBy(() -> groupService.getGroup(GROUP_ID, ACTOR_ID))
					.isInstanceOf(RecordNotFoundException.class);
		}

		/** Nonmembers cannot trigger review queries or obtain signed image links. */
		@Test
		void rejectsNonmember() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(GROUPS.getFirst()));

			assertThatThrownBy(() -> groupService.getGroup(GROUP_ID, OTHER_ID))
					.isInstanceOf(ForbiddenException.class);
			verifyNoInteractions(userRepository, imageStorage, transactionRepository);
		}
	}

	@Nested
	class ListGroups {

		/** Only the requesting member's balance is listed, defaulting to zero when absent. */
		@Test
		void selectsMemberBalance() {
			when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(CREATOR));
			when(groupRepository.listGroupsForUser(ACTOR_ID, false)).thenReturn(GROUPS);

			List<GroupSummaryItem> groups = groupService.listGroups(ACTOR_ID, false);

			assertThat(groups).extracting(GroupSummaryItem::myBalanceMinor).containsExactly(-42L, 0L);
		}

		/** A group archived by the requesting member retains its activity time. */
		@Test
		void listsArchivedGroup() {
			when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(CREATOR));
			Group.Member member = GROUP.members().get(ACTOR_ID).toBuilder().archived(true).build();
			Group archived = new Group(GROUP_ID, GROUP.name(), GROUP.description(), GROUP.currency(),
					GROUP.simplifyPayments(), GROUP.imageKey(), Maps.immutable.of(ACTOR_ID, member), GROUP.balances());
			when(groupRepository.listGroupsForUser(ACTOR_ID, true))
					.thenReturn(List.of(new GroupDetails(archived, REVISION, Instant.EPOCH)));

			GroupSummaryItem listed = groupService.listGroups(ACTOR_ID, true).getFirst();

			assertThat(listed.archived()).isTrue();
			assertThat(listed.lastActivityAt()).isEqualTo(Instant.EPOCH);
		}

		/** Each group receives the review count for the requesting user. */
		@Test
		void includesPendingReviewsPerGroup() {
			when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(CREATOR));
			when(groupRepository.listGroupsForUser(ACTOR_ID, false)).thenReturn(GROUPS);
			when(transactionRepository.countPendingReviews(TRIP.groupId(), ACTOR_ID)).thenReturn(2L);
			when(transactionRepository.countPendingReviews(HOME.groupId(), ACTOR_ID)).thenReturn(1L);

			List<GroupSummaryItem> groups = groupService.listGroups(ACTOR_ID, false);

			assertThat(groups).extracting(GroupSummaryItem::pendingReviewCount).containsExactly(2L, 1L);
		}

		/** A shared account needs only one profile read and one signed image per list request. */
		@Test
		void reusesProfilesAndDownloads() {
			when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(PROFILE));
			when(groupRepository.listGroupsForUser(ACTOR_ID, false)).thenReturn(GROUPS);
			when(imageStorage.generateDownloadUrl("avatar")).thenReturn(AVATAR);
			when(imageStorage.generateDownloadUrl("photo")).thenReturn(PHOTO);

			List<GroupSummaryItem> groups = groupService.listGroups(ACTOR_ID, false);

			assertThat(groups.getFirst().image()).contains(PHOTO);
			assertThat(groups.getLast().image()).isEmpty();
			assertThat(groups).allSatisfy(group -> assertThat(group.members().getFirst().image()).contains(AVATAR));
			verify(userRepository).findById(ACTOR_ID);
			verify(imageStorage).generateDownloadUrl("avatar");
		}
	}

	@Nested
	class CreateGroup {

		/** The creator and activity share the group ID and creation time across retries. */
		@Test
		void createsGroupAndActivityTogether() {
			when(clock.instant()).thenReturn(Instant.EPOCH);
			when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(CREATOR));
			when(atomicExecutor.executeAtomically(org.mockito.ArgumentMatchers.<Supplier<GroupOverview>>any())).thenAnswer(call -> {
				Supplier<GroupOverview> operation = call.getArgument(0);
				verifyNoInteractions(groupRepository, activityRepository);
				return operation.get();
			});

			GroupOverview created = groupService.createGroup(ACTOR_ID, " Trip ", Optional.of("  "), "USD", true);

			ArgumentCaptor<Group> group = ArgumentCaptor.forClass(Group.class);
			verify(groupRepository).createGroup(group.capture(), eq(Instant.EPOCH));
			UUID groupId = created.summary().groupId();
			assertThat(group.getValue().groupId()).isEqualTo(groupId);
			assertThat(group.getValue().members().get(ACTOR_ID).placeholderName()).isEmpty();
			assertThat(created.summary().members().getFirst().name()).isEqualTo(CREATOR.name());
			verify(userRepository).findById(ACTOR_ID);
			assertThat(created.summary().lastActivityAt()).isEqualTo(Instant.EPOCH);
			assertThat(created.description()).isEmpty();
			ArgumentCaptor<Activity.GroupCreated> activity = ArgumentCaptor.forClass(Activity.GroupCreated.class);
			verify(activityRepository).createActivity(eq(groupId), activity.capture());
			assertThat(activity.getValue().name()).isEqualTo("Trip");
			assertThat(activity.getValue().groupId()).isEqualTo(groupId);
			assertThat(activity.getValue().metadata().actorId()).isEqualTo(ACTOR_ID);
			assertThat(activity.getValue().metadata().createdAt()).isEqualTo(Instant.EPOCH);
			verifyNoInteractions(transactionRepository);
		}

		/** A code with no minor units is rejected before any repository work. */
		@Test
		void rejectsNonMonetaryCurrency() {
			assertThatThrownBy(() -> groupService.createGroup(ACTOR_ID, "Trip", Optional.empty(), "XXX", true))
					.isInstanceOf(UnsupportedCurrencyException.class);
			verifyNoInteractions(atomicExecutor);
		}
	}

	@Nested
	class UpdateGroup {
		/** Runs the transaction callback with a deterministic activity time. */
		@BeforeEach
		void setUp() {
			when(clock.instant()).thenReturn(Instant.EPOCH);
			when(atomicExecutor.executeAtomically(org.mockito.ArgumentMatchers.<Supplier<GroupOverview>>any())).thenAnswer(call -> {
				Supplier<GroupOverview> operation = call.getArgument(0);
				return operation.get();
			});
		}

		/** A rename records only the changed name and preserves the pending review count. */
		@Test
		void recordsRename() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(new GroupDetails(GROUP, REVISION, Instant.MIN)));
			when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(CREATOR));
			when(transactionRepository.countPendingReviews(GROUP_ID, ACTOR_ID)).thenReturn(2L);

			GroupOverview result = groupService.updateGroup(GROUP_ID, ACTOR_ID, Optional.of(" Travel "),
					Optional.empty(), Optional.of(true));

			assertThat(result.summary().pendingReviewCount()).isEqualTo(2L);
			verify(groupRepository).updateGroup(GROUP.toBuilder().name("Travel").build(), Instant.EPOCH, REVISION);
			ArgumentCaptor<Activity.GroupUpdated> activity = ArgumentCaptor.forClass(Activity.GroupUpdated.class);
			verify(activityRepository).createActivity(eq(GROUP_ID), activity.capture());
			assertThat(activity.getValue().changes()).isEqualTo(new Activity.GroupChanges(
					Optional.of(new Change<>(Optional.of("Trip"), Optional.of("Travel"))),
					Optional.empty(), Optional.empty()));
			assertThat(activity.getValue().metadata().actorId()).isEqualTo(ACTOR_ID);
			assertThat(activity.getValue().metadata().createdAt()).isEqualTo(Instant.EPOCH);
		}

		/** Repeating the same values preserves the revision and activity time. */
		@Test
		void skipsUnchangedValues() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(new GroupDetails(GROUP, REVISION, Instant.MIN)));
			when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(CREATOR));

			GroupOverview overview = groupService.updateGroup(GROUP_ID, ACTOR_ID, Optional.of(" Trip "),
					Optional.empty(), Optional.empty());

			assertThat(overview.summary().lastActivityAt()).isEqualTo(Instant.MIN);
			verify(groupRepository).getGroup(GROUP_ID);
			verifyNoMoreInteractions(groupRepository);
			verifyNoInteractions(activityRepository);
		}

		/** An account outside the group cannot edit it. */
		@Test
		void rejectsNonmember() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(new GroupDetails(GROUP, REVISION, Instant.EPOCH)));
			assertThatThrownBy(() -> groupService.updateGroup(GROUP_ID, OTHER_ID, Optional.of("Travel"),
					Optional.empty(), Optional.empty())).isInstanceOf(ForbiddenException.class);
			verifyNoInteractions(activityRepository, transactionRepository, userRepository);
		}

		/** Disabling simplification cannot restore payments through a former member. */
		@Test
		void rejectsRestoredPayments() {
			Group group = GROUP.toBuilder()
					.members(Maps.immutable.of(ACTOR_ID, MEMBER, OTHER_ID, MEMBER.toBuilder().active(false).build(), GUEST_ID, MEMBER))
					.balances(new Group.Balances(Maps.immutable.of(ACTOR_ID, -1L, OTHER_ID, 0L, GUEST_ID, 1L),
							Lists.immutable.of(new Group.Obligation(ACTOR_ID, OTHER_ID, 1L),
									new Group.Obligation(OTHER_ID, GUEST_ID, 1L))))
					.build();
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(new GroupDetails(group, REVISION, Instant.EPOCH)));

			assertThatThrownBy(() -> groupService.updateGroup(GROUP_ID, ACTOR_ID, Optional.empty(),
					Optional.empty(), Optional.of(false))).isInstanceOf(InactiveMemberObligationException.class);
			verifyNoInteractions(activityRepository);
		}
	}

	@Nested
	class UpdateGroupImage {
		private static final String NEW_KEY = "groups/new.jpg";
		private static final GroupDetails ORIGINAL = new GroupDetails(GROUP, REVISION, Instant.EPOCH);
		private static final GroupDetails REPLACED = new GroupDetails(TRIP, REVISION + 1, Instant.EPOCH);
		private final InputStream input = InputStream.nullInputStream();
		private final byte[] jpeg = new byte[4];

		/** Sets up a successful upload followed by an atomic repository operation. */
		private void prepareUpload() throws IOException {
			when(imageService.sanitizeJpeg(input)).thenReturn(jpeg);
			when(imageStorage.uploadJpegImage(ImageType.GROUP, jpeg)).thenReturn(NEW_KEY);
			when(clock.instant()).thenReturn(Instant.EPOCH);
			when(atomicExecutor.executeAtomically(org.mockito.ArgumentMatchers.<Supplier<Optional<String>>>any()))
					.thenAnswer(call -> {
						Supplier<Optional<String>> operation = call.getArgument(0);
						return operation.get();
					});
		}

		/** Replacement uses the latest revision and deletes the image actually superseded by the commit. */
		@Test
		void replacesCurrentImage() throws IOException {
			prepareUpload();
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(ORIGINAL)).thenReturn(Optional.of(REPLACED));

			groupService.updateGroupImage(GROUP_ID, ACTOR_ID, input);

			verify(groupRepository).updateGroup(TRIP.toBuilder().imageKey(Optional.of(NEW_KEY)).build(),
					Instant.EPOCH, REPLACED.revision());
			ArgumentCaptor<Activity.GroupImageUpdated> activity = ArgumentCaptor.forClass(Activity.GroupImageUpdated.class);
			verify(activityRepository).createActivity(eq(GROUP_ID), activity.capture());
			assertThat(activity.getValue().groupId()).isEqualTo(GROUP_ID);
			assertThat(activity.getValue().metadata().actorId()).isEqualTo(ACTOR_ID);
			assertThat(activity.getValue().metadata().createdAt()).isEqualTo(Instant.EPOCH);
			verify(imageStorage).deleteImage("photo");
		}

		/** Nonmembers cannot create storage objects. */
		@Test
		void deniesNonmembersBeforeUpload() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(ORIGINAL));
			assertThatThrownBy(() -> groupService.updateGroupImage(GROUP_ID, OTHER_ID, input))
					.isInstanceOf(ForbiddenException.class);
			verifyNoInteractions(imageService, imageStorage, atomicExecutor);
		}

		/** A group deleted during upload leaves no new object or activity behind. */
		@Test
		void discardsRejectedImage() throws IOException {
			prepareUpload();
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(ORIGINAL)).thenReturn(Optional.empty());
			assertThatThrownBy(() -> groupService.updateGroupImage(GROUP_ID, ACTOR_ID, input))
					.isInstanceOf(RecordNotFoundException.class);
			verify(imageStorage).deleteImage(NEW_KEY);
			verifyNoInteractions(activityRepository);
		}

		/** A rejected internal revision discards the upload without deleting the active image. */
		@Test
		void discardsImageOnStaleRevision() throws IOException {
			prepareUpload();
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(REPLACED));
			Group updated = TRIP.toBuilder().imageKey(Optional.of(NEW_KEY)).build();
			doThrow(new StaleRevisionException("Changed")).when(groupRepository)
					.updateGroup(updated, Instant.EPOCH, REPLACED.revision());

			assertThatThrownBy(() -> groupService.updateGroupImage(GROUP_ID, ACTOR_ID, input))
					.isInstanceOf(WriteFailureException.class).hasCauseInstanceOf(StaleRevisionException.class);
			verify(imageStorage).uploadJpegImage(ImageType.GROUP, jpeg);
			verify(imageStorage).deleteImage(NEW_KEY);
			verifyNoMoreInteractions(imageStorage);
			verifyNoInteractions(activityRepository);
		}

		/** An uncertain database commit may reference either image. */
		@Test
		void retainsImagesWhenCommitIsUncertain() throws IOException {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(REPLACED));
			when(imageService.sanitizeJpeg(input)).thenReturn(jpeg);
			when(imageStorage.uploadJpegImage(ImageType.GROUP, jpeg)).thenReturn(NEW_KEY);
			when(clock.instant()).thenReturn(Instant.EPOCH);
			when(atomicExecutor.executeAtomically(org.mockito.ArgumentMatchers.<Supplier<Optional<String>>>any()))
					.thenThrow(new WriteFailureException("Timeout", new IOException()));

			assertThatThrownBy(() -> groupService.updateGroupImage(GROUP_ID, ACTOR_ID, input))
					.isInstanceOf(WriteFailureException.class);
			verify(imageStorage).uploadJpegImage(ImageType.GROUP, jpeg);
			verifyNoMoreInteractions(imageStorage);
		}
	}

	@Nested
	class DeleteGroupImage {
		private static final GroupDetails WITH_IMAGE = new GroupDetails(TRIP, REVISION, Instant.EPOCH);
		private static final GroupDetails WITHOUT_IMAGE = new GroupDetails(GROUP, REVISION, Instant.EPOCH);
		private static final Group EXPECTED_GROUP = TRIP.toBuilder().imageKey(Optional.empty()).build();

		/** Storage cleanup must wait for the transaction callback to finish. */
		@BeforeEach
		void setUp() {
			when(clock.instant()).thenReturn(Instant.EPOCH);
			when(atomicExecutor.executeAtomically(org.mockito.ArgumentMatchers.<Supplier<Optional<String>>>any()))
					.thenAnswer(call -> {
						Supplier<Optional<String>> operation = call.getArgument(0);
						Optional<String> previous = operation.get();
						verifyNoInteractions(imageStorage);
						return previous;
					});
		}

		/** Removal saves the cleared key and activity before deleting the previous image. */
		@Test
		void removesExistingImage() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(WITH_IMAGE));

			groupService.deleteGroupImage(GROUP_ID, ACTOR_ID);

			verify(groupRepository).updateGroup(EXPECTED_GROUP, Instant.EPOCH, REVISION);
			ArgumentCaptor<Activity.GroupImageRemoved> activity = ArgumentCaptor.forClass(Activity.GroupImageRemoved.class);
			verify(activityRepository).createActivity(eq(GROUP_ID), activity.capture());
			assertThat(activity.getValue().groupId()).isEqualTo(GROUP_ID);
			assertThat(activity.getValue().metadata().actorId()).isEqualTo(ACTOR_ID);
			assertThat(activity.getValue().metadata().createdAt()).isEqualTo(Instant.EPOCH);
			verify(imageStorage).deleteImage("photo");
		}

		/** Repeated removal leaves the revision and activity history unchanged. */
		@Test
		void skipsMissingImage() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(WITHOUT_IMAGE));

			groupService.deleteGroupImage(GROUP_ID, ACTOR_ID);

			verify(groupRepository).getGroup(GROUP_ID);
			verifyNoMoreInteractions(groupRepository);
			verifyNoInteractions(activityRepository, imageStorage);
		}

		/** Membership is required even when the group has no image. */
		@Test
		void rejectsNonmember() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(WITHOUT_IMAGE));

			assertThatThrownBy(() -> groupService.deleteGroupImage(GROUP_ID, OTHER_ID))
					.isInstanceOf(ForbiddenException.class);
			verifyNoInteractions(activityRepository, imageStorage);
		}

		/** A failed database write leaves the stored object available. */
		@Test
		void retainsImageOnWriteFailure() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(WITH_IMAGE));
			doThrow(new WriteFailureException("Timeout", new IOException())).when(groupRepository)
					.updateGroup(EXPECTED_GROUP, Instant.EPOCH, REVISION);

			assertThatThrownBy(() -> groupService.deleteGroupImage(GROUP_ID, ACTOR_ID))
					.isInstanceOf(WriteFailureException.class);
			verifyNoInteractions(imageStorage);
		}

		/** A cleanup failure does not turn a committed removal into a failed request. */
		@Test
		void toleratesCleanupFailure() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(WITH_IMAGE));
			doThrow(new WriteFailureException("Unavailable", new IOException())).when(imageStorage).deleteImage("photo");

			groupService.deleteGroupImage(GROUP_ID, ACTOR_ID);

			verify(imageStorage).deleteImage("photo");
		}
	}

	@Nested
	class CreatePlaceholder {
		private static final GroupDetails DETAILS = new GroupDetails(GROUP, REVISION, Instant.EPOCH);

		/** Runs the repository operation with a fixed timestamp. */
		@BeforeEach
		void setUp() {
			when(clock.instant()).thenReturn(Instant.EPOCH);
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(DETAILS));
			doAnswer(call -> {
				Runnable operation = call.getArgument(0);
				operation.run();
				return null;
			}).when(atomicExecutor).executeAtomically(org.mockito.ArgumentMatchers.any(Runnable.class));
		}

		/** The response, group and activity share the same generated participant ID. */
		@Test
		void addsParticipantWithActivity() {
			GroupSummaryItem.MemberSummary result = groupService.createPlaceholder(GROUP_ID, ACTOR_ID, "Sam");

			assertThat(result.placeholder()).isTrue();
			assertThat(result.active()).isTrue();
			assertThat(result.image()).isEmpty();
			assertThat(result.name()).isEqualTo("Sam");
			verify(groupRepository).updateGroup(GROUP.addPlaceholder(result.participantId(), "Sam"), Instant.EPOCH, REVISION);
			ArgumentCaptor<Activity.ParticipantAdded> activity = ArgumentCaptor.forClass(Activity.ParticipantAdded.class);
			verify(activityRepository).createActivity(eq(GROUP_ID), activity.capture());
			assertThat(activity.getValue().participantId()).isEqualTo(result.participantId());
			assertThat(activity.getValue().name()).isEqualTo("Sam");
			assertThat(activity.getValue().metadata().actorId()).isEqualTo(ACTOR_ID);
			assertThat(activity.getValue().metadata().createdAt()).isEqualTo(Instant.EPOCH);
		}

		/** A nonmember cannot add a participant or write activity. */
		@Test
		void rejectsNonmember() {
			assertThatThrownBy(() -> groupService.createPlaceholder(GROUP_ID, OTHER_ID, "Sam"))
					.isInstanceOf(ForbiddenException.class);
			verify(groupRepository).getGroup(GROUP_ID);
			verifyNoMoreInteractions(groupRepository);
			verifyNoInteractions(activityRepository);
		}
	}

	@Nested
	class RenamePlaceholder {
		private static final Group WITH_GUEST = GROUP.addPlaceholder(GUEST_ID, "Guest");
		private static final GroupDetails DETAILS = new GroupDetails(WITH_GUEST, REVISION, Instant.EPOCH);
		private static final Group EXPECTED_GROUP = GROUP.addPlaceholder(GUEST_ID, "Sam");

		/** Runs the atomic callback with a fixed activity time. */
		@BeforeEach
		void setUp() {
			when(clock.instant()).thenReturn(Instant.EPOCH);
			doAnswer(call -> {
				Runnable operation = call.getArgument(0);
				operation.run();
				return null;
			}).when(atomicExecutor).executeAtomically(org.mockito.ArgumentMatchers.any(Runnable.class));
		}

		/** The group and its history record the rename under the original participant ID. */
		@Test
		void recordsNameChange() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(DETAILS));

			GroupSummaryItem.MemberSummary result = groupService.renamePlaceholder(GROUP_ID, GUEST_ID, ACTOR_ID, "Sam");

			assertThat(result.participantId()).isEqualTo(GUEST_ID);
			assertThat(result.name()).isEqualTo("Sam");
			verify(groupRepository).updateGroup(EXPECTED_GROUP, Instant.EPOCH, REVISION);
			ArgumentCaptor<Activity.ParticipantRenamed> activity = ArgumentCaptor.forClass(Activity.ParticipantRenamed.class);
			verify(activityRepository).createActivity(eq(GROUP_ID), activity.capture());
			assertThat(activity.getValue().participantId()).isEqualTo(GUEST_ID);
			assertThat(activity.getValue().name()).isEqualTo(new Change<>(Optional.of("Guest"), Optional.of("Sam")));
			assertThat(activity.getValue().metadata().actorId()).isEqualTo(ACTOR_ID);
			assertThat(activity.getValue().metadata().createdAt()).isEqualTo(Instant.EPOCH);
		}

		/** Repeating a name returns the participant without advancing the revision or history. */
		@Test
		void skipsUnchangedName() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(DETAILS));

			GroupSummaryItem.MemberSummary result = groupService.renamePlaceholder(GROUP_ID, GUEST_ID, ACTOR_ID, "Guest");

			assertThat(result.name()).isEqualTo("Guest");
			verify(groupRepository).getGroup(GROUP_ID);
			verifyNoMoreInteractions(groupRepository);
			verifyNoInteractions(activityRepository);
		}

		/** Group membership is checked before looking up the target. */
		@Test
		void rejectsNonmember() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(DETAILS));
			assertThatThrownBy(() -> groupService.renamePlaceholder(GROUP_ID, ACTOR_ID, OTHER_ID, "Sam"))
					.isInstanceOf(ForbiddenException.class);
			verifyNoInteractions(activityRepository);
		}

		/** Linked participants keep their profile names. */
		@Test
		void rejectsLinkedAccount() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(DETAILS));
			assertThatThrownBy(() -> groupService.renamePlaceholder(GROUP_ID, ACTOR_ID, ACTOR_ID, "Sam"))
					.isInstanceOf(NotPlaceholderException.class);
			verifyNoInteractions(activityRepository);
		}

		/** A removed placeholder keeps its historical display name. */
		@Test
		void rejectsRemovedPlaceholder() {
			Group.Member removed = WITH_GUEST.members().get(GUEST_ID).toBuilder().active(false).build();
			Group group = WITH_GUEST.toBuilder()
					.members(WITH_GUEST.members().newWithKeyValue(GUEST_ID, removed))
					.build();
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(new GroupDetails(group, REVISION, Instant.EPOCH)));
			assertThatThrownBy(() -> groupService.renamePlaceholder(GROUP_ID, GUEST_ID, ACTOR_ID, "Sam"))
					.isInstanceOf(RecordNotFoundException.class);
			verifyNoInteractions(activityRepository);
		}
	}

	@Nested
	class RemovePlaceholder {
		private static final Group WITH_GUEST = GROUP.addPlaceholder(GUEST_ID, "Guest");
		private static final GroupDetails DETAILS = new GroupDetails(WITH_GUEST, REVISION, Instant.EPOCH);
		private static final Group.Member REMOVED = WITH_GUEST.members().get(GUEST_ID).toBuilder().active(false).build();
		private static final Group EXPECTED_GROUP = WITH_GUEST.toBuilder()
				.members(WITH_GUEST.members().newWithKeyValue(GUEST_ID, REMOVED))
				.build();

		/** Runs the atomic callback at a known activity time. */
		@BeforeEach
		void setUp() {
			when(clock.instant()).thenReturn(Instant.EPOCH);
			doAnswer(call -> {
				Runnable operation = call.getArgument(0);
				operation.run();
				return null;
			}).when(atomicExecutor).executeAtomically(org.mockito.ArgumentMatchers.any(Runnable.class));
		}

		/** The inactive membership and removal activity retain the original ID and name. */
		@Test
		void retainsHistoricalIdentity() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(DETAILS));

			groupService.removePlaceholder(GROUP_ID, GUEST_ID, ACTOR_ID);

			verify(groupRepository).updateGroup(EXPECTED_GROUP, Instant.EPOCH, REVISION);
			ArgumentCaptor<Activity.ParticipantRemoved> activity = ArgumentCaptor.forClass(Activity.ParticipantRemoved.class);
			verify(activityRepository).createActivity(eq(GROUP_ID), activity.capture());
			assertThat(activity.getValue().participantId()).isEqualTo(GUEST_ID);
			assertThat(activity.getValue().name()).isEqualTo("Guest");
			assertThat(activity.getValue().metadata().actorId()).isEqualTo(ACTOR_ID);
			assertThat(activity.getValue().metadata().createdAt()).isEqualTo(Instant.EPOCH);
		}

		/** An outstanding payment prevents both the membership write and the activity entry. */
		@Test
		void rejectsOutstandingPayments() {
			Group unsettled = WITH_GUEST.toBuilder()
					.balances(new Group.Balances(Maps.immutable.of(ACTOR_ID, -42L, GUEST_ID, 42L),
							Lists.immutable.of(new Group.Obligation(ACTOR_ID, GUEST_ID, 42L))))
					.build();
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(new GroupDetails(unsettled, REVISION, Instant.EPOCH)));

			assertThatThrownBy(() -> groupService.removePlaceholder(GROUP_ID, GUEST_ID, ACTOR_ID))
					.isInstanceOf(OutstandingPaymentsException.class);
			verify(groupRepository).getGroup(GROUP_ID);
			verifyNoMoreInteractions(groupRepository);
			verifyNoInteractions(activityRepository);
		}

		/** Only active account members can remove a placeholder. */
		@Test
		void rejectsNonmember() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(DETAILS));
			assertThatThrownBy(() -> groupService.removePlaceholder(GROUP_ID, GUEST_ID, OTHER_ID))
					.isInstanceOf(ForbiddenException.class);
			verifyNoInteractions(activityRepository);
		}

		/** Repeating removal cannot produce duplicate activity. */
		@Test
		void rejectsRemovedPlaceholder() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(new GroupDetails(EXPECTED_GROUP, REVISION, Instant.EPOCH)));
			assertThatThrownBy(() -> groupService.removePlaceholder(GROUP_ID, GUEST_ID, ACTOR_ID))
					.isInstanceOf(RecordNotFoundException.class);
			verifyNoInteractions(activityRepository);
		}
	}
}
