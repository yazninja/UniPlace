package com.halcyon.uniplace.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Black-box contract tests of the Matching &amp; Compliance Engine: TC-ENG-101 to TC-ENG-124 in
 * docs/test-cases.md, section 1. Expected values come from {@code engine/openapi.yaml} and the Requirements,
 * never from the Engine's answers.
 *
 * <p>Every test calls the real Engine at 127.0.0.1:8081 over HTTP; nothing is mocked. The class is skipped (not
 * failed) when the Engine is not running, so CI, which starts only the Portal, stays green. Tests tagged
 * {@code known-defect} assert the contract and fail on the vendor's Engine; run them with
 * {@code ./mvnw test -Dqa.defects -Dtest=EngineContractQaTest -Dmaven.test.failure.ignore=true}.
 */
class EngineContractQaTest {

    private static final String BASE = "http://127.0.0.1:8081/api/v1";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String SUNDAY = "2026-12-06";

    @BeforeAll
    static void requiresRunningEngine() {
        try {
            assumeTrue(get("/health").statusCode() == 200, "Start the Engine first: java -jar engine/uniplace-engine.jar");
        } catch (IOException | InterruptedException e) {
            assumeTrue(false, "Start the Engine first: java -jar engine/uniplace-engine.jar");
        }
    }

    // ------------------------------------------------------------------ /eligibility

    private static String eligibility(String gpa, int credits, String standing, int prior, String documents) {
        return """
                {"gpa":%s,"creditsCompleted":%d,"standing":"%s","priorInternships":%d,"minGpa":2.00,"minCredits":45,
                 "asOf":"2026-11-28","documents":[%s]}""".formatted(gpa, credits, standing, prior, documents);
    }

    private static String cv(long size, String mime) {
        return "{\"type\":\"CV\",\"sizeBytes\":%d,\"mimeType\":\"%s\"}".formatted(size, mime);
    }

    private static String transcript(long size, String issueDate) {
        return "{\"type\":\"TRANSCRIPT\",\"sizeBytes\":%d,\"mimeType\":\"application/pdf\",\"issueDate\":\"%s\"}"
                .formatted(size, issueDate);
    }

    private static final String DOCS = cv(1000, "application/pdf") + "," + transcript(1000, "2026-11-01");

    private static boolean eligible(String body) throws Exception {
        return post("/eligibility", body).path("eligible").asBoolean();
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-ENG-101 APP-04 a GPA equal to minGpa is eligible (defect #42: refused)")
    void gpaEqualToMinimumIsEligible() throws Exception {
        assertTrue(eligible(eligibility("2.00", 60, "GOOD", 0, DOCS)), "GPA 2.00 is at least minGpa 2.00");
        assertFalse(eligible(eligibility("1.99", 60, "GOOD", 0, DOCS)));
    }

    @ParameterizedTest(name = "TC-ENG-102 {0} = {1} is rejected with 400")
    @CsvSource({"gpa,4.01", "gpa,-0.01", "standing,UNKNOWN"})
    @Tag("known-defect")
    @DisplayName("TC-ENG-102 REL-02 out-of-domain values are validation errors (defect #43: evaluated)")
    void outOfDomainValuesAreRejected(String field, String value) throws Exception {
        String body = "standing".equals(field)
                ? eligibility("3.00", 60, value, 0, DOCS)
                : eligibility(value, 60, "GOOD", 0, DOCS);
        HttpResponse<String> r = postRaw("/eligibility", body);
        assertEquals(400, r.statusCode(), r.body());
        assertEquals(field, JSON.readTree(r.body()).path("field").asText());
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-ENG-103 REL-02 a wrong type in well-formed JSON is a 400, never a 500 (defect #44: 500)")
    void wrongTypeIsA400Not500() throws Exception {
        HttpResponse<String> r = postRaw("/eligibility", eligibility("\"three\"", 60, "GOOD", 0, DOCS));
        assertEquals(400, r.statusCode(), r.body());
    }

    @Test
    @DisplayName("TC-ENG-110 APP-04 credits: minCredits is eligible, minCredits - 1 is not")
    void creditsBoundary() throws Exception {
        assertTrue(eligible(eligibility("3.00", 45, "GOOD", 0, DOCS)));
        assertFalse(eligible(eligibility("3.00", 44, "GOOD", 0, DOCS)));
    }

    @Test
    @DisplayName("TC-ENG-111 APP-04 PROBATION allows at most 1 prior internship; GOOD has no such limit")
    void probationPriorInternships() throws Exception {
        assertTrue(eligible(eligibility("2.50", 60, "PROBATION", 1, DOCS)));
        assertFalse(eligible(eligibility("2.50", 60, "PROBATION", 2, DOCS)));
        assertTrue(eligible(eligibility("2.50", 60, "GOOD", 2, DOCS)));
    }

    @ParameterizedTest(name = "TC-ENG-112 CV {0} bytes / transcript {1} bytes, CV type {2}: eligible = {3}")
    @CsvSource({"2097152,1000,application/pdf,true", "2097153,1000,application/pdf,false",
            "1000,5242880,application/pdf,true", "1000,5242881,application/pdf,false", "1000,1000,image/png,false"})
    @DisplayName("TC-ENG-112 STU-04 document size limits (2 MB CV, 5 MB transcript) and PDF type")
    void documentLimits(long cvSize, long transcriptSize, String cvMime, boolean expected) throws Exception {
        String docs = cv(cvSize, cvMime) + "," + transcript(transcriptSize, "2026-11-01");
        assertEquals(expected, eligible(eligibility("3.00", 60, "GOOD", 0, docs)));
    }

    @ParameterizedTest(name = "TC-ENG-113 transcript issued {0} (asOf 2026-11-28): eligible = {1}")
    @CsvSource({"2026-11-28,true", "2026-06-03,true", "2026-11-29,false"})
    @DisplayName("TC-ENG-113 STU-04 transcript valid from its issue date (day 1); day 179 valid; future invalid")
    void transcriptValidityPartitions(String issueDate, boolean expected) throws Exception {
        String docs = cv(1000, "application/pdf") + "," + transcript(1000, issueDate);
        assertEquals(expected, eligible(eligibility("3.00", 60, "GOOD", 0, docs)));
    }

    @Test
    @DisplayName("TC-ENG-114 APP-04 every failed rule is listed, and a missing CV and transcript are reported")
    void everyFailedRuleIsListed() throws Exception {
        JsonNode r = post("/eligibility", eligibility("1.00", 10, "PROBATION", 3, ""));
        assertFalse(r.path("eligible").asBoolean());
        assertEquals(5, r.path("reasons").size(), r.toString()); // GPA, credits, prior internships, CV, transcript
    }

    // ------------------------------------------------------------------ /match

    private static int score(String students, String required, String nice) throws Exception {
        String niceField = nice == null ? "" : ",\"niceToHaveSkills\":[" + nice + "]";
        return post("/match", "{\"studentSkills\":[" + students + "],\"requiredSkills\":[" + required + "]" + niceField + "}")
                .path("score").asInt();
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-ENG-104 APP-04 no nice-to-have skills means the second term is 0 (defect #45: +30)")
    void emptyNiceToHaveListAddsNothing() throws Exception {
        assertEquals(18, score("\"Java\"", "\"Java\",\"SQL\",\"Docker\",\"Git\"", ""), "70 x 1/4 = 17.5 -> 18");
        assertEquals(18, score("\"Java\"", "\"Java\",\"SQL\",\"Docker\",\"Git\"", null), "list omitted");
        assertEquals(70, score("\"Java\",\"SQL\"", "\"Java\",\"SQL\"", ""));
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-ENG-109 APP-04 skills match ignoring case and surrounding spaces (defect #50)")
    void caseAndSpacesIgnored() throws Exception {
        assertEquals(score("\"Java\"", "\"Java\"", "\"AWS\""), score("\"java\"", "\"Java\"", "\"AWS\""), "case");
        assertEquals(score("\"Java\"", "\"Java\"", "\"AWS\""), score("\" Java \"", "\"Java\"", "\"AWS\""), "spaces");
    }

    @ParameterizedTest(name = "TC-ENG-115 {3}: score {4}")
    @CsvSource(delimiter = '|', value = {
            "\"Java\",\"SQL\",\"Git\"|\"Java\",\"SQL\",\"Docker\",\"Spring\"|\"Git\",\"AWS\"|2 of 4 required + 1 of 2 nice|50",
            "\"Java\"|\"Java\",\"SQL\",\"Docker\",\"Git\"|\"AWS\"|17.5 rounds half up|18",
            "\"Git\"|\"Java\"|\"Git\",\"AWS\"|nice-to-have only|15",
            "\"Java\",\"SQL\",\"Git\"|\"Java\",\"SQL\"|\"Git\"|everything matched|100",
            "\"Cobol\"|\"Java\"|\"Git\"|nothing matched|0"})
    @DisplayName("TC-ENG-115 APP-04 score = 70 x required share + 30 x nice-to-have share, halves up")
    void matchFormula(String students, String required, String nice, String label, int expected) throws Exception {
        assertEquals(expected, score(students, required, nice), label);
    }

    // ------------------------------------------------------------------ /rank

    private static String candidate(int id, int score, String gpa, String submittedAt) {
        return "{\"applicationId\":%d,\"score\":%d,\"gpa\":%s,\"submittedAt\":\"%s\"}".formatted(id, score, gpa, submittedAt);
    }

    private static JsonNode rank(int seats, String... candidates) throws Exception {
        return post("/rank", "{\"seats\":" + seats + ",\"candidates\":[" + String.join(",", candidates) + "]}");
    }

    private static List<Integer> ids(JsonNode array) {
        List<Integer> out = new ArrayList<>();
        array.forEach(n -> out.add(n.asInt()));
        return out;
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-ENG-105 APP-09 equal scores are ordered by GPA descending (defect #46: ascending)")
    void gpaBreaksScoreTiesDescending() throws Exception {
        JsonNode r = rank(1, candidate(1, 70, "3.0", "2026-11-01T10:00:00+03:00"),
                candidate(2, 70, "3.5", "2026-11-01T10:00:00+03:00"));
        assertEquals(List.of(2, 1), ids(r.path("ranked")));
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-ENG-106 APP-09 aboveCut holds exactly the first `seats` ids (defect #52: seats + 1)")
    void aboveCutHoldsExactlySeatsIds() throws Exception {
        String[] three = {candidate(1, 90, "3.0", "2026-11-01T10:00:00+03:00"),
                candidate(2, 80, "3.0", "2026-11-01T10:00:00+03:00"), candidate(3, 70, "3.0", "2026-11-01T10:00:00+03:00")};
        assertEquals(List.of(1), ids(rank(1, three).path("aboveCut")));
        assertEquals(List.of(1, 2), ids(rank(2, three).path("aboveCut")));
    }

    @Test
    @DisplayName("TC-ENG-116 APP-09 score descending, then earliest submittedAt (across offsets), then id ascending")
    void otherRankingKeys() throws Exception {
        assertEquals(List.of(2, 1), ids(rank(2, candidate(1, 50, "3.0", "2026-11-01T10:00:00+03:00"),
                candidate(2, 80, "3.0", "2026-11-01T10:00:00+03:00")).path("ranked")), "score");
        assertEquals(List.of(1, 2), ids(rank(2, candidate(2, 70, "3.0", "2026-11-01T07:00:00Z"),
                candidate(1, 70, "3.0", "2026-11-01T09:00:00+03:00")).path("ranked")), "09:00+03:00 is before 07:00Z");
        assertEquals(List.of(1, 2), ids(rank(2, candidate(2, 70, "3.0", "2026-11-01T10:00:00+03:00"),
                candidate(1, 70, "3.0", "2026-11-01T10:00:00+03:00")).path("ranked")), "id");
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-ENG-107 PERF-02 ranking 200 candidates takes at most 500 ms at p95 (defect #47: ~940 ms)")
    void rank200WithinPerformanceBudget() throws Exception {
        StringBuilder body = new StringBuilder("{\"seats\":5,\"candidates\":[");
        for (int i = 1; i <= 200; i++) {
            body.append(i > 1 ? "," : "").append(candidate(i, i % 101, String.valueOf(2 + (i % 200) / 100.0),
                    "2026-11-01T10:00:00+03:00"));
        }
        body.append("]}");
        postRaw("/rank", body.toString()); // warm-up
        long[] times = new long[20];
        for (int i = 0; i < times.length; i++) {
            long start = System.nanoTime();
            assertEquals(200, postRaw("/rank", body.toString()).statusCode());
            times[i] = (System.nanoTime() - start) / 1_000_000;
        }
        java.util.Arrays.sort(times);
        assertTrue(times[18] <= 500, "p95 was " + times[18] + " ms");
    }

    // ------------------------------------------------------------------ /schedule/validate

    private static boolean slotValid(String date, String from, String to, String studentSlots) throws Exception {
        return post("/schedule/validate", """
                {"candidate":{"start":"%sT%s:00+03:00","end":"%sT%s:00+03:00"},"recruiterSlots":[],"studentSlots":[%s]}"""
                .formatted(date, from, date, to, studentSlots)).path("valid").asBoolean();
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-ENG-108 INT-02 an interview must end by 18:00 (defect #48: 18:01 accepted)")
    void interviewMustEndByEighteen() throws Exception {
        assertTrue(slotValid(SUNDAY, "17:00", "18:00", ""));
        assertFalse(slotValid(SUNDAY, "17:01", "18:01", ""), "ends at 18:01");
    }

    @ParameterizedTest(name = "TC-ENG-117 {0} {1}-{2}: valid = {3}")
    @CsvSource({"2026-12-06,09:00,09:14,false", "2026-12-06,09:00,09:15,true", "2026-12-06,09:00,11:01,false",
            "2026-12-10,09:00,10:00,true", "2026-12-11,09:00,10:00,false", "2026-12-12,09:00,10:00,false",
            "2026-12-06,07:59,08:30,false", "2026-12-06,08:00,08:30,true"})
    @DisplayName("TC-ENG-117 INT-01/INT-02 duration 15-120 min, Sunday to Thursday, start at or after 08:00")
    void slotRules(String date, String from, String to, boolean expected) throws Exception {
        assertEquals(expected, slotValid(date, from, to, ""));
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-ENG-118 INT-01 a 120-minute interview is valid (Ronna's defect #2)")
    void twoHourInterviewIsValid() throws Exception {
        assertTrue(slotValid(SUNDAY, "09:00", "11:00", ""));
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-ENG-119 INT-03 back-to-back with a student interview is not an overlap (Ronna's defect #4)")
    void backToBackIsNotAnOverlap() throws Exception {
        String existing = "{\"start\":\"" + SUNDAY + "T10:00:00+03:00\",\"end\":\"" + SUNDAY + "T11:00:00+03:00\"}";
        assertFalse(slotValid(SUNDAY, "10:30", "11:00", existing), "a real overlap is refused");
        assertTrue(slotValid(SUNDAY, "11:00", "11:30", existing), "starts exactly when the other ends");
    }

    // ------------------------------------------------------------------ /allowance

    private static double total(String allowance, String start, String end, int hours, int lateDays) throws Exception {
        return post("/allowance", """
                {"monthlyAllowance":%s,"startDate":"%s","endDate":"%s","weeklyHours":%d,"lateDays":%d,
                 "transportSupplement":300,"monthlyCap":5000,"penaltyRate":0.05,"penaltyCap":0.20}"""
                .formatted(allowance, start, end, hours, lateDays)).path("total").asDouble();
    }

    @ParameterizedTest(name = "TC-ENG-120 {1} to {2}: total {3}")
    @CsvSource({"3000,2027-01-01,2027-03-31,9000.00", "3000,2027-01-15,2027-03-03,4700.00",
            "3000,2027-01-31,2027-02-27,2800.00"})
    @DisplayName("TC-ENG-120 OFF-05 duration in months: whole calendar months plus remaining days / 30")
    void allowanceDuration(String allowance, String start, String end, double expected) throws Exception {
        assertEquals(expected, total(allowance, start, end, 20, 0), 0.001);
    }

    @ParameterizedTest(name = "TC-ENG-121 lateDays {0}: total {1}")
    @CsvSource({"0,9000.00", "1,8550.00", "7,8550.00", "8,8100.00", "29,7200.00"})
    @DisplayName("TC-ENG-121 OFF-05 penalty 5% per started week, capped at 20%")
    void allowancePenalty(int lateDays, double expected) throws Exception {
        assertEquals(expected, total("3000", "2027-01-01", "2027-03-31", 20, lateDays), 0.001);
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-ENG-122 OFF-05 transport from 30 hours, monthly total capped at 5,000 (Ronna's defect #9)")
    void transportAndCap() throws Exception {
        assertEquals(6600.00, total("3000", "2027-01-01", "2027-02-28", 30, 0), 0.001, "transport at exactly 30 h");
        assertEquals(10000.00, total("4900", "2027-01-01", "2027-02-28", 40, 0), 0.001, "4,900 + 300 capped to 5,000");
    }

    @ParameterizedTest(name = "TC-MB-OFF-01 {0} to {1}: one calendar month = 3000.00")
    @CsvSource({"2027-01-29,2027-02-28", "2027-01-30,2027-02-28", "2027-01-31,2027-02-28",
            "2027-03-31,2027-04-30", "2027-05-31,2027-06-30",
            "2027-08-31,2027-09-30", "2027-10-31,2027-11-30"})
    @Tag("known-defect")
    @DisplayName("TC-MB-OFF-01 OFF-05 a month ends on the last day of a shorter next month (defect #66: +1 day)")
    void monthEndIsExactlyOneMonth(String start, String end) throws Exception {
        assertEquals(3000.00, total("3000", start, end, 20, 0), 0.001, start + " to " + end);
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-MB-OFF-02 OFF-05 the statement label multiplies to the printed amount (defect #67)")
    void statementLabelMultipliesToAmount() throws Exception {
        JsonNode base = post("/allowance", """
                {"monthlyAllowance":3000,"startDate":"2027-01-31","endDate":"2027-02-27","weeklyHours":20,"lateDays":0}""")
                .path("lines").get(0);
        java.util.regex.Matcher shown = java.util.regex.Pattern.compile("\\(([\\d.]+) months x ([\\d.]+)\\)")
                .matcher(base.path("label").asText());
        assertTrue(shown.find(), base.toString());
        double product = Math.round(Double.parseDouble(shown.group(1)) * Double.parseDouble(shown.group(2)) * 100) / 100.0;
        assertEquals(base.path("amount").asDouble(), product, 0.001, base.toString());
        String wholeMonth = post("/allowance", """
                {"monthlyAllowance":3000,"startDate":"2027-01-01","endDate":"2027-01-31","weeklyHours":20,"lateDays":0}""")
                .path("lines").get(0).path("label").asText();
        assertFalse(wholeMonth.contains("(1 months"), wholeMonth);
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-MB-REL-01 REL-02 every value the contract permits is accepted (defect #68: undocumented 400)")
    void contractPermittedValuesAreAccepted() throws Exception {
        assertEquals(200, postRaw("/eligibility", eligibility("3.00", 60, "GOOD", 101, DOCS)).statusCode(),
                "priorInternships has no maximum in openapi.yaml");
        assertEquals(200, postRaw("/allowance", """
                {"monthlyAllowance":3000,"startDate":"2027-01-01","endDate":"2027-01-31","weeklyHours":20,"lateDays":0,
                 "penaltyRate":1.01}""").statusCode(), "penaltyRate has no bounds in openapi.yaml");
        assertEquals(200, postRaw("/allowance", """
                {"monthlyAllowance":3000,"startDate":"2027-01-01","endDate":"2027-01-31","weeklyHours":20,"lateDays":0,
                 "transportSupplement":5001}""").statusCode(), "transportSupplement has no bounds in openapi.yaml");
        assertEquals(200, postRaw("/allowance", """
                {"monthlyAllowance":3000,"startDate":"2027-01-01","endDate":"2027-01-31","weeklyHours":20,"lateDays":0,
                 "monthlyCap":100001}""").statusCode(), "monthlyCap has no bounds in openapi.yaml");
        assertEquals(200, postRaw("/allowance", """
                {"monthlyAllowance":3000,"startDate":"2027-01-01","endDate":"2027-01-31","weeklyHours":20,"lateDays":0,
                 "penaltyCap":1.01}""").statusCode(), "penaltyCap has no bounds in openapi.yaml");
    }

    // ------------------------------------------------------------------ errors

    @ParameterizedTest(name = "TC-ENG-123 {0} with {1} -> 400 field {2}")
    @CsvSource(delimiter = '|', value = {
            "/eligibility|{\"gpa\":3,\"creditsCompleted\":141,\"standing\":\"GOOD\",\"priorInternships\":0,\"minGpa\":2,\"minCredits\":45,\"asOf\":\"2026-11-28\"}|creditsCompleted",
            "/eligibility|{\"gpa\":3,\"creditsCompleted\":60,\"standing\":\"GOOD\",\"priorInternships\":0,\"minGpa\":2,\"minCredits\":45,\"asOf\":\"28/11/2026\"}|asOf",
            "/match|{\"studentSkills\":[\"Java\"]}|requiredSkills",
            "/rank|{\"seats\":0,\"candidates\":[]}|seats",
            "/allowance|{\"monthlyAllowance\":3000,\"startDate\":\"2027-01-01\",\"endDate\":\"2027-03-31\",\"weeklyHours\":9,\"lateDays\":0}|weeklyHours",
            "/match|{\"studentSkills\": [}|body"})
    @DisplayName("TC-ENG-123 REL-02 invalid input gets 400 naming the field")
    void validationErrors(String path, String body, String field) throws Exception {
        HttpResponse<String> r = postRaw(path, body);
        assertEquals(400, r.statusCode(), r.body());
        JsonNode error = JSON.readTree(r.body());
        assertEquals("validation", error.path("error").asText());
        assertEquals(field, error.path("field").asText());
    }

    @Test
    @DisplayName("TC-ENG-124 contract: 501 candidates are refused; an unknown route is a 404")
    void limitsAndRoutes() throws Exception {
        StringBuilder body = new StringBuilder("{\"seats\":1,\"candidates\":[");
        for (int i = 1; i <= 501; i++) {
            body.append(i > 1 ? "," : "").append(candidate(i, 50, "3.0", "2026-11-01T10:00:00+03:00"));
        }
        assertEquals(400, postRaw("/rank", body.append("]}").toString()).statusCode());
        assertEquals(404, postRaw("/does-not-exist", "{}").statusCode());
    }

    // ------------------------------------------------------------------ HTTP helpers

    private static JsonNode post(String path, String body) throws Exception {
        HttpResponse<String> r = postRaw(path, body);
        assertEquals(200, r.statusCode(), r.body());
        return JSON.readTree(r.body());
    }

    private static HttpResponse<String> postRaw(String path, String body) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(BASE + path)).timeout(Duration.ofSeconds(60))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return HTTP.send(HttpRequest.newBuilder(URI.create(BASE + path)).timeout(Duration.ofSeconds(5)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
