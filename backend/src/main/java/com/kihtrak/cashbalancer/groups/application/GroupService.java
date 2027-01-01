package com.kihtrak.cashbalancer.groups.application;

import com.kihtrak.cashbalancer.activity.application.port.out.ActivityRepository;
import com.kihtrak.cashbalancer.activity.domain.Activity;
import com.kihtrak.cashbalancer.activity.domain.ActivityMetadata;
import com.kihtrak.cashbalancer.activity.domain.Change;
import com.kihtrak.cashbalancer.groups.application.GroupSummaryItem.MemberSummary;
import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository.GroupDetails;
import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository;
import com.kihtrak.cashbalancer.groups.domain.Group;
import com.kihtrak.cashbalancer.shared.application.ImageDownload;
import com.kihtrak.cashbalancer.shared.application.ImageService;
import com.kihtrak.cashbalancer.shared.application.ImageType;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.ForbiddenException;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.RecordNotFoundException;
import com.kihtrak.cashbalancer.shared.application.exception.RegistrationRequiredException;
import com.kihtrak.cashbalancer.shared.application.exception.StaleRevisionException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.shared.application.port.out.AtomicExecutor;
import com.kihtrak.cashbalancer.shared.application.port.out.ImageStorage;
import com.kihtrak.cashbalancer.transactions.application.port.out.TransactionRepository;
import com.kihtrak.cashbalancer.users.application.port.out.UserRepository;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.eclipse.collections.api.factory.Maps;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.impl.factory.Lists;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Lists groups for a member and commits group changes with their activity entries. */
@Service
public class GroupService {

	private static final Logger LOGGER = LoggerFactory.getLogger(GroupService.class);

	private final ImageService imageService;
	private final AtomicExecutor atomicExecutor;
	private final GroupRepository groupRepository;
	private final ActivityRepository activityRepository;
	private final TransactionRepository transactionRepository;
	private final ImageStorage imageStorage;
	private final UserRepository userRepository;
	private final Clock clock;

	public GroupService(AtomicExecutor atomicExecutor, GroupRepository groupRepository,
			ActivityRepository activityRepository, TransactionRepository transactionRepository,
			ImageStorage imageStorage, ImageService imageService, UserRepository userRepository, Clock clock) {
		this.imageService = imageService;
		this.atomicExecutor = atomicExecutor;
		this.groupRepository = groupRepository;
		this.activityRepository = activityRepository;
		this.transactionRepository = transactionRepository;
		this.imageStorage = imageStorage;
		this.userRepository = userRepository;
		this.clock = clock;
	}

	/**
	 * Lists the user's groups, loading each linked profile and signing each image once per request.
	 *
	 * @param userId registered account requesting the list
	 * @param archived whether to return archived groups
	 * @return group list entries with personal balances, review counts and signed images
	 * @throws ReadFailureException if groups, profiles, reviews or image links cannot be loaded
	 */
	public List<GroupSummaryItem> listGroups(UUID userId, boolean archived) {
		List<GroupDetails> groups = groupRepository.listGroupsForUser(userId, archived);
		Map<UUID, UserProfile> profiles = loadGroupMemberProfiles(groups);
		Map<String, ImageDownload> downloads = new HashMap<>();
		List<GroupSummaryItem> result = new ArrayList<>();
		for (GroupDetails details : groups) {
			long pendingReviewCount = transactionRepository.countPendingReviews(details.group().groupId(), userId);
			result.add(buildGroupSummary(details.group(), details.lastActivityAt(), userId,
					pendingReviewCount, profiles, downloads));
		}
		return List.copyOf(result);
	}

	/**
	 * Retrieves the group with payment suggestions and the requesting member's summary.
	 *
	 * @param groupId group to retrieve
	 * @param userId registered account requesting access
	 * @return the group details visible to the member
	 * @throws RecordNotFoundException if the group does not exist
	 * @throws ForbiddenException if the account is not an active member
	 * @throws ReadFailureException if the group, profiles, reviews or image links cannot be loaded
	 */
	public GroupOverview getGroup(UUID groupId, UUID userId) {
		GroupDetails details = getGroupForMemberOrThrow(groupId, userId);
		long pendingReviewCount = transactionRepository.countPendingReviews(groupId, userId);
		Map<UUID, UserProfile> profiles = loadGroupMemberProfiles(List.of(details));
		return buildGroupOverview(details.group(), details.lastActivityAt(), userId, pendingReviewCount, profiles);
	}

	/** New groups have no reviews, so creation can reuse this view without a transaction query. */
	private GroupOverview buildGroupOverview(Group group, Instant lastActivityAt, UUID userId,
			long pendingReviewCount, Map<UUID, UserProfile> profiles) {
		GroupSummaryItem summary = buildGroupSummary(group, lastActivityAt, userId, pendingReviewCount,
				profiles, new HashMap<>());
		return GroupOverview.builder()
				.summary(summary)
				.description(group.description())
				.simplifyPayments(group.simplifyPayments())
				.balances(group.balances().netMinor())
				.paymentObligations(group.paymentObligations())
				.build();
	}

	/** Authorizes membership before signing images or loading the member's pending review count. */
	private GroupDetails getGroupForMemberOrThrow(UUID groupId, UUID userId) {
		GroupDetails details = groupRepository.getGroup(groupId)
				.orElseThrow(() -> new RecordNotFoundException("Group not found"));
		if (!details.group().isActiveMember(userId)) {
			throw new ForbiddenException("Active group membership required");
		}
		return details;
	}

	/** Loads each current or former linked account once across the requested groups. */
	private Map<UUID, UserProfile> loadGroupMemberProfiles(List<GroupDetails> groups) {
		Map<UUID, UserProfile> profiles = new HashMap<>();
		for (GroupDetails details : groups) {
			details.group().members().forEachKeyValue((id, member) -> {
				if (!member.isPlaceholder() && !profiles.containsKey(id)) {
					UserProfile profile = userRepository.findById(id)
							.orElseThrow(() -> new ReadFailureException("Missing group member profile " + id));
					profiles.put(id, profile);
				}
			});
		}
		return profiles;
	}

	/** Builds the fields shared by the group list and the individual group view. */
	private GroupSummaryItem buildGroupSummary(Group group, Instant lastActivityAt, UUID userId,
			long pendingReviewCount, Map<UUID, UserProfile> profiles, Map<String, ImageDownload> downloads) {
		MutableList<MemberSummary> members = Lists.mutable.empty();
		group.members().forEachKeyValue((id, member) -> {
			String name;
			Optional<String> imageKey;
			if (member.placeholderName().isPresent()) {
				name = member.placeholderName().get();
				imageKey = Optional.empty();
			} else {
				UserProfile profile = profiles.get(id);
				name = profile.name();
				imageKey = profile.imageKey();
			}
			MemberSummary memberSummary = MemberSummary.builder()
					.participantId(id)
					.name(name)
					.placeholder(member.isPlaceholder())
					.active(member.active())
					.image(getImageDownload(imageKey, downloads))
					.build();
			members.add(memberSummary);
		});

		long myBalanceMinor = group.balances().netMinor().getOrDefault(userId, 0L);
		return GroupSummaryItem.builder()
				.groupId(group.groupId())
				.name(group.name())
				.archived(group.members().get(userId).archived())
				.currency(group.currency())
				.members(members.toImmutable())
				.myBalanceMinor(myBalanceMinor)
				.pendingReviewCount(pendingReviewCount)
				.lastActivityAt(lastActivityAt)
				.image(getImageDownload(group.imageKey(), downloads))
				.build();
	}

	/** Reuses the signed link when an image appears in more than one group. */
	private Optional<ImageDownload> getImageDownload(Optional<String> imageKey, Map<String, ImageDownload> downloads) {
		return imageKey.map(key -> downloads.computeIfAbsent(key, imageStorage::generateDownloadUrl));
	}

	/**
	 * Creates a group and its first activity in the same commit.
	 *
	 * @param userId creator's registered account ID
	 * @param name group name, trimmed before storage
	 * @param description optional description, omitted when blank
	 * @param currencyCode three-letter ISO 4217 currency code
	 * @param simplifyPayments whether payments can offset debts across participants
	 * @return the new group with the creator as its only member
	 * @throws UnsupportedCurrencyException if the currency is unsupported
	 * @throws RegistrationRequiredException if the account no longer exists
	 * @throws DuplicateRecordException if a generated ID already exists
	 * @throws ReadFailureException if the profile or its image cannot be loaded
	 * @throws WriteFailureException if the commit cannot be confirmed
	 */
	public GroupOverview createGroup(UUID userId, String name, Optional<String> description,
			String currencyCode, boolean simplifyPayments) {
		Currency currency = supportedCurrency(currencyCode);
		UUID groupId = UUID.randomUUID();
		// Firestore stores microseconds. Reuse the IDs and timestamp across transaction retries.
		Instant createdAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
		ActivityMetadata metadata = new ActivityMetadata(UUID.randomUUID(), userId, createdAt);
		String groupName = name.strip();
		Activity.GroupCreated activity = new Activity.GroupCreated(metadata, groupId, groupName);

		return atomicExecutor.executeAtomically(() -> {
			UserProfile creator = userRepository.findById(userId).orElseThrow(RegistrationRequiredException::new);
			Group.Member member = Group.Member.builder()
					.active(true)
					.placeholderName(Optional.empty())
					.build();
			Group group = Group.builder()
					.groupId(groupId)
					.name(groupName)
					.description(description.map(String::strip).filter(value -> !value.isEmpty()))
					.currency(currency)
					.simplifyPayments(simplifyPayments)
					.imageKey(Optional.empty())
					.members(Maps.immutable.of(userId, member))
					.balances(new Group.Balances(Maps.immutable.of(userId, 0L), Lists.immutable.empty()))
					.build();
			GroupOverview overview = buildGroupOverview(group, createdAt, userId, 0L, Map.of(userId, creator));
			groupRepository.createGroup(group, createdAt);
			activityRepository.createActivity(groupId, activity);
			return overview;
		});
	}

	/**
	 * Creates a named placeholder for immediate use in transactions without sending an invitation.
	 *
	 * @param groupId group receiving the placeholder
	 * @param userId active member adding the participant
	 * @param name placeholder display name
	 * @return the active participant with its generated ID
	 * @throws RecordNotFoundException if the group does not exist
	 * @throws ForbiddenException if the account is not an active member
	 * @throws ReadFailureException if the group cannot be read
	 * @throws WriteFailureException if the group and activity cannot be committed
	 */
	public MemberSummary createPlaceholder(UUID groupId, UUID userId, String name) {
		UUID participantId = UUID.randomUUID();
		Instant createdAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
		ActivityMetadata metadata = new ActivityMetadata(UUID.randomUUID(), userId, createdAt);
		Activity.ParticipantAdded activity = new Activity.ParticipantAdded(metadata, participantId, name);
		try {
			atomicExecutor.executeAtomically(() -> {
				GroupDetails details = getGroupForMemberOrThrow(groupId, userId);
				Group updated = details.group().addPlaceholder(participantId, name);
				groupRepository.updateGroup(updated, createdAt, details.revision());
				activityRepository.createActivity(groupId, activity);
			});
		} catch (StaleRevisionException failure) {
			throw new WriteFailureException("Group changed during placeholder creation", failure);
		}
		return buildPlaceholderSummary(participantId, name);
	}

	/**
	 * Renames an active placeholder and records the previous and replacement names together.
	 * A repeated name leaves the revision and history unchanged.
	 *
	 * @param groupId group containing the placeholder
	 * @param participantId placeholder to rename
	 * @param userId active account requesting the rename
	 * @param name replacement display name
	 * @return the active placeholder with its current display name
	 * @throws RecordNotFoundException if the group or active participant does not exist
	 * @throws ForbiddenException if the requester is not an active member
	 * @throws NotPlaceholderException if the participant is linked to an account
	 * @throws ReadFailureException if the group cannot be read
	 * @throws WriteFailureException if the group and activity cannot be committed
	 */
	public MemberSummary renamePlaceholder(UUID groupId, UUID participantId, UUID userId, String name) {
		Instant renamedAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
		ActivityMetadata metadata = new ActivityMetadata(UUID.randomUUID(), userId, renamedAt);
		Optional<String> newName = Optional.of(name);
		try {
			atomicExecutor.executeAtomically(() -> {
				GroupDetails details = getGroupForMemberOrThrow(groupId, userId);
				Group group = details.group();
				Group.Member placeholder = getActivePlaceholderOrThrow(group, participantId);
				if (placeholder.placeholderName().equals(newName)) {
					return;
				}
				Group.Member renamed = placeholder.toBuilder().placeholderName(newName).build();
				Group updated = group.toBuilder()
						.members(group.members().newWithKeyValue(participantId, renamed))
						.build();
				Change<String> nameChange = new Change<>(placeholder.placeholderName(), newName);
				groupRepository.updateGroup(updated, renamedAt, details.revision());
				activityRepository.createActivity(groupId, new Activity.ParticipantRenamed(metadata, participantId, nameChange));
			});
		} catch (StaleRevisionException failure) {
			throw new WriteFailureException("Group changed during placeholder rename", failure);
		}
		return buildPlaceholderSummary(participantId, name);
	}

	/**
	 * Ends a placeholder's membership while retaining its ID and display name for history.
	 * The membership change and removal activity commit together.
	 *
	 * @param groupId group containing the placeholder
	 * @param participantId placeholder to remove
	 * @param userId active account requesting removal
	 * @throws RecordNotFoundException if the group or active participant does not exist
	 * @throws ForbiddenException if the requester is not an active member
	 * @throws NotPlaceholderException if the participant is linked to an account
	 * @throws OutstandingPaymentsException if the placeholder must send or receive a payment
	 * @throws ReadFailureException if the group cannot be read
	 * @throws WriteFailureException if the group and activity cannot be committed
	 */
	public void removePlaceholder(UUID groupId, UUID participantId, UUID userId) {
		Instant removedAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
		ActivityMetadata metadata = new ActivityMetadata(UUID.randomUUID(), userId, removedAt);
		try {
			atomicExecutor.executeAtomically(() -> {
				GroupDetails details = getGroupForMemberOrThrow(groupId, userId);
				Group group = details.group();
				Group.Member placeholder = getActivePlaceholderOrThrow(group, participantId);
				if (group.participantHasOutstandingPayments(participantId)) {
					throw new OutstandingPaymentsException();
				}

				Group.Member removed = placeholder.toBuilder().active(false).build();
				Group updated = group.toBuilder()
						.members(group.members().newWithKeyValue(participantId, removed))
						.build();
				Activity.ParticipantRemoved activity = new Activity.ParticipantRemoved(
						metadata, participantId, placeholder.placeholderName().get());
				groupRepository.updateGroup(updated, removedAt, details.revision());
				activityRepository.createActivity(groupId, activity);
			});
		} catch (StaleRevisionException failure) {
			throw new WriteFailureException("Group changed during placeholder removal", failure);
		}
	}

	/** Former participants are retained for history and cannot be edited as current members. */
	private Group.Member getActivePlaceholderOrThrow(Group group, UUID participantId) {
		Group.Member participant = group.members().get(participantId);
		if (participant == null || !participant.active()) {
			throw new RecordNotFoundException("Participant not found");
		}
		if (!participant.isPlaceholder()) {
			throw new NotPlaceholderException();
		}
		return participant;
	}

	/** Placeholder names belong to the group and have no linked profile image. */
	private MemberSummary buildPlaceholderSummary(UUID participantId, String name) {
		return MemberSummary.builder()
				.participantId(participantId)
				.name(name)
				.placeholder(true)
				.active(true)
				.image(Optional.empty())
				.build();
	}

	/**
	 * Replaces the group image and records the change in group history.
	 *
	 * @param groupId group whose image is changing
	 * @param userId active member making the change
	 * @param input JPEG stream owned by the caller
	 * @throws RecordNotFoundException if the group no longer exists
	 * @throws ForbiddenException if the account is not an active member
	 * @throws ImageService.InvalidImageException if the JPEG is invalid
	 * @throws ImageService.ImageTooLargeException if the upload exceeds the byte limit
	 * @throws IOException if the upload cannot be read
	 * @throws ReadFailureException if the group cannot be read
	 * @throws WriteFailureException if the upload or database commit cannot be confirmed
	 */
	public void updateGroupImage(UUID groupId, UUID userId, InputStream input) throws IOException {
		getGroupForMemberOrThrow(groupId, userId);
		byte[] jpeg = imageService.sanitizeJpeg(input);
		String key = imageStorage.uploadJpegImage(ImageType.GROUP, jpeg);
		changeGroupImage(groupId, userId, Optional.of(key));
	}

	/**
	 * Removes the group image and records its removal. An absent image leaves the group unchanged.
	 * Storage cleanup is best effort after the database commit.
	 *
	 * @param groupId group whose image should be removed
	 * @param userId active member requesting removal
	 * @throws RecordNotFoundException if the group does not exist
	 * @throws ForbiddenException if the account is not an active member
	 * @throws ReadFailureException if the group cannot be read
	 * @throws WriteFailureException if the commit cannot be confirmed
	 */
	public void deleteGroupImage(UUID groupId, UUID userId) {
		changeGroupImage(groupId, userId, Optional.empty());
	}

	/** Commits the image reference and its activity together before removing any superseded object. */
	private void changeGroupImage(UUID groupId, UUID userId, Optional<String> newKey) {
		Instant updatedAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
		ActivityMetadata metadata = new ActivityMetadata(UUID.randomUUID(), userId, updatedAt);
		Activity activity = newKey.isPresent()
				? new Activity.GroupImageUpdated(metadata, groupId)
				: new Activity.GroupImageRemoved(metadata, groupId);
		Optional<String> previous;
		try {
			previous = atomicExecutor.executeAtomically(() -> {
				// Membership and the previous image may have changed during the upload.
				GroupDetails details = getGroupForMemberOrThrow(groupId, userId);
				if (details.group().imageKey().equals(newKey)) {
					return Optional.empty();
				}
				Group updated = details.group().toBuilder().imageKey(newKey).build();
				groupRepository.updateGroup(updated, updatedAt, details.revision());
				activityRepository.createActivity(groupId, activity);
				return details.group().imageKey();
			});
		} catch (StaleRevisionException failure) {
			// This revision was read within the same transaction, never supplied by the client.
			newKey.ifPresent(this::deleteUnusedGroupImage);
			throw new WriteFailureException("Group image update lost its revision", failure);
		} catch (RecordNotFoundException | ForbiddenException | ReadFailureException | DuplicateRecordException failure) {
			// Only discard a new upload after a definite rejection. A timed-out commit may still reference it.
			newKey.ifPresent(this::deleteUnusedGroupImage);
			throw failure;
		}
		previous.ifPresent(this::deleteUnusedGroupImage);
	}

	/** Cleanup failure cannot undo a committed image change or obscure the original rejection. */
	private void deleteUnusedGroupImage(String key) {
		try {
			imageStorage.deleteImage(key);
		} catch (WriteFailureException failure) {
			LOGGER.warn("Failed to delete unused group image {}", key, failure);
		}
	}

	/** Excludes ISO special codes that have no monetary minor units, such as XXX. */
	private Currency supportedCurrency(String code) {
		Currency currency;
		try {
			currency = Currency.getInstance(code);
		} catch (IllegalArgumentException failure) {
			throw new UnsupportedCurrencyException(code);
		}
		if (currency.getDefaultFractionDigits() < 0) {
			throw new UnsupportedCurrencyException(code);
		}
		return currency;
	}

	/**
	 * Applies the supplied fields and records only effective changes in group history.
	 *
	 * @param groupId group to edit
	 * @param userId active account making the edit
	 * @param name replacement name, empty to preserve it
	 * @param description replacement text, blank to clear it or empty to preserve it
	 * @param simplifyPayments new payment setting, empty to preserve it
	 * @return the member's updated group overview
	 * @throws RecordNotFoundException if the group does not exist
	 * @throws ForbiddenException if the account is not an active member
	 * @throws InactiveMemberObligationException if the setting restores an inactive participant's debt or credit
	 * @throws StaleRevisionException if the stored group changed before the write
	 * @throws ReadFailureException if group or member data cannot be read
	 * @throws WriteFailureException if the commit cannot be confirmed
	 */
	public GroupOverview updateGroup(UUID groupId, UUID userId, Optional<String> name,
			Optional<String> description, Optional<Boolean> simplifyPayments) {
		Instant updatedAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
		ActivityMetadata metadata = new ActivityMetadata(UUID.randomUUID(), userId, updatedAt);
		return atomicExecutor.executeAtomically(() -> {
			GroupDetails details = getGroupForMemberOrThrow(groupId, userId);
			Group current = details.group();
			Group updated = current.toBuilder()
					.name(name.map(String::strip).orElse(current.name()))
					.description(description.map(String::strip).or(current::description).filter(value -> !value.isEmpty()))
					.simplifyPayments(simplifyPayments.orElse(current.simplifyPayments()))
					.build();
			if (current.simplifyPayments() != updated.simplifyPayments() && updated.hasInactivePaymentParticipant()) {
				throw new InactiveMemberObligationException();
			}

			boolean changed = !current.equals(updated);
			long pendingReviews = transactionRepository.countPendingReviews(groupId, userId);
			Map<UUID, UserProfile> profiles = loadGroupMemberProfiles(List.of(details));
			GroupOverview overview = buildGroupOverview(updated, changed ? updatedAt : details.lastActivityAt(),
					userId, pendingReviews, profiles);
			if (changed) {
				Activity.GroupChanges changes = new Activity.GroupChanges(
						change(Optional.of(current.name()), Optional.of(updated.name())),
						change(current.description(), updated.description()),
						change(Optional.of(current.simplifyPayments()), Optional.of(updated.simplifyPayments())));
				groupRepository.updateGroup(updated, updatedAt, details.revision());
				activityRepository.createActivity(groupId, new Activity.GroupUpdated(metadata, groupId, changes));
			}
			return overview;
		});
	}

	/** Omitted changes are distinct from clearing an optional field. */
	private <T> Optional<Change<T>> change(Optional<T> before, Optional<T> after) {
		if (before.equals(after)) {
			return Optional.empty();
		}
		return Optional.of(new Change<>(before, after));
	}
}
