package com.kihtrak.cashbalancer.activity.adapter.out.firebase;

import com.google.cloud.firestore.DocumentSnapshot;
import com.kihtrak.cashbalancer.activity.domain.Activity;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentSnapshotToActivityConverterTests {

	@Mock(answer = Answers.RETURNS_DEEP_STUBS)
	private DocumentSnapshot documentSnapshot;

	@InjectMocks
	private DocumentSnapshotToActivityConverter documentSnapshotToActivityConverter;

	@Nested
	class Convert {

		/** Restores the typed activity from the document and its path. */
		@ParameterizedTest
		@MethodSource("com.kihtrak.cashbalancer.activity.adapter.out.firebase.ActivityDocuments#documents")
		void restoresActivity(Activity expectedActivity, Map<String, Object> fields) {
			when(documentSnapshot.getData()).thenReturn(fields);
			when(documentSnapshot.getId()).thenReturn(ActivityDocuments.ACTIVITY_ID.toString());
			when(documentSnapshot.getReference().getParent().getParent().getId())
					.thenReturn(ActivityDocuments.GROUP_ID.toString());

			assertThat(documentSnapshotToActivityConverter.convert(documentSnapshot)).isEqualTo(expectedActivity);
		}

		/** Reports malformed documents as read failures with the underlying cause. */
		@Test
		void rejectsMissingMetadata() {
			when(documentSnapshot.getId()).thenReturn(ActivityDocuments.ACTIVITY_ID.toString());
			when(documentSnapshot.getData()).thenReturn(Map.of());

			assertThatThrownBy(() -> documentSnapshotToActivityConverter.convert(documentSnapshot))
					.isInstanceOf(ReadFailureException.class).hasCauseInstanceOf(RuntimeException.class);
		}
	}
}
