package com.kihtrak.cashbalancer.groups.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.GroupSummary;
import com.kihtrak.cashbalancer.groups.application.GroupSummaryItem;
import com.kihtrak.cashbalancer.groups.application.GroupService;
import com.kihtrak.cashbalancer.users.application.AccountPrincipal;
import com.kihtrak.cashbalancer.users.domain.ExternalIdentity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupControllerTests {

	private static final UUID USER_ID = UUID.randomUUID();
	private static final AccountPrincipal ACCOUNT = new AccountPrincipal(
			new ExternalIdentity("issuer", "alice"), Optional.of(USER_ID), Optional.empty());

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

		ResponseEntity<List<GroupSummary>> response = groupController.listGroups(true, ACCOUNT);

		assertThat(response.getStatusCode().value()).isEqualTo(200);
		assertThat(response.getBody()).containsExactly(expected);
	}
}
