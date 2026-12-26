package component;

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.web.servlet.client.RestTestClient;

class NonApiSecuritySteps {

	private final RestTestClient client;
	private RestTestClient.ResponseSpec response;

	NonApiSecuritySteps(@LocalServerPort int port) {
		client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
	}

	@When("I request {string} without credentials")
	void request(String path) {
		response = client.get().uri(path).exchange();
	}

	@Then("the health check succeeds")
	void healthy() {
		response.expectStatus().isOk().expectBody().jsonPath("$.status").isEqualTo("UP");
	}

	@Then("access is forbidden without an HTTP Basic challenge")
	void forbidden() {
		response.expectStatus().isForbidden().expectHeader().doesNotExist("WWW-Authenticate");
	}
}
