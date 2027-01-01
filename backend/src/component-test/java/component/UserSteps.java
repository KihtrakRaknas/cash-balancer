package component;

import com.kihtrak.cashbalancer.OpenApiResponses;
import com.kihtrak.cashbalancer.generated.model.Group;
import com.kihtrak.cashbalancer.generated.model.Participant;
import com.kihtrak.cashbalancer.generated.model.Profile;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.util.LinkedMultiValueMap;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;

import static org.assertj.core.api.Assertions.assertThat;

class UserSteps {

	private static final String PATH = "/api/v1/users/username-availability";

	private static final String DEVICE_PATH = "/api/v1/users/me/devices/{deviceId}";
	private static final String DEVICE_ID = "2be8a631-fdae-4afd-ae38-e40b890c1f81";

	private final RestTestClient client;
	private RestTestClient.ResponseSpec response;
	private UUID userId;
	private Group createdGroup;
	private Participant createdPlaceholder;

	UserSteps(@LocalServerPort int port) {
		// Observe the first response, including 429, without automatic retries.
		client = RestTestClient.bindToServer(new JdkClientHttpRequestFactory())
				.baseUrl("http://localhost:" + port)
				.entityExchangeResultConsumer(OpenApiResponses::validate).build();
	}

	/**
	 * Submits group details using the current identity.
	 *
	 * @param details JSON request body
	 */
	@When("I create a group with {string}")
	void createGroup(String details) {
		response = client.post().uri("/api/v1/groups").headers(headers -> headers.setBearerAuth("first"))
				.contentType(MediaType.APPLICATION_JSON).body(details).exchange();
	}

	/** Retrieves the exact group ID returned by creation. */
	@When("I request the newly created group")
	void requestCreatedGroup() {
		createdGroup = response.expectStatus().isCreated().expectBody(Group.class).returnResult().getResponseBody();
		getGroup(createdGroup.getGroupId().toString());
	}

	/** The stored group matches its initial representation. */
	@Then("the retrieved group matches the created group")
	void matchesCreatedGroup() {
		response.expectStatus().isOk().expectBody(Group.class).isEqualTo(createdGroup);
	}

	/** The sole member is the creator's linked account. */
	@Then("I am the only member of the group")
	void onlyMember() {
		response.expectBody().jsonPath("$.members.length()").isEqualTo(1)
				.jsonPath("$.members[0].participantId").isEqualTo(userId.toString())
				.jsonPath("$.members[0].active").isEqualTo(true)
				.jsonPath("$.members[0].placeholder").isEqualTo(false);
	}

	/** A new group has a zero balance and no outstanding payments. */
	@Then("the group has no outstanding balances or payments")
	void emptyBalances() {
		response.expectBody().jsonPath("$.myBalanceMinor").isEqualTo(0)
				.jsonPath("$.balances[0].participantId").isEqualTo(userId.toString())
				.jsonPath("$.balances[0].amountMinor").isEqualTo(0)
				.jsonPath("$.paymentObligations").isEmpty();
	}

	/**
	 * Checks the returned payment setting.
	 *
	 * @param state expected enabled or disabled state
	 */
	@Then("payment simplification is {word}")
	void paymentSimplification(String state) {
		response.expectBody().jsonPath("$.settings.simplifyPayments").isEqualTo(state.equals("enabled"));
	}

	/**
	 * Checks the returned group text.
	 *
	 * @param name expected name
	 * @param description expected description
	 */
	@Then("the group name is {string} and the description is {string}")
	void groupText(String name, String description) {
		response.expectBody().jsonPath("$.name").isEqualTo(name).jsonPath("$.description").isEqualTo(description);
	}

	/**
	 * Checks the single active group after creation.
	 *
	 * @param name expected group name
	 */
	@Then("my group list contains only {string}")
	void onlyGroup(String name) {
		response.expectStatus().isOk().expectBody().jsonPath("$.length()").isEqualTo(1)
				.jsonPath("$[0].name").isEqualTo(name);
	}

	@When("I request group {string}")
	void getGroup(String groupId) {
		response = client.get().uri("/api/v1/groups/{groupId}", groupId)
				.headers(headers -> headers.setBearerAuth("first")).exchange();
	}

	@When("I list my groups")
	void listGroups() {
		response = client.get().uri("/api/v1/groups").headers(headers -> headers.setBearerAuth("first")).exchange();
	}

	@When("I list my groups with archived set to {string}")
	void listGroupsWithFilter(String archived) {
		response = client.get().uri("/api/v1/groups?archived={archived}", archived)
				.headers(headers -> headers.setBearerAuth("first")).exchange();
	}

	@Then("the group list is empty")
	void emptyGroupList() {
		response.expectStatus().isOk().expectBody().json("[]");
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
		Profile profile = response.expectStatus().isCreated().expectBody(Profile.class).returnResult().getResponseBody();
		userId = profile.getUserId();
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
		response.expectStatus().isEqualTo(status);
		if (status == 401) {
			response.expectHeader().valueEquals("WWW-Authenticate", "Bearer");
		} else if (status == 403) {
			response.expectHeader().doesNotExist("WWW-Authenticate");
		}
		response.expectBody().jsonPath("$.code").isEqualTo(code);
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

	/**
	 * Sends a multipart profile image request.
	 *
	 * @param kind upload fixture
	 * @throws IOException if the test JPEG cannot be created
	 */
	@When("I upload {string} as my profile image")
	void uploadProfileImage(String kind) throws IOException {
		uploadImage("/api/v1/users/me/image", kind);
	}

	/**
	 * Uploads a file to the group created in this scenario.
	 *
	 * @param kind upload fixture
	 * @throws IOException if the test JPEG cannot be created
	 */
	@When("I upload {string} as the group image")
	void uploadGroupImage(String kind) throws IOException {
		uploadImage(groupImagePath(), kind);
	}

	/** Removes the image from the group created in this scenario. */
	@When("I delete the group image")
	void deleteGroupImage() {
		response = client.delete().uri(groupImagePath())
				.headers(headers -> headers.setBearerAuth("first")).exchange();
	}

	/**
	 * Requests image deletion for a specific group.
	 *
	 * @param groupId group identifier from the request path
	 */
	@When("I delete the image for group {string}")
	void deleteGroupImageById(String groupId) {
		response = client.delete().uri("/api/v1/groups/{groupId}/image", groupId)
				.headers(headers -> headers.setBearerAuth("first")).exchange();
	}

	/** Retains the group ID across successive image requests. */
	private String groupImagePath() {
		if (createdGroup == null) {
			createdGroup = response.expectStatus().isCreated().expectBody(Group.class).returnResult().getResponseBody();
		}
		return "/api/v1/groups/" + createdGroup.getGroupId() + "/image";
	}

	/** Retrieves the group after the upload has completed. */
	@When("I retrieve the group after uploading its image")
	void retrieveGroupAfterUpload() {
		getGroup(createdGroup.getGroupId().toString());
		response.expectStatus().isOk();
	}

	private void uploadImage(String path, String kind) throws IOException {
		LinkedMultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "jpeg", output);
		byte[] bytes = switch (kind) {
			case "invalid JPEG" -> new byte[10];
			case "oversized JPEG" -> new byte[500_001];
			case "large multipart file" -> new byte[1_100_000];
			case "JPEG", "two images", "wrong field" -> output.toByteArray();
			default -> throw new IllegalArgumentException(kind);
		};
		String field = kind.equals("wrong field") ? "file" : "image";
		body.add(field, new MockMultipartFile(field, "image.jpg", "image/jpeg", bytes).getResource());
		if (kind.equals("two images")) {
			body.add(field, new MockMultipartFile(field, "second.jpg", "image/jpeg", bytes).getResource());
		}
		response = client.put().uri(path)
				.headers(headers -> headers.setBearerAuth("first"))
				.contentType(MediaType.MULTIPART_FORM_DATA).body(body).exchange();
	}

	/**
	 * Checks the HTTP status of the latest response.
	 *
	 * @param expectedStatus expected HTTP status code
	 */
	@Then("the response status is {int}")
	void responseStatus(int expectedStatus) {
		response.expectStatus().isEqualTo(expectedStatus);
	}

	/** Checks that the latest response has no body. */
	@Then("the response body is empty")
	void responseBodyIsEmpty() {
		response.expectBody().isEmpty();
	}
	/** Requests deletion for the signed-in identity. */
	@When("I delete my profile image")
	void deleteProfileImage() {
		response = client.delete().uri("/api/v1/users/me/image")
				.headers(headers -> headers.setBearerAuth("first")).exchange();
	}

	/** Sends a deletion request without a bearer token. */
	@When("I delete my profile image without credentials")
	void deleteProfileImageWithoutCredentials() {
		response = client.delete().uri("/api/v1/users/me/image").exchange();
	}
	/** Checks that the link uses HTTPS and expires in the future. */
	@Then("my profile includes a temporary image URL")
	@Then("the group includes a temporary image URL")
	void includesImageDownload() {
		response.expectBody()
				.jsonPath("$.imageUrl").value(String.class, url -> assertThat(url).startsWith("https://"))
				.jsonPath("$.imageUrlExpiresAt").value(String.class, expiry ->
						assertThat(OffsetDateTime.parse(expiry)).isAfter(OffsetDateTime.now()));
	}

	/** Checks that both image properties are absent from the JSON. */
	@Then("my profile omits the image URL and expiration")
	void profileOmitsImageDownload() {
		response.expectBody().jsonPath("$.imageUrl").doesNotHaveJsonPath()
				.jsonPath("$.imageUrlExpiresAt").doesNotHaveJsonPath();
	}

	/**
	 * Registers the test installation for the signed-in identity.
	 *
	 * @param registration JSON request body
	 */
	@When("I register my device with {string}")
	void registerDevice(String registration) {
		response = client.put().uri(DEVICE_PATH, DEVICE_ID)
				.headers(headers -> headers.setBearerAuth("first"))
				.contentType(MediaType.APPLICATION_JSON).body(registration).exchange();
	}

	/**
	 * Sends a valid registration to the specified installation path.
	 *
	 * @param deviceId path value to validate
	 */
	@When("I register a device with installation ID {string}")
	void registerDeviceWithId(String deviceId) {
		response = client.put().uri(DEVICE_PATH, deviceId)
				.headers(headers -> headers.setBearerAuth("first"))
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("token", "push-token", "platform", "ios")).exchange();
	}

	/** Attempts to register an installation without authentication. */
	@When("I register my device without credentials")
	void registerDeviceWithoutCredentials() {
		response = client.put().uri(DEVICE_PATH, DEVICE_ID)
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("token", "push-token", "platform", "ios")).exchange();
	}

	/** Removes the test installation from the signed-in account. */
	@When("I unregister my device")
	void unregisterDevice() {
		response = client.delete().uri(DEVICE_PATH, DEVICE_ID)
				.headers(headers -> headers.setBearerAuth("first")).exchange();
	}

	/**
	 * Requests removal with an explicit installation identifier.
	 *
	 * @param deviceId path value to validate
	 */
	@When("I unregister a device with installation ID {string}")
	void unregisterDeviceWithId(String deviceId) {
		response = client.delete().uri(DEVICE_PATH, deviceId)
				.headers(headers -> headers.setBearerAuth("first")).exchange();
	}

	/** Attempts removal without a bearer token. */
	@When("I unregister my device without credentials")
	void unregisterDeviceWithoutCredentials() {
		response = client.delete().uri(DEVICE_PATH, DEVICE_ID).exchange();
	}

	/**
	 * Applies a merge patch to the group returned by the preceding creation request.
	 *
	 * @param details JSON merge patch
	 */
	@When("I update the newly created group with {string}")
	void updateCreatedGroup(String details) {
		createdGroup = response.expectStatus().isCreated().expectBody(Group.class).returnResult().getResponseBody();
		response = client.patch().uri("/api/v1/groups/{groupId}", createdGroup.getGroupId())
				.headers(headers -> headers.setBearerAuth("first"))
				.contentType(MediaType.parseMediaType("application/merge-patch+json")).body(details).exchange();
	}

	/** Retrieves the saved state after a successful update. */
	@When("I retrieve the updated group")
	void retrieveUpdatedGroup() {
		response.expectStatus().isOk();
		getGroup(createdGroup.getGroupId().toString());
		response.expectStatus().isOk();
	}

	/** Cleared descriptions are omitted from group responses. */
	@Then("the group has no description")
	void noGroupDescription() {
		response.expectBody().jsonPath("$.description").doesNotHaveJsonPath();
	}

	/**
	 * Adds a participant to the group created in this scenario.
	 *
	 * @param details JSON placeholder request
	 */
	@When("I add a placeholder with {string}")
	void createPlaceholder(String details) {
		createdGroup = response.expectStatus().isCreated().expectBody(Group.class).returnResult().getResponseBody();
		response = client.post().uri("/api/v1/groups/{groupId}/members", createdGroup.getGroupId())
				.headers(headers -> headers.setBearerAuth("first"))
				.contentType(MediaType.APPLICATION_JSON).body(details).exchange();
	}

	/**
	 * Checks the new participant's identity and membership flags.
	 *
	 * @param name expected placeholder name
	 */
	@Then("the response contains an active placeholder named {string}")
	void activePlaceholder(String name) {
		Participant participant = response.expectBody(Participant.class).returnResult().getResponseBody();
		assertThat(participant.getParticipantId()).isNotNull().isNotEqualTo(userId);
		assertThat(participant).isEqualTo(new Participant(participant.getParticipantId(), name, true, true));
	}

	/** Confirms the saved membership and balance use the ID from the creation response. */
	@Then("the new placeholder appears in the group with a zero balance")
	void placeholderHasZeroBalance() {
		Participant participant = response.expectStatus().isCreated().expectBody(Participant.class).returnResult().getResponseBody();
		getGroup(createdGroup.getGroupId().toString());
		Group group = response.expectStatus().isOk().expectBody(Group.class).returnResult().getResponseBody();
		assertThat(group.getMembers()).contains(participant);
		assertThat(group.getBalances()).filteredOn(balance -> balance.getParticipantId().equals(participant.getParticipantId()))
				.singleElement().satisfies(balance -> assertThat(balance.getAmountMinor()).isZero());
	}

	/**
	 * Edits the participant returned by the preceding placeholder creation request.
	 *
	 * @param patch JSON merge patch
	 */
	@When("I rename the new placeholder with {string}")
	void renameCreatedPlaceholder(String patch) {
		createdPlaceholder = response.expectStatus().isCreated().expectBody(Participant.class).returnResult().getResponseBody();
		renameParticipant(createdPlaceholder.getParticipantId(), patch);
	}

	/** Attempts to rename the registered group creator through the placeholder endpoint. */
	@When("I try to rename my linked membership as a placeholder")
	void renameLinkedMember() {
		createdGroup = response.expectStatus().isCreated().expectBody(Group.class).returnResult().getResponseBody();
		renameParticipant(userId, "{\"name\":\"Sam\"}");
	}

	/** Attempts to rename a participant missing from the new group. */
	@When("I try to rename a missing placeholder")
	void renameMissingParticipant() {
		createdGroup = response.expectStatus().isCreated().expectBody(Group.class).returnResult().getResponseBody();
		renameParticipant(UUID.randomUUID(), "{\"name\":\"Sam\"}");
	}

	private void renameParticipant(UUID participantId, String patch) {
		response = client.patch().uri("/api/v1/groups/{groupId}/members/{participantId}",
						createdGroup.getGroupId(), participantId)
				.headers(headers -> headers.setBearerAuth("first"))
				.contentType(MediaType.parseMediaType("application/merge-patch+json")).body(patch).exchange();
	}

	/**
	 * Confirms only the display name changed.
	 *
	 * @param name expected display name
	 */
	@Then("the same placeholder is returned with the name {string}")
	void renamedPlaceholder(String name) {
		Participant expected = new Participant(createdPlaceholder.getParticipantId(), name, true, true);
		response.expectBody(Participant.class).isEqualTo(expected);
	}

	/** Removes the participant returned by the preceding placeholder creation request. */
	@When("I remove the new placeholder")
	void removeCreatedPlaceholder() {
		createdPlaceholder = response.expectStatus().isCreated().expectBody(Participant.class).returnResult().getResponseBody();
		removeParticipant(createdPlaceholder.getParticipantId());
	}

	/** Attempts to remove the registered group creator through the placeholder endpoint. */
	@When("I try to remove my linked membership as a placeholder")
	void removeLinkedMember() {
		createdGroup = response.expectStatus().isCreated().expectBody(Group.class).returnResult().getResponseBody();
		removeParticipant(userId);
	}

	/** Requests removal of a participant absent from the group. */
	@When("I try to remove a missing placeholder")
	void removeMissingParticipant() {
		createdGroup = response.expectStatus().isCreated().expectBody(Group.class).returnResult().getResponseBody();
		removeParticipant(UUID.randomUUID());
	}

	private void removeParticipant(UUID participantId) {
		response = client.delete().uri("/api/v1/groups/{groupId}/members/{participantId}",
						createdGroup.getGroupId(), participantId)
				.headers(headers -> headers.setBearerAuth("first")).exchange();
	}
}
