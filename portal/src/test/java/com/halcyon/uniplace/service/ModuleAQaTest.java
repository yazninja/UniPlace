package com.halcyon.uniplace.service;

import com.halcyon.uniplace.domain.DocumentType;
import com.halcyon.uniplace.domain.Role;
import com.halcyon.uniplace.domain.Standing;
import com.halcyon.uniplace.domain.Student;
import com.halcyon.uniplace.domain.User;
import com.halcyon.uniplace.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Module A (Users and Students), service level: the TC-USR-*, TC-STU-* and TC-SEC-A* cases of
 * docs/test-cases.md that do not need the web layer. The web-level cases are in ModuleAWebQaTest.
 *
 * Tests tagged known-defect assert what the Requirements say and fail on the vendor's code (see tests/README.md).
 */
class ModuleAQaTest extends IntegrationTest {

    @Autowired UserService userService;
    @Autowired StudentService studentService;
    @Autowired DocumentService documentService;

    // ------------------------------------------------------------------ USR-02: password rule

    @Test
    @DisplayName("TC-USR-001 USR-02 a new user needs 10 characters including a digit")
    void passwordRuleWhenCreatingAUser() {
        // 9 characters with a digit: too short
        assertThrows(BusinessRuleException.class,
                () -> userService.create("pw.nine", "abcdefgh1", Role.COORDINATOR, "Nine", null, null, null));
        // 10 characters without a digit
        assertThrows(BusinessRuleException.class,
                () -> userService.create("pw.nodigit", "abcdefghij", Role.COORDINATOR, "No digit", null, null, null));
        // 10 characters with a digit: accepted
        User ok = userService.create("pw.ten", "abcdefghi1", Role.COORDINATOR, "Ten", null, null, null);
        assertEquals("pw.ten", ok.getUsername());
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-USR-002 USR-02 changing a password also needs a digit (defect: only the length is checked)")
    void changedPasswordNeedsADigit() {
        User user = userService.create("pw.change", "Password123", Role.COORDINATOR, "Change", null, null, null);
        assertThrows(BusinessRuleException.class,
                () -> userService.changePassword(user, "Password123", "abcdefghij"),
                "USR-02: the rule applies when any user changes their password");
    }

    // ------------------------------------------------------------------ STU-01: student record

    @Test
    @DisplayName("TC-STU-001 STU-01 the student number has exactly 8 digits and is unique")
    void studentNumberRule() {
        assertThrows(BusinessRuleException.class, () -> newStudent("2099000", "3.00", 60));
        assertThrows(BusinessRuleException.class, () -> newStudent("209900001", "3.00", 60));
        Student s = newStudent("20990001", "3.00", 60);
        assertEquals("20990001", s.getStudentNumber());
        assertThrows(BusinessRuleException.class, () -> newStudent("20990001", "3.00", 60));
    }

    @Test
    @DisplayName("TC-STU-002 STU-01 GPA is 0.00 to 4.00 and credits are 0 to 140")
    void gpaAndCreditsBoundaries() {
        newStudent("20990011", "0.00", 0);
        newStudent("20990012", "4.00", 140);
        assertThrows(BusinessRuleException.class, () -> newStudent("20990013", "-0.01", 60));
        assertThrows(BusinessRuleException.class, () -> newStudent("20990014", "4.01", 60));
        assertThrows(BusinessRuleException.class, () -> newStudent("20990015", "3.00", -1));
        assertThrows(BusinessRuleException.class, () -> newStudent("20990016", "3.00", 141));
    }

    // ------------------------------------------------------------------ STU-03: standing

    @Test
    @DisplayName("TC-STU-003 STU-03 a new student with GPA 1.99 is PROBATION and with 2.00 is GOOD")
    void standingWhenTheStudentIsCreated() {
        assertEquals(Standing.PROBATION, newStudent("20990021", "1.99", 60).getStanding());
        assertEquals(Standing.GOOD, newStudent("20990022", "2.00", 60).getStanding());
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-STU-004 STU-03 standing is recomputed when the GPA is updated (defect: it is not)")
    void standingIsRecomputedWhenTheGpaChanges() {
        Student s = student("3.40", List.of("Java"));

        studentService.updateAcademicRecord(s.getId(), new BigDecimal("1.50"), 60, 0, null);
        assertEquals(Standing.PROBATION, students.findById(s.getId()).orElseThrow().getStanding(),
                "STU-03: GPA below 2.00 means PROBATION");

        studentService.updateAcademicRecord(s.getId(), new BigDecimal("3.00"), 60, 0, null);
        assertEquals(Standing.GOOD, students.findById(s.getId()).orElseThrow().getStanding(),
                "STU-03: GPA of 2.00 or more means GOOD");
    }

    // ------------------------------------------------------------------ STU-04 and APP-04: documents

    @Test
    @Tag("known-defect")
    @DisplayName("TC-STU-006 STU-04 a document uploaded now is used by the next eligibility check (defect: old list)")
    void uploadedDocumentReachesTheEligibilityCheck() {
        Student s = student("3.00", List.of("Java"));
        assertEquals(0, documentService.forEligibility(s).size());

        MockMultipartFile cv = new MockMultipartFile("file", "cv.pdf", "application/pdf", "%PDF-1.4 test".getBytes());
        documentService.upload(s, DocumentType.CV, cv, null);

        assertEquals(1, documentService.forEligibility(s).size(),
                "APP-04: the eligibility check must see the CV the student has just uploaded");
    }

    // ------------------------------------------------------------------ non-functional (configuration and hashes)

    @Test
    @DisplayName("TC-USR-010 USR-04 the session timeout is set to 30 minutes")
    void sessionTimeoutIsThirtyMinutes() throws Exception {
        String properties = Files.readString(Path.of("src/main/resources/application.properties"));
        assertTrue(properties.contains("server.servlet.session.timeout=30m"));
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-SEC-A02 SEC-03 error pages do not show stack traces (defect: configured to show them)")
    void errorPagesHideInternalDetails() throws Exception {
        String properties = Files.readString(Path.of("src/main/resources/application.properties"));
        assertFalse(properties.contains("server.error.include-stacktrace=always"),
                "SEC-03: the error page must not show a stack trace");
        assertFalse(properties.contains("server.error.include-exception=true"),
                "SEC-03: the error page must not show class names");
    }

    @Test
    @DisplayName("TC-SEC-A04 SEC-01 the same password gives two different salted hashes")
    void passwordHashesAreSalted() {
        User first = userService.create("hash.one", "Password123", Role.COORDINATOR, "One", null, null, null);
        User second = userService.create("hash.two", "Password123", Role.COORDINATOR, "Two", null, null, null);
        assertTrue(first.getPasswordHash().startsWith("$2"));
        assertNotEquals(first.getPasswordHash(), second.getPasswordHash());
    }

    // ------------------------------------------------------------------ helper

    private Student newStudent(String number, String gpa, int credits) {
        return studentService.create(number, "Test Student", "test@students.test", "BSc Information Systems",
                new BigDecimal(gpa), credits, 0);
    }
}
