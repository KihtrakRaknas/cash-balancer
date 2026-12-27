package component;

import com.kihtrak.cashbalancer.OpenApiResponses;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.util.Map;

class UserSteps {

	private static final String PATH = "/api/v1/users/username-availability";

	private final RestTestClient client;
	private RestTestClient.ResponseSpec response;

	UserSteps(@LocalServerPort int port) {
		// Observe the first response, including 429, without automatic retries.
		client = RestTestClient.bindToServer(new JdkClientHttpRequestFactory())
				.baseUrl("http://localhost:" + port)
				.entityExchangeResultConsumer(OpenApiResponses::validate).build();
	}

	@When("I request my profile with a refreshed token")
	void getProfile() {
		requestProfile("refreshed");
	}

	@When("I request my profile with an invalid token")
	void invalidProfileToken() {
		requestProfile("invalid");
	}

	private void requestProfile(String token) {
		response = client.get().uri("/api/v1/users/me").headers(headers -> headers.setBearerAuth(token)).exchange();
	}

	@Then("my username is {string}")
	void profileUsername(String username) {
		response.expectStatus().isOk().expectBody().jsonPath("$.username").isEqualTo(username);
	}

	@Given("I register the username {string}")
	@Then("I can register the username {string}")
	void register(String username) {
		attemptRegistration(username, "first");
		created();
	}

	@When("I try to register again as {string} with a refreshed token")
	void registerAgain(String username) {
		attemptRegistration(username, "refreshed");
	}

	@When("I try to register with only a session cookie")
	void registerWithCookie() {
		response = client.post().uri("/api/v1/users").contentType(MediaType.APPLICATION_JSON)
				.cookie("JSESSIONID", "first")
				.body(Map.of("name", "Name", "username", "Alice")).exchange();
	}

	@When("another user tries to register {string}")
	void registerAnotherUser(String username) {
		attemptRegistration(username, "second");
	}

	@When("I try to register {string} without a phone number")
	void registerPhoneFree(String username) {
		attemptRegistration(username, "first");
	}

	@When("I try to register {string} after verifying my phone number")
	void registerVerified(String username) {
		attemptRegistration(username, "verified");
	}

	@When("I try to register {string} with an invalid credential")
	void registerInvalid(String username) {
		attemptRegistration(username, "invalid");
	}

	@When("I try to register with a self-reported phone number")
	void registerUnverified() {
		response = client.post().uri("/api/v1/users").contentType(MediaType.APPLICATION_JSON)
				.headers(headers -> headers.setBearerAuth("first"))
				.body(Map.of("name", "Alice", "username", "alice", "phoneNumber", "+12025550123")).exchange();
	}

	@When("I register with a username of {int} characters and a display name of {int} characters")
	void registerWithLengths(int usernameLength, int nameLength) {
		attemptRegistration("a".repeat(usernameLength), "first", "A".repeat(nameLength));
	}

	@Then("the account is created")
	void created() {
		response.expectStatus().isCreated().expectBody();
	}

	private void attemptRegistration(String username, String credential) {
		attemptRegistration(username, credential, "Name");
	}

	private void attemptRegistration(String username, String credential, String name) {
		response = client.post().uri("/api/v1/users").contentType(MediaType.APPLICATION_JSON)
				.headers(headers -> headers.setBearerAuth(credential))
				.body(Map.of("name", name, "username", username)).exchange();
	}

	@When("I try to register without credentials")
	void registerWithoutCredentials() {
		response = client.post().uri("/api/v1/users").contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("name", "Name", "username", "Alice")).exchange();
	}

	@Then("the account is created with username {string}")
	void registered(String username) {
		response.expectStatus().isCreated().expectBody().jsonPath("$.username").isEqualTo(username);
	}

	@Then("the profile includes the verified phone number")
	void verifiedNumber() {
		response.expectStatus().isCreated().expectBody().jsonPath("$.phoneNumber").isEqualTo("+12025550123");
	}

	@Given("I have used my allowance checking {string}")
	void exhaustAllowance(String username) {
		checkUsername(username);
		response.expectStatus().isOk().expectBody();
	}

	@When("I check a username of {int} characters")
	void checkUsernameLength(int length) {
		checkUsername("a".repeat(length));
	}

	@When("I check the username {string}")
	void checkUsername(String username) {
		response = client.get().uri(PATH + "?username={username}", username).exchange();
	}

	@When("I check availability without a username")
	void omitUsername() {
		response = client.get().uri(PATH).exchange();
	}

	@Then("the username is available")
	void available() {
		response.expectStatus().isOk().expectBody().jsonPath("$.available").isEqualTo(true);
	}

	@Then("the username is taken")
	void taken() {
		response.expectStatus().isOk().expectBody().jsonPath("$.available").isEqualTo(false);
	}

	@Then("the request is rejected with status {int} and code {string}")
	void rejected(int status, String code) {
		response.expectStatus().isEqualTo(status).expectBody().jsonPath("$.code").isEqualTo(code);
	}

	@Then("the retry time is within one minute")
	void retryTime() {
		response.expectHeader().valueMatches("Retry-After", "[1-9]|[1-5][0-9]|60");
	}

	/**
	 * Sends a merge patch as the first authenticated caller.
	 *
	 * @param patch JSON request body
	 */
	@When("I patch my profile with {string}")
	void patchProfile(String patch) {
		response = client.patch().uri("/api/v1/users/me")
				.contentType(MediaType.valueOf("application/merge-patch+json"))
				.headers(headers -> headers.setBearerAuth("first")).body(patch).exchange();
	}

	/**
	 * Checks both editable fields in the returned profile.
	 *
	 * @param name expected display name
	 * @param username expected lowercase username
	 */
	@Then("my profile has name {string} and username {string}")
	void updatedName(String name, String username) {
		response.expectStatus().isOk().expectBody().jsonPath("$.name").isEqualTo(name)
				.jsonPath("$.username").isEqualTo(username);
	}
}
