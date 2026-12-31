package com.kihtrak.cashbalancer.activity.adapter.out.firebase;

import com.google.cloud.Timestamp;
import com.kihtrak.cashbalancer.activity.domain.Activity;
import com.kihtrak.cashbalancer.activity.domain.ActivityMetadata;
import com.kihtrak.cashbalancer.activity.domain.Change;
import com.kihtrak.cashbalancer.activity.domain.TransactionChanges;
import com.kihtrak.cashbalancer.transactions.domain.ItemizationMode.Adjustments;
import org.eclipse.collections.api.map.ImmutableMap;
import org.eclipse.collections.api.set.ImmutableSet;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Currency;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Stores only the event payload. The document path supplies the group and activity IDs. */
@Component
final class ActivityToMapConverter implements Converter<Activity, Map<String, Object>> {

	@Override
	public Map<String, Object> convert(Activity activity) {
		ActivityMetadata metadata = activity.metadata();
		Map<String, Object> fields = new HashMap<>();
		fields.put("actorId", metadata.actorId().toString());
		fields.put("createdAt", timestamp(metadata.createdAt()));
		String action = switch (activity) {
			case Activity.GroupCreated event -> {
				fields.put("name", event.name());
				yield "groupCreated";
			}
			case Activity.GroupUpdated event -> {
				fields.put("changes", groupChanges(event.changes()));
				yield "groupUpdated";
			}
			case Activity.GroupImageUpdated ignored -> "groupImageUpdated";
			case Activity.GroupImageRemoved ignored -> "groupImageRemoved";
			case Activity.ParticipantAdded event -> {
				fields.put("participantId", event.participantId().toString());
				fields.put("name", event.name());
				yield "participantAdded";
			}
			case Activity.ParticipantRenamed event -> {
				fields.put("participantId", event.participantId().toString());
				fields.put("name", change(event.name()));
				yield "participantRenamed";
			}
			case Activity.ParticipantRemoved event -> {
				fields.put("participantId", event.participantId().toString());
				fields.put("name", event.name());
				yield "participantRemoved";
			}
			case Activity.ParticipantLeft event -> {
				fields.put("participantId", event.participantId().toString());
				fields.put("name", event.name());
				yield "participantLeft";
			}
			case Activity.ParticipantReplaced event -> {
				fields.put("participantId", event.participantId().toString());
				fields.put("replacementId", event.replacementId().toString());
				yield "participantReplaced";
			}
			case Activity.TransactionCreated event -> {
				fields.put("transactionId", event.transactionId().toString());
				fields.put("totalMinor", event.totalMinor());
				yield "transactionCreated";
			}
			case Activity.TransactionUpdated event -> {
				fields.put("transactionId", event.transactionId().toString());
				fields.put("changes", transactionChanges(event.changes()));
				yield "transactionUpdated";
			}
			case Activity.TransactionDeleted event -> {
				fields.put("transactionId", event.transactionId().toString());
				fields.put("totalMinor", event.totalMinor());
				yield "transactionDeleted";
			}
			case Activity.TransactionReviewed event -> {
				fields.put("transactionId", event.transactionId().toString());
				yield "transactionReviewed";
			}
			case Activity.TransactionImageUpdated event -> {
				fields.put("transactionId", event.transactionId().toString());
				yield "transactionImageUpdated";
			}
			case Activity.TransactionImageRemoved event -> {
				fields.put("transactionId", event.transactionId().toString());
				yield "transactionImageRemoved";
			}
			case Activity.InvitationIssued event -> {
				fields.put("invitationId", event.invitationId().toString());
				yield "invitationIssued";
			}
			case Activity.InvitationRevoked event -> {
				fields.put("invitationId", event.invitationId().toString());
				yield "invitationRevoked";
			}
			case Activity.InvitationAccepted event -> {
				fields.put("invitationId", event.invitationId().toString());
				yield "invitationAccepted";
			}
			case Activity.InvitationRejected event -> {
				fields.put("invitationId", event.invitationId().toString());
				yield "invitationRejected";
			}
		};
		fields.put("action", action);
		return fields;
	}

	/** An omitted change means the field was untouched. */
	private Map<String, Object> groupChanges(Activity.GroupChanges changes) {
		Map<String, Object> fields = new HashMap<>();
		put(fields, "name", changes.name());
		put(fields, "description", changes.description());
		put(fields, "simplifyPayments", changes.simplifyPayments());
		return fields;
	}

	/** Stores participant and item changes individually under their UUIDs. */
	private Map<String, Object> transactionChanges(TransactionChanges changes) {
		Map<String, Object> fields = new HashMap<>();
		put(fields, "title", changes.title());
		put(fields, "totalMinor", changes.totalMinor());
		put(fields, "occurredAt", changes.occurredAt());
		put(fields, "originalCurrency", changes.originalCurrency());
		put(fields, "originalTotalMinor", changes.originalTotalMinor());
		put(fields, "payers", changes.payers());
		put(fields, "participantIds", changes.participantIds());
		put(fields, "itemizationMode", changes.itemizationMode());
		put(fields, "items", changes.items());
		put(fields, "adjustments", changes.adjustments());
		put(fields, "ratios", changes.ratios());
		put(fields, "amountsMinor", changes.amountsMinor());
		put(fields, "fromParticipantId", changes.fromParticipantId());
		put(fields, "toParticipantId", changes.toParticipantId());
		put(fields, "paymentMethod", changes.paymentMethod());
		return fields;
	}

	private void put(Map<String, Object> fields, String key, Optional<?> value) {
		if (value.isPresent()) {
			fields.put(key, storedValue(value.get()));
		}
	}

	/** Explicit nulls distinguish field additions and removals from unchanged fields. */
	private Map<String, Object> change(Change<?> change) {
		Map<String, Object> values = new HashMap<>();
		values.put("old", change.oldValue().map(this::storedValue).orElse(null));
		values.put("new", change.newValue().map(this::storedValue).orElse(null));
		return values;
	}

	/** Converts the immutable domain values inside changes to Firestore-supported types. */
	private Object storedValue(Object value) {
		return switch (value) {
			case Change<?> field -> change(field);
			case Instant time -> timestamp(time);
			case Currency currency -> currency.getCurrencyCode();
			case UUID id -> id.toString();
			case TransactionChanges.Mode mode -> mode.name().toLowerCase(Locale.ROOT);
			case ImmutableSet<?> ids -> ids.toList().stream().map(Object::toString).toList();
			case ImmutableMap<?, ?> entries -> {
				Map<String, Object> fields = new HashMap<>();
				entries.forEachKeyValue((id, entry) -> fields.put(id.toString(), storedValue(entry)));
				yield fields;
			}
			case TransactionChanges.Item item -> {
				Map<String, Object> fields = new HashMap<>();
				fields.put("title", item.title());
				fields.put("amountMinor", item.amountMinor());
				put(fields, "ratios", item.ratios());
				yield fields;
			}
			case Adjustments adjustments -> {
				Map<String, Object> fields = new HashMap<>();
				put(fields, "taxMinor", adjustments.taxMinor());
				put(fields, "tipMinor", adjustments.tipMinor());
				put(fields, "discountMinor", adjustments.discountMinor());
				yield fields;
			}
			default -> value;
		};
	}

	private Timestamp timestamp(Instant time) {
		return Timestamp.ofTimeSecondsAndNanos(time.getEpochSecond(), time.getNano());
	}
}
