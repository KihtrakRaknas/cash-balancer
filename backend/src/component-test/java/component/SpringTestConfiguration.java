package component;

import com.kihtrak.cashbalancer.CashBalancerApplication;
import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

@CucumberContextConfiguration
@SpringBootTest(classes = {CashBalancerApplication.class, TestCredentials.class},
		webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = {"cashbalancer.username.checks-per-minute=1", "cashbalancer.api.requests-per-minute=3"})
@ActiveProfiles("local")
// Each scenario gets fresh in-memory repositories and rate limits.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class SpringTestConfiguration {
}
