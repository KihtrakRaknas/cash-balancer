package com.kihtrak.cashbalancer.groups.adapter.out.firebase;

import com.google.cloud.Timestamp;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import com.kihtrak.cashbalancer.users.domain.UserProfile;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A stored group and the linked profiles needed to reconstruct its members.
 *
 * @param groupId Firestore document ID
 * @param group typed fields from the group document
 * @param profiles current and former linked accounts in this group, keyed by user ID
 */
record GroupReadData(UUID groupId, GroupFields group, Map<UUID, UserProfile> profiles) {

	/** Group fields decoded by Firestore. */
	@IgnoreExtraProperties
	static class GroupFields {
		public String name;
		public String description;
		public String currency;
		public boolean simplifyPayments;
		public long revision;
		public String imageKey;
		public Timestamp lastActivityAt;
		public Map<String, Long> balances;
		public List<ObligationFields> obligations;
		public Map<String, MemberFields> members;
	}

	@IgnoreExtraProperties
	static class MemberFields {
		public boolean active;
		public boolean archived;
		public boolean placeholder;
		public String name;
		public String imageKey;
	}

	static class ObligationFields {
		public String from;
		public String to;
		public long amountMinor;
	}
}
