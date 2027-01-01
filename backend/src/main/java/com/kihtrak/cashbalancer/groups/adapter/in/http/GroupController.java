package com.kihtrak.cashbalancer.groups.adapter.in.http;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import com.kihtrak.cashbalancer.generated.api.GroupsApi;
import com.kihtrak.cashbalancer.generated.model.ActivityPage;
import com.kihtrak.cashbalancer.generated.model.Error;
import com.kihtrak.cashbalancer.generated.model.Group;
import com.kihtrak.cashbalancer.generated.model.GroupCreate;
import com.kihtrak.cashbalancer.generated.model.GroupSummary;
import com.kihtrak.cashbalancer.generated.model.GroupUpdate;
import com.kihtrak.cashbalancer.generated.model.Invitation;
import com.kihtrak.cashbalancer.generated.model.InvitationRequest;
import com.kihtrak.cashbalancer.generated.model.Participant;
import com.kihtrak.cashbalancer.generated.model.PlaceholderCreate;
import com.kihtrak.cashbalancer.generated.model.RenamePlaceholder;
import com.kihtrak.cashbalancer.groups.application.GroupOverview;
import com.kihtrak.cashbalancer.groups.application.GroupService;
import com.kihtrak.cashbalancer.groups.application.GroupSummaryItem.MemberSummary;
import com.kihtrak.cashbalancer.groups.application.InactiveMemberObligationException;
import com.kihtrak.cashbalancer.groups.application.NotPlaceholderException;
import com.kihtrak.cashbalancer.groups.application.OutstandingPaymentsException;
import com.kihtrak.cashbalancer.groups.application.UnsupportedCurrencyException;
import com.kihtrak.cashbalancer.shared.application.exception.ForbiddenException;
import com.kihtrak.cashbalancer.shared.application.exception.PersistenceException;
import com.kihtrak.cashbalancer.shared.application.exception.RecordNotFoundException;
import com.kihtrak.cashbalancer.shared.application.exception.StaleRevisionException;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.jackson.JacksonMixin;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@RestController
class GroupController implements GroupsApi {

	private final HttpServletRequest httpServletRequest;
	private final GroupService groupService;
	private final MemberSummaryToParticipantConverter memberSummaryToParticipantConverter;
	private final GroupSummaryItemToGroupSummaryConverter groupSummaryItemToGroupSummaryConverter;
	private final GroupOverviewToGroupConverter groupOverviewToGroupConverter;

	GroupController(HttpServletRequest httpServletRequest, GroupService groupService,
			MemberSummaryToParticipantConverter memberSummaryToParticipantConverter,
			GroupOverviewToGroupConverter groupOverviewToGroupConverter,
			GroupSummaryItemToGroupSummaryConverter groupSummaryItemToGroupSummaryConverter) {
		this.httpServletRequest = httpServletRequest;
		this.groupService = groupService;
		this.memberSummaryToParticipantConverter = memberSummaryToParticipantConverter;
		this.groupOverviewToGroupConverter = groupOverviewToGroupConverter;
		this.groupSummaryItemToGroupSummaryConverter = groupSummaryItemToGroupSummaryConverter;
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<List<GroupSummary>> listGroups(Boolean archived, UUID userId) {
		List<GroupSummary> groups = groupService.listGroups(userId, archived).stream()
				.map(groupSummaryItemToGroupSummaryConverter::convert).toList();
		return ResponseEntity.ok(groups);
	}

	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	private ResponseEntity<Error> invalidParameter(MethodArgumentTypeMismatchException failure) {
		return ResponseEntity.badRequest().body(new Error("INVALID_REQUEST", "Invalid value for " + failure.getName()));
	}

	@ExceptionHandler(ForbiddenException.class)
	private ResponseEntity<Error> forbidden() {
		return ResponseEntity.status(403).body(new Error("FORBIDDEN", "Active group membership required"));
	}

	@ExceptionHandler(RecordNotFoundException.class)
	private ResponseEntity<Error> groupResourceNotFound() {
		return ResponseEntity.status(404).body(new Error("NOT_FOUND", "Group or participant not found"));
	}

	@ExceptionHandler(OutstandingPaymentsException.class)
	private ResponseEntity<Error> outstandingPayments() {
		return ResponseEntity.status(409).body(new Error("CONFLICT", "Participant has outstanding payments"));
	}

	@ExceptionHandler(NotPlaceholderException.class)
	private ResponseEntity<Error> notPlaceholder() {
		return ResponseEntity.status(409).body(new Error("CONFLICT", "Participant is linked to an account"));
	}

	@ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
			IllegalArgumentException.class})
	private ResponseEntity<Error> invalidGroup() {
		return ResponseEntity.badRequest().body(new Error("INVALID_REQUEST", "Invalid group details"));
	}

	@ExceptionHandler(UnsupportedCurrencyException.class)
	private ResponseEntity<Error> unsupportedCurrency() {
		return ResponseEntity.unprocessableContent().body(new Error("VALIDATION_ERROR", "Unsupported group currency"));
	}

	@ExceptionHandler(PersistenceException.class)
	private ResponseEntity<Error> persistenceFailed() {
		return ResponseEntity.internalServerError().body(new Error("INTERNAL_ERROR", "Group operation failed"));
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> archiveGroup(UUID groupId, UUID userId) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Group> createGroup(GroupCreate groupCreate, UUID userId) {
		boolean simplifyPayments = groupCreate.getSettings() == null || groupCreate.getSettings().getSimplifyPayments();
		GroupOverview overview = groupService.createGroup(userId, groupCreate.getName(),
				Optional.ofNullable(groupCreate.getDescription()), groupCreate.getCurrency(), simplifyPayments);
		return ResponseEntity.status(HttpStatus.CREATED).body(groupOverviewToGroupConverter.convert(overview));
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Participant> createPlaceholder(
			UUID groupId, PlaceholderCreate placeholderCreate, UUID userId) {
		MemberSummary member = groupService.createPlaceholder(groupId, userId, placeholderCreate.getName());
		return ResponseEntity.status(HttpStatus.CREATED).body(memberSummaryToParticipantConverter.convert(member));
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> deleteGroupImage(UUID groupId, UUID userId) {
		groupService.deleteGroupImage(groupId, userId);
		return ResponseEntity.noContent().build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Group> getGroup(UUID groupId, UUID userId) {
		GroupOverview overview = groupService.getGroup(groupId, userId);
		return ResponseEntity.ok(groupOverviewToGroupConverter.convert(overview));
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Invitation> issueInvitation(
			UUID groupId, UUID participantId, InvitationRequest invitationRequest, UUID userId) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> leaveGroup(UUID groupId, UUID userId) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<ActivityPage> listActivity(
			UUID groupId, Integer limit, String cursor, UUID userId) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> putGroupImage(UUID groupId, MultipartFile image, UUID userId) {
		try {
			if (httpServletRequest.getParts().size() != 1) {
				throw new IllegalArgumentException("Expected one image");
			}
			try (InputStream input = image.getInputStream()) {
				groupService.updateGroupImage(groupId, userId, input);
			}
			return ResponseEntity.noContent().build();
		} catch (IOException | ServletException failure) {
			throw new IllegalArgumentException("Cannot read upload", failure);
		}
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> removePlaceholder(UUID groupId, UUID participantId, UUID userId) {
		groupService.removePlaceholder(groupId, participantId, userId);
		return ResponseEntity.noContent().build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Participant> renamePlaceholder(
			UUID groupId, UUID participantId, RenamePlaceholder renamePlaceholder, UUID userId) {
		MemberSummary member = groupService.renamePlaceholder(groupId, participantId, userId, renamePlaceholder.getName());
		return ResponseEntity.ok(memberSummaryToParticipantConverter.convert(member));
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> revokeInvitation(UUID groupId, UUID participantId, UUID userId) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> unarchiveGroup(UUID groupId, UUID userId) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Group> updateGroup(UUID groupId, GroupUpdate groupUpdate, UUID userId) {
		Optional<String> name = Optional.ofNullable(groupUpdate.getName());
		Optional<String> description = Optional.ofNullable(groupUpdate.getDescription());
		Optional<Boolean> simplifyPayments = Optional.empty();
		if (groupUpdate.getSettings() != null) {
			simplifyPayments = Optional.ofNullable(groupUpdate.getSettings().getSimplifyPayments());
			if (simplifyPayments.isEmpty()) {
				throw new IllegalArgumentException("Settings must include simplifyPayments");
			}
		} else if (name.isEmpty() && description.isEmpty()) {
			throw new IllegalArgumentException("At least one group field is required");
		}
		GroupOverview updated = groupService.updateGroup(groupId, userId, name, description, simplifyPayments);
		return ResponseEntity.ok(groupOverviewToGroupConverter.convert(updated));
	}

	@ExceptionHandler(InactiveMemberObligationException.class)
	private ResponseEntity<Error> inactiveMemberObligation() {
		return ResponseEntity.status(HttpStatus.CONFLICT)
				.body(new Error("CONFLICT", "Payment settings would restore an inactive member's obligations"));
	}

	@ExceptionHandler(StaleRevisionException.class)
	private ResponseEntity<Error> staleRevision() {
		return ResponseEntity.status(HttpStatus.CONFLICT).body(new Error("CONFLICT", "Group changed during update"));
	}

	/** Explicit JSON null clears the description like blank text. An omitted field stays unset. */
	@JacksonMixin(GroupUpdate.class)
	interface GroupUpdateMixin {
		/**
		 * Maps an explicit null to the empty string before the generated setter runs.
		 *
		 * @param description replacement text or an empty string to clear it
		 */
		@JsonSetter(nulls = Nulls.AS_EMPTY)
		void setDescription(String description);
	}
}
