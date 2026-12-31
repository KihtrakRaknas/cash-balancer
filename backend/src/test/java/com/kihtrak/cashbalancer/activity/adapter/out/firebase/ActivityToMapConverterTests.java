package com.kihtrak.cashbalancer.activity.adapter.out.firebase;

import com.kihtrak.cashbalancer.activity.domain.Activity;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class ActivityToMapConverterTests {

	@InjectMocks
	private ActivityToMapConverter activityToMapConverter;

	/** Writes exactly the fields defined for each action. */
	@ParameterizedTest
	@MethodSource("com.kihtrak.cashbalancer.activity.adapter.out.firebase.ActivityDocuments#documents")
	void convert(Activity activity, Map<String, Object> expectedFields) {
		assertThat(activityToMapConverter.convert(activity)).isEqualTo(expectedFields);
	}
}
