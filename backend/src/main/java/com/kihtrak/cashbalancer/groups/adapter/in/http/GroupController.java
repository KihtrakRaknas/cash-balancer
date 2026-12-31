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
import com.kihtrak.cashbalancer.groups.application.GroupService;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.users.application.AccountPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
class GroupController implements GroupsApi {

	private final GroupService groupService;
	private final GroupSummaryItemToGroupSummaryConverter groupSummaryItemToGroupSummaryConverter;

	GroupController(GroupService groupService,
			GroupSummaryItemToGroupSummaryConverter groupSummaryItemToGroupSummaryConverter) {
		this.groupService = groupService;
		this.groupSummaryItemToGroupSummaryConverter = groupSummaryItemToGroupSummaryConverter;
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<List<GroupSummary>> listGroups(Boolean archived, AccountPrincipal principal) {
		UUID userId = principal.userId().orElseThrow(() ->
				new InsufficientAuthenticationException("A registered account is required"));
		List<GroupSummary> groups = groupService.listGroups(userId, archived).stream()
				.map(groupSummaryItemToGroupSummaryConverter::convert).toList();
		return ResponseEntity.ok(groups);
	}

	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	private ResponseEntity<Error> invalidParameter(MethodArgumentTypeMismatchException failure) {
		return ResponseEntity.badRequest().body(new Error("INVALID_REQUEST", "Invalid value for " + failure.getName()));
	}

	@ExceptionHandler(ReadFailureException.class)
	private ResponseEntity<Error> readFailed() {
		return ResponseEntity.internalServerError().body(new Error("INTERNAL_ERROR", "Could not list groups"));
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> archiveGroup(UUID groupId, AccountPrincipal principal) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Group> createGroup(GroupCreate groupCreate, AccountPrincipal principal) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Participant> createPlaceholder(
			UUID groupId, PlaceholderCreate placeholderCreate, AccountPrincipal principal) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> deleteGroupImage(UUID groupId, AccountPrincipal principal) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Group> getGroup(UUID groupId, AccountPrincipal principal) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Invitation> issueInvitation(
			UUID groupId, UUID participantId, InvitationRequest invitationRequest, AccountPrincipal principal) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> leaveGroup(UUID groupId, AccountPrincipal principal) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<ActivityPage> listActivity(
			UUID groupId, Integer limit, String cursor, AccountPrincipal principal) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> putGroupImage(UUID groupId, MultipartFile image, AccountPrincipal principal) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> removePlaceholder(UUID groupId, UUID participantId, AccountPrincipal principal) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Participant> renamePlaceholder(
			UUID groupId, UUID participantId, RenamePlaceholder renamePlaceholder, AccountPrincipal principal) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> revokeInvitation(UUID groupId, UUID participantId, AccountPrincipal principal) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> unarchiveGroup(UUID groupId, AccountPrincipal principal) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Group> updateGroup(UUID groupId, GroupUpdate groupUpdate, AccountPrincipal principal) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
	}
}
