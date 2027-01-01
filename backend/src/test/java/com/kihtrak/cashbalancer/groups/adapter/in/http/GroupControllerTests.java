package com.kihtrak.cashbalancer.groups.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.Group;
import com.kihtrak.cashbalancer.generated.model.GroupCreate;
import com.kihtrak.cashbalancer.generated.model.GroupSummary;
import com.kihtrak.cashbalancer.generated.model.GroupUpdate;
import com.kihtrak.cashbalancer.generated.model.Participant;
import com.kihtrak.cashbalancer.generated.model.PlaceholderCreate;
import com.kihtrak.cashbalancer.generated.model.RenamePlaceholder;
import com.kihtrak.cashbalancer.groups.application.GroupOverview;
import com.kihtrak.cashbalancer.groups.application.GroupService;
import com.kihtrak.cashbalancer.groups.application.GroupSummaryItem;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockPart;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupControllerTests {

	private static final UUID GROUP_ID = UUID.randomUUID();
	private static final UUID USER_ID = UUID.randomUUID();
	private static final UUID PARTICIPANT_ID = UUID.randomUUID();

	@Mock
	private GroupService groupService;

	@Mock
	private GroupSummaryItemToGroupSummaryConverter groupSummaryItemToGroupSummaryConverter;

	@Mock
	private GroupSummaryItem groupSummaryItem;

	@Mock
	private GroupOverviewToGroupConverter groupOverviewToGroupConverter;

	@Mock
	private GroupOverview groupOverview;

	@Mock
	private HttpServletRequest httpServletRequest;

	@Mock
	private MultipartFile image;

	@Mock
	private MemberSummaryToParticipantConverter memberSummaryToParticipantConverter;

	@Mock
	private GroupSummaryItem.MemberSummary memberSummary;

	@InjectMocks
	private GroupController groupController;

	/** The archive filter applies to the authenticated account's groups. */
	@Test
	void returnsArchivedGroupsForAccount() {
		GroupSummary expected = new GroupSummary().name("Trip").archived(true);
		when(groupService.listGroups(USER_ID, true)).thenReturn(List.of(groupSummaryItem));
		when(groupSummaryItemToGroupSummaryConverter.convert(groupSummaryItem)).thenReturn(expected);

		ResponseEntity<List<GroupSummary>> response = groupController.listGroups(true, USER_ID);

		assertThat(response.getStatusCode().value()).isEqualTo(200);
		assertThat(response.getBody()).containsExactly(expected);
	}

	/** The requested group and authenticated account determine the returned details. */
	@Test
	void returnsGroupDetails() {
		Group expected = new Group().groupId(GROUP_ID);
		when(groupService.getGroup(GROUP_ID, USER_ID)).thenReturn(groupOverview);
		when(groupOverviewToGroupConverter.convert(groupOverview)).thenReturn(expected);

		ResponseEntity<Group> response = groupController.getGroup(GROUP_ID, USER_ID);

		assertThat(response.getStatusCode().value()).isEqualTo(200);
		assertThat(response.getBody()).isEqualTo(expected);
	}

	/** Omitting settings enables payment simplification and returns the created group. */
	@Test
	void createsGroupWithDefaultSettings() {
		GroupCreate request = new GroupCreate().name("Trip").currency("USD");
		Group expected = new Group().groupId(GROUP_ID);
		when(groupService.createGroup(USER_ID, "Trip", Optional.empty(), "USD", true)).thenReturn(groupOverview);
		when(groupOverviewToGroupConverter.convert(groupOverview)).thenReturn(expected);

		ResponseEntity<Group> response = groupController.createGroup(request, USER_ID);

		assertThat(response.getStatusCode().value()).isEqualTo(201);
		assertThat(response.getBody()).isEqualTo(expected);
	}

	/** A name-only patch leaves both optional fields unchanged and returns the converted group. */
	@Test
	void updatesGroupName() {
		GroupUpdate patch = new GroupUpdate().name("Travel");
		Group expected = new Group().name("Travel");
		when(groupService.updateGroup(GROUP_ID, USER_ID, Optional.of("Travel"), Optional.empty(), Optional.empty()))
				.thenReturn(groupOverview);
		when(groupOverviewToGroupConverter.convert(groupOverview)).thenReturn(expected);

		ResponseEntity<Group> response = groupController.updateGroup(GROUP_ID, patch, USER_ID);

		assertThat(response).isEqualTo(ResponseEntity.ok(expected));
	}

	/** The upload targets the authenticated member's group and returns an empty 204. */
	@Test
	void putGroupImageReturnsNoContent() throws Exception {
		InputStream input = InputStream.nullInputStream();
		when(httpServletRequest.getParts()).thenReturn(List.of(new MockPart("image", new byte[0])));
		when(image.getInputStream()).thenReturn(input);

		ResponseEntity<Void> response = groupController.putGroupImage(GROUP_ID, image, USER_ID);

		verify(groupService).updateGroupImage(GROUP_ID, USER_ID, input);
		assertThat(response.getStatusCode().value()).isEqualTo(204);
		assertThat(response.getBody()).isNull();
	}

	/** Removal targets the authenticated member's group and returns an empty 204. */
	@Test
	void deleteGroupImageReturnsNoContent() {
		ResponseEntity<Void> response = groupController.deleteGroupImage(GROUP_ID, USER_ID);

		verify(groupService).deleteGroupImage(GROUP_ID, USER_ID);
		assertThat(response.getStatusCode().value()).isEqualTo(204);
		assertThat(response.getBody()).isNull();
	}

	/** The response contains the converted participant and status 201. */
	@Test
	void createsPlaceholder() {
		Participant expected = new Participant(UUID.randomUUID(), "Sam", true, true);
		when(groupService.createPlaceholder(GROUP_ID, USER_ID, "Sam")).thenReturn(memberSummary);
		when(memberSummaryToParticipantConverter.convert(memberSummary)).thenReturn(expected);

		ResponseEntity<Participant> response = groupController.createPlaceholder(GROUP_ID, new PlaceholderCreate("Sam"), USER_ID);

		assertThat(response.getStatusCode().value()).isEqualTo(201);
		assertThat(response.getBody()).isEqualTo(expected);
	}

	/** The rename returns the converted participant with status 200. */
	@Test
	void renamesPlaceholder() {
		Participant expected = new Participant(PARTICIPANT_ID, "Sam", true, true);
		when(groupService.renamePlaceholder(GROUP_ID, PARTICIPANT_ID, USER_ID, "Sam")).thenReturn(memberSummary);
		when(memberSummaryToParticipantConverter.convert(memberSummary)).thenReturn(expected);

		ResponseEntity<Participant> response = groupController.renamePlaceholder(
				GROUP_ID, PARTICIPANT_ID, new RenamePlaceholder("Sam"), USER_ID);

		assertThat(response).isEqualTo(ResponseEntity.ok(expected));
	}

	/** Removing the requested participant returns an empty 204. */
	@Test
	void removesPlaceholder() {
		ResponseEntity<Void> response = groupController.removePlaceholder(GROUP_ID, PARTICIPANT_ID, USER_ID);

		verify(groupService).removePlaceholder(GROUP_ID, PARTICIPANT_ID, USER_ID);
		assertThat(response.getStatusCode().value()).isEqualTo(204);
		assertThat(response.getBody()).isNull();
	}
}
