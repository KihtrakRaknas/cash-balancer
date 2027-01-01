package com.kihtrak.cashbalancer.groups.adapter.out.firebase;

import com.google.cloud.Timestamp;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;

import java.util.Map;
import java.util.UUID;

/**
 * A group document with its ID from the Firestore path.
 *
 * @param groupId Firestore document ID
 * @param group typed fields from the group document
 */
record GroupReadData(UUID groupId, GroupFields group) {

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
		public Map<String, Long> obligations;
		public Map<String, MemberFields> members;
	}

	@IgnoreExtraProperties
	static class MemberFields {
		public boolean active;
		public boolean archived;
		public boolean placeholder;
		public String name;
	}
}
