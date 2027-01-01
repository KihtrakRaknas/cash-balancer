package com.kihtrak.cashbalancer.groups.adapter.in.http;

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
import com.kihtrak.cashbalancer.groups.application.UnsupportedCurrencyException;
import com.kihtrak.cashbalancer.shared.application.exception.ForbiddenException;
import com.kihtrak.cashbalancer.shared.application.exception.PersistenceException;
import com.kihtrak.cashbalancer.shared.application.exception.RecordNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@RestController
class GroupController implements GroupsApi {

	private final GroupService groupService;
	private final GroupSummaryItemToGroupSummaryConverter groupSummaryItemToGroupSummaryConverter;
	private final GroupOverviewToGroupConverter groupOverviewToGroupConverter;

	GroupController(GroupService groupService, GroupOverviewToGroupConverter groupOverviewToGroupConverter,
			GroupSummaryItemToGroupSummaryConverter groupSummaryItemToGroupSummaryConverter) {
		this.groupService = groupService;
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
	private ResponseEntity<Error> groupNotFound() {
		return ResponseEntity.status(404).body(new Error("NOT_FOUND", "Group not found"));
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
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> deleteGroupImage(UUID groupId, UUID userId) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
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
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> removePlaceholder(UUID groupId, UUID participantId, UUID userId) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Participant> renamePlaceholder(
			UUID groupId, UUID participantId, RenamePlaceholder renamePlaceholder, UUID userId) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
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
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}
}
