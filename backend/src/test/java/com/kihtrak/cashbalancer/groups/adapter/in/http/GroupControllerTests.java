package com.kihtrak.cashbalancer.groups.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.GroupSummary;
import com.kihtrak.cashbalancer.groups.application.GroupSummaryItem;
import com.kihtrak.cashbalancer.groups.application.GroupService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupControllerTests {

	private static final UUID USER_ID = UUID.randomUUID();

	@Mock
	private GroupService groupService;

	@Mock
	private GroupSummaryItemToGroupSummaryConverter groupSummaryItemToGroupSummaryConverter;

	@Mock
	private GroupSummaryItem groupSummaryItem;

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
}
