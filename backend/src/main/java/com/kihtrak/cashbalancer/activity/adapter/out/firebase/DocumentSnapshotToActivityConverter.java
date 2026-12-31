package com.kihtrak.cashbalancer.activity.adapter.out.firebase;

import com.google.cloud.Timestamp;
import com.google.cloud.firestore.DocumentSnapshot;
import com.kihtrak.cashbalancer.activity.domain.Activity;
import com.kihtrak.cashbalancer.activity.domain.ActivityMetadata;
import com.kihtrak.cashbalancer.activity.domain.Change;
import com.kihtrak.cashbalancer.activity.domain.TransactionChanges;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.transactions.domain.ItemizationMode.Adjustments;
import org.eclipse.collections.api.factory.Maps;
import org.eclipse.collections.api.factory.Sets;
import org.eclipse.collections.api.map.ImmutableMap;
import org.eclipse.collections.api.map.MutableMap;
import org.eclipse.collections.api.set.ImmutableSet;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import static java.util.Objects.requireNonNull;

/** Reconstructs a typed event from its group path and stored action. */
@Component
final class DocumentSnapshotToActivityConverter implements Converter<DocumentSnapshot, Activity> {

	@Override
	public Activity convert(DocumentSnapshot document) {
		try {
			Map<String, Object> fields = requireNonNull(document.getData());
			ActivityMetadata metadata = new ActivityMetadata(uuid(document.getId()),
					uuid(fields.get("actorId")), instant(fields.get("createdAt")));
			UUID groupId = uuid(requireNonNull(document.getReference().getParent().getParent()).getId());
			return switch ((String) fields.get("action")) {
				case "groupCreated" -> new Activity.GroupCreated(metadata,
						groupId, (String) requireNonNull(fields.get("name")));
				case "groupUpdated" -> new Activity.GroupUpdated(metadata,
						groupId, groupChanges((Map<?, ?>) fields.get("changes")));
				case "groupImageUpdated" -> new Activity.GroupImageUpdated(metadata,
						groupId);
				case "groupImageRemoved" -> new Activity.GroupImageRemoved(metadata,
						groupId);
				case "participantAdded" -> new Activity.ParticipantAdded(metadata,
						uuid(fields.get("participantId")), (String) requireNonNull(fields.get("name")));
				case "participantRenamed" -> new Activity.ParticipantRenamed(metadata,
						uuid(fields.get("participantId")), change(fields.get("name"), String.class::cast));
				case "participantRemoved" -> new Activity.ParticipantRemoved(metadata,
						uuid(fields.get("participantId")), (String) requireNonNull(fields.get("name")));
				case "participantLeft" -> new Activity.ParticipantLeft(metadata,
						uuid(fields.get("participantId")), (String) requireNonNull(fields.get("name")));
				case "participantReplaced" -> new Activity.ParticipantReplaced(metadata,
						uuid(fields.get("participantId")), uuid(fields.get("replacementId")));
				case "transactionCreated" -> new Activity.TransactionCreated(metadata,
						uuid(fields.get("transactionId")), (Long) fields.get("totalMinor"));
				case "transactionUpdated" -> new Activity.TransactionUpdated(metadata,
						uuid(fields.get("transactionId")), transactionChanges((Map<?, ?>) fields.get("changes")));
				case "transactionDeleted" -> new Activity.TransactionDeleted(metadata,
						uuid(fields.get("transactionId")), (Long) fields.get("totalMinor"));
				case "transactionReviewed" -> new Activity.TransactionReviewed(metadata,
						uuid(fields.get("transactionId")));
				case "transactionImageUpdated" -> new Activity.TransactionImageUpdated(metadata,
						uuid(fields.get("transactionId")));
				case "transactionImageRemoved" -> new Activity.TransactionImageRemoved(metadata,
						uuid(fields.get("transactionId")));
				case "invitationIssued" -> new Activity.InvitationIssued(metadata,
						uuid(fields.get("invitationId")));
				case "invitationRevoked" -> new Activity.InvitationRevoked(metadata,
						uuid(fields.get("invitationId")));
				case "invitationAccepted" -> new Activity.InvitationAccepted(metadata,
						uuid(fields.get("invitationId")));
				case "invitationRejected" -> new Activity.InvitationRejected(metadata,
						uuid(fields.get("invitationId")));
				default -> throw new IllegalArgumentException("Unknown activity action");
			};
		} catch (RuntimeException failure) {
			throw new ReadFailureException("Invalid activity document " + document.getId(), failure);
		}
	}

	private Activity.GroupChanges groupChanges(Map<?, ?> fields) {
		return new Activity.GroupChanges(
				optionalChange(fields, "name", String.class::cast),
				optionalChange(fields, "description", String.class::cast),
				optionalChange(fields, "simplifyPayments", Boolean.class::cast));
	}

	private TransactionChanges transactionChanges(Map<?, ?> fields) {
		return new TransactionChanges(
				optionalChange(fields, "title", String.class::cast),
				optionalChange(fields, "totalMinor", Long.class::cast),
				optionalChange(fields, "occurredAt", this::instant),
				optionalChange(fields, "originalCurrency", value -> Currency.getInstance((String) value)),
				optionalChange(fields, "originalTotalMinor", Long.class::cast),
				changesById(fields, "payers", Long.class::cast),
				optionalChange(fields, "participantIds", this::participantIds),
				optionalChange(fields, "itemizationMode", this::mode),
				changesById(fields, "items", this::item),
				optionalChange(fields, "adjustments", this::adjustments),
				changesById(fields, "ratios", Long.class::cast),
				changesById(fields, "amountsMinor", Long.class::cast),
				optionalChange(fields, "fromParticipantId", this::uuid),
				optionalChange(fields, "toParticipantId", this::uuid),
				optionalChange(fields, "paymentMethod", String.class::cast));
	}

	/** A missing field indicates that the update left it untouched. */
	private <T> Optional<Change<T>> optionalChange(Map<?, ?> fields, String key, Function<Object, T> decode) {
		return Optional.ofNullable(fields.get(key)).map(value -> change(value, decode));
	}

	/** Both keys are required even when an addition or removal leaves one side null. */
	private <T> Change<T> change(Object value, Function<Object, T> decode) {
		if (!(value instanceof Map<?, ?> fields) || !fields.containsKey("old") || !fields.containsKey("new")) {
			throw new IllegalArgumentException("Expected old and new activity values");
		}
		return new Change<>(Optional.ofNullable(fields.get("old")).map(decode),
				Optional.ofNullable(fields.get("new")).map(decode));
	}

	/** Each changed item or participant has its own before and after values. */
	private <T> Optional<ImmutableMap<UUID, Change<T>>> changesById(
			Map<?, ?> fields, String key, Function<Object, T> decode) {
		return Optional.ofNullable(fields.get(key)).map(value -> uuidMap(value, entry -> change(entry, decode)));
	}

	private <T> ImmutableMap<UUID, T> uuidMap(Object value, Function<Object, T> decode) {
		MutableMap<UUID, T> entries = Maps.mutable.empty();
		((Map<?, ?>) value).forEach((key, entry) -> entries.put(uuid(key), decode.apply(entry)));
		return entries.toImmutable();
	}

	private TransactionChanges.Item item(Object value) {
		Map<?, ?> fields = (Map<?, ?>) value;
		return new TransactionChanges.Item((String) requireNonNull(fields.get("title")), (Long) fields.get("amountMinor"),
				Optional.ofNullable(fields.get("ratios")).map(ratios -> uuidMap(ratios, Long.class::cast)));
	}

	private Adjustments adjustments(Object value) {
		Map<?, ?> fields = (Map<?, ?>) value;
		return new Adjustments(Optional.ofNullable((Long) fields.get("taxMinor")),
				Optional.ofNullable((Long) fields.get("tipMinor")),
				Optional.ofNullable((Long) fields.get("discountMinor")));
	}

	private ImmutableSet<UUID> participantIds(Object value) {
		return Sets.immutable.ofAll(((List<?>) value).stream().map(this::uuid).toList());
	}

	private TransactionChanges.Mode mode(Object value) {
		return TransactionChanges.Mode.valueOf(((String) value).toUpperCase(Locale.ROOT));
	}

	private UUID uuid(Object value) {
		return UUID.fromString((String) value);
	}

	private Instant instant(Object value) {
		Timestamp timestamp = (Timestamp) value;
		return Instant.ofEpochSecond(timestamp.getSeconds(), timestamp.getNanos());
	}
}
