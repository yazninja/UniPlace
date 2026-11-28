package com.halcyon.uniplace.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Black-box tests of the UniPlace Matching &amp; Compliance Engine REST API.
 *
 * <p>Every test calls the real Engine over HTTP at 127.0.0.1:8081; nothing is mocked. The Engine must be
 * started with {@code java -jar engine/uniplace-engine.jar} before this class runs. If it is not running,
 * the class is skipped rather than failed so the CI workflow (which only starts the Portal) stays green.
 */
class EngineApiTest {

	private static final String BASE = "http://127.0.0.1:8081/api/v1";
	private static final HttpClient HTTP = HttpClient.newHttpClient();
	private static final ObjectMapper JSON = new ObjectMapper();

	@BeforeAll
	static void requiresRunningEngine() {
		try {
			HttpResponse<String> r = call("GET", "/health", null);
			assumeTrue(r.statusCode() == 200 && "UP".equals(JSON.readTree(r.body()).path("status").asText()),
					"Start the Engine first: java -jar engine/uniplace-engine.jar");
		} catch (IOException | InterruptedException e) {
			assumeTrue(false, "Start the Engine first: java -jar engine/uniplace-engine.jar");
		}
	}

	/**
	 * ENG-05: The contract says skills are compared ignoring letter case and leading/trailing spaces, and
	 * the score is 70 x (matched required / required) + 30 x (matched nice-to-have / nice-to-have), with
	 * the second term zero when the posting lists no nice-to-have skills. Here " Java " should match
	 * "java" and "SQL" should match "SQL", giving two of four required skills and a score of 35.
	 *
	 * <p>Why it needs testing: match scores feed candidate ranking and shortlisting. A normalisation error
	 * can quietly change who is offered an interview, and a padded skill string is the smallest input that
	 * exposes it. The absent nice-to-have list also checks that no phantom 30-point bonus is added.
	 */
	@Test
	@DisplayName("ENG-05 / REQ-XXX: match ignores case and spaces with no nice-to-haves")
	void eng05MatchNormalisesSkillsWithoutNiceToHaves() throws Exception {
		String body = """
				{"studentSkills":[" Java ","SQL"],
				 "requiredSkills":["java","SQL","Docker","Git"]}
				""";

		JsonNode result = JSON.readTree(call("POST", "/match", body).body());

		assertEquals(35, result.path("score").asInt()); // 70 * 2/4 = 35, no nice-to-have term
		assertEquals(2, result.path("matchedRequired").size());
	}

	/**
	 * ENG-12: A transcript is valid for 180 days counting its issue date as day 1, and is not valid before
	 * that date. With {@code asOf = 2026-11-28}, an issue date of 2026-06-02 is day 180 (valid) and
	 * 2026-06-01 is day 181 (invalid).
	 *
	 * <p>Why it needs testing: eligibility decides whether a student may apply at all. An off-by-one in
	 * the day count rejects a student on the last permitted day, and a boundary-value pair like this is the
	 * cheapest way to expose it. The dates are passed explicitly to the API, so the test is repeatable
	 * after a {@code --reset}.
	 */
	@Test
	@DisplayName("ENG-12 / REQ-XXX: transcript valid on day 180, invalid on day 181")
	void eng12TranscriptValidityBoundary() throws Exception {
		assertTrue(eligibleWithTranscriptIssued("2026-06-02")); // 180 days inclusive
		assertFalse(eligibleWithTranscriptIssued("2026-06-01")); // 181 days
	}

	/**
	 * ENG-21: The contract declares {@code requiredSkills} with {@code minItems: 1} and says an invalid
	 * request gets 400 with {@code error}, {@code field} and {@code message}, and that well-formed JSON
	 * never produces 500. An empty required-skill list must therefore be rejected at the API boundary.
	 *
	 * <p>Why it needs testing: the Portal cannot distinguish a client mistake from a server failure if the
	 * Engine answers 200 or 500 instead of 400. Invalid input must be handled explicitly before it can
	 * reach ranking, which divides by the number of required skills.
	 */
	@Test
	@DisplayName("ENG-21 / REQ-XXX: empty requiredSkills gives 400, never 500")
	void eng21EmptyRequiredSkillsReturnsValidationError() throws Exception {
		HttpResponse<String> r = call("POST", "/match", """
				{"studentSkills":["Java"],"requiredSkills":[]}
				""");

		assertEquals(400, r.statusCode());
		JsonNode error = JSON.readTree(r.body());
		assertEquals("validation", error.path("error").asText());
		assertFalse(error.path("field").asText().isBlank());
	}

	private boolean eligibleWithTranscriptIssued(String issueDate) throws Exception {
		String body = """
				{"gpa":3.0,"creditsCompleted":60,"standing":"GOOD","priorInternships":0,
				 "minGpa":2.0,"minCredits":45,"asOf":"2026-11-28",
				 "documents":[
				   {"type":"CV","sizeBytes":1000,"mimeType":"application/pdf"},
				   {"type":"TRANSCRIPT","sizeBytes":1000,"mimeType":"application/pdf","issueDate":"%s"}
				 ]}
				""".formatted(issueDate);

		return JSON.readTree(call("POST", "/eligibility", body).body()).path("eligible").asBoolean();
	}

	private static HttpResponse<String> call(String method, String path, String body)
			throws IOException, InterruptedException {
		HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(BASE + path))
				.header("Content-Type", "application/json");
		HttpRequest request = body == null
				? builder.GET().build()
				: builder.POST(HttpRequest.BodyPublishers.ofString(body)).build();
		return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
	}
}