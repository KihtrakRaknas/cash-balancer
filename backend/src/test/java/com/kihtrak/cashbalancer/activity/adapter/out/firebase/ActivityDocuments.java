package com.kihtrak.cashbalancer.activity.adapter.out.firebase;

import com.google.cloud.Timestamp;
import com.kihtrak.cashbalancer.activity.domain.Activity;
import com.kihtrak.cashbalancer.activity.domain.ActivityMetadata;
import com.kihtrak.cashbalancer.activity.domain.Change;
import com.kihtrak.cashbalancer.activity.domain.TransactionChanges;
import com.kihtrak.cashbalancer.transactions.domain.ItemizationMode.Adjustments;
import org.eclipse.collections.api.factory.Maps;
import org.eclipse.collections.api.factory.Sets;
import org.junit.jupiter.params.provider.Arguments;

import java.time.Instant;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/** Matching domain and document fixtures for both conversion directions. */
final class ActivityDocuments {

	static final UUID GROUP_ID = new UUID(1, 1);
	static final UUID ACTIVITY_ID = new UUID(2, 2);
	private static final UUID ACTOR_ID = new UUID(3, 3);
	private static final UUID TARGET = new UUID(4, 4);
	private static final Instant TIME = Instant.parse("2026-01-01T00:00:00.123456Z");
	private static final Timestamp STORED_TIME = Timestamp.ofTimeSecondsAndNanos(TIME.getEpochSecond(), TIME.getNano());
	private static final ActivityMetadata META = new ActivityMetadata(ACTIVITY_ID, ACTOR_ID, TIME);
	private static final Change<String> RENAME = new Change<>(Optional.of("A"), Optional.of("B"));

	/**
	 * Supplies each action with its exact stored fields.
	 * @return pairs of activities and documents
	 */
	static Stream<Arguments> documents() {
		return Stream.of(
				event(new Activity.GroupCreated(META, GROUP_ID, "A"), "groupCreated", "name", "A"),
				event(new Activity.GroupUpdated(META, GROUP_ID, new Activity.GroupChanges(
						Optional.of(RENAME), Optional.empty(), Optional.of(change(true)))),
						"groupUpdated", "changes", Map.of(
								"name", pair("A", "B"),
								"simplifyPayments", pair(null, true)
						)),
				event(new Activity.GroupImageUpdated(META, GROUP_ID), "groupImageUpdated"),
				event(new Activity.GroupImageRemoved(META, GROUP_ID), "groupImageRemoved"),
				event(new Activity.ParticipantAdded(META, TARGET, "A"), "participantAdded", "name", "A"),
				event(new Activity.ParticipantRenamed(META, TARGET, RENAME), "participantRenamed", "name", pair("A", "B")),
				event(new Activity.ParticipantRemoved(META, TARGET, "A"), "participantRemoved", "name", "A"),
				event(new Activity.ParticipantLeft(META, TARGET, "A"), "participantLeft", "name", "A"),
				event(new Activity.ParticipantReplaced(META, TARGET, ACTOR_ID), "participantReplaced",
						"replacementId", ACTOR_ID.toString()),
				event(new Activity.TransactionCreated(META, TARGET, 10), "transactionCreated", "totalMinor", 10L),
				event(new Activity.TransactionUpdated(META, TARGET, transactionChanges()), "transactionUpdated",
						"changes", storedChanges()),
				event(new Activity.TransactionDeleted(META, TARGET, 10), "transactionDeleted", "totalMinor", 10L),
				event(new Activity.TransactionReviewed(META, TARGET), "transactionReviewed"),
				event(new Activity.TransactionImageUpdated(META, TARGET), "transactionImageUpdated"),
				event(new Activity.TransactionImageRemoved(META, TARGET), "transactionImageRemoved"),
				event(new Activity.InvitationIssued(META, TARGET), "invitationIssued"),
				event(new Activity.InvitationRevoked(META, TARGET), "invitationRevoked"),
				event(new Activity.InvitationAccepted(META, TARGET), "invitationAccepted"),
				event(new Activity.InvitationRejected(META, TARGET), "invitationRejected"));
	}

	private static Arguments event(Activity activity, String action, Object... extra) {
		Map<String, Object> fields = new HashMap<>();
		fields.put("createdAt", STORED_TIME);
		fields.put("actorId", ACTOR_ID.toString());
		fields.put("action", action);
		for (String target : List.of("participant", "transaction", "invitation")) {
			if (action.startsWith(target)) {
				fields.put(target + "Id", TARGET.toString());
			}
		}
		if (extra.length > 0) {
			fields.put((String) extra[0], extra[1]);
		}
		return Arguments.of(activity, fields);
	}

	private static TransactionChanges transactionChanges() {
		TransactionChanges.Item item = new TransactionChanges.Item("Tea", 10, Optional.of(Maps.immutable.of(ACTOR_ID, 1L)));
		return new TransactionChanges(
				Optional.of(RENAME),
				Optional.of(change(10L)),
				Optional.of(change(TIME)),
				Optional.of(change(Currency.getInstance("USD"))),
				Optional.of(change(10L)),
				Optional.of(Maps.immutable.of(ACTOR_ID, change(10L))),
				Optional.of(change(Sets.immutable.of(ACTOR_ID))),
				Optional.of(change(TransactionChanges.Mode.ALLOCATED)),
				Optional.of(Maps.immutable.of(TARGET, change(item))),
				Optional.of(change(new Adjustments(Optional.of(2L), Optional.empty(), Optional.empty()))),
				Optional.of(Maps.immutable.of(ACTOR_ID, change(1L))),
				Optional.of(Maps.immutable.of(ACTOR_ID, change(10L))),
				Optional.of(change(ACTOR_ID)),
				Optional.of(change(TARGET)),
				Optional.of(new Change<>(Optional.of("Cash"), Optional.empty())));
	}

	private static Map<String, Object> storedChanges() {
		String actor = ACTOR_ID.toString();
		Map<String, Object> item = Map.of(
				"title", "Tea",
				"amountMinor", 10L,
				"ratios", Map.of(actor, 1L)
		);
		Map<String, Object> fields = new HashMap<>();
		fields.put("title", pair("A", "B"));
		fields.put("totalMinor", pair(null, 10L));
		fields.put("occurredAt", pair(null, STORED_TIME));
		fields.put("originalCurrency", pair(null, "USD"));
		fields.put("originalTotalMinor", pair(null, 10L));
		fields.put("payers", Map.of(actor, pair(null, 10L)));
		fields.put("participantIds", pair(null, List.of(actor)));
		fields.put("itemizationMode", pair(null, "allocated"));
		fields.put("items", Map.of(TARGET.toString(), pair(null, item)));
		fields.put("adjustments", pair(null, Map.of("taxMinor", 2L)));
		fields.put("ratios", Map.of(actor, pair(null, 1L)));
		fields.put("amountsMinor", Map.of(actor, pair(null, 10L)));
		fields.put("fromParticipantId", pair(null, actor));
		fields.put("toParticipantId", pair(null, TARGET.toString()));
		fields.put("paymentMethod", pair("Cash", null));
		return fields;
	}

	private static <T> Change<T> change(T value) {
		return new Change<>(Optional.empty(), Optional.of(value));
	}

	private static Map<String, Object> pair(Object before, Object after) {
		Map<String, Object> values = new HashMap<>();
		values.put("old", before);
		values.put("new", after);
		return values;
	}
}
