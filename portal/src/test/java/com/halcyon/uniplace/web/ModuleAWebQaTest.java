package com.halcyon.uniplace.web;

import com.halcyon.uniplace.domain.Application;
import com.halcyon.uniplace.domain.ApplicationState;
import com.halcyon.uniplace.domain.Company;
import com.halcyon.uniplace.domain.CompanyStatus;
import com.halcyon.uniplace.domain.Posting;
import com.halcyon.uniplace.domain.Role;
import com.halcyon.uniplace.domain.Student;
import com.halcyon.uniplace.domain.User;
import com.halcyon.uniplace.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Module A (Users and Students), web level: the TC-USR-*, TC-STU-* and TC-SEC-A* cases of docs/test-cases.md that go
 * through the real Spring Security filter chain and the controllers (MockMvc).
 *
 * Tests tagged known-defect assert what the Requirements say and fail on the vendor's code (see tests/README.md).
 */
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(properties = "logging.level.com.halcyon.uniplace=INFO")
class ModuleAWebQaTest extends IntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired PasswordEncoder encoder;

    // ------------------------------------------------------------------ USR-03 and USR-04: login, lock, logout

    @Test
    @Tag("known-defect")
    @DisplayName("TC-USR-003 USR-03 five failed logins lock the account, whatever letter case is typed (defect: not counted)")
    void failedLoginsWithAnotherLetterCaseStillLock() throws Exception {
        users.save(new User("lock.case", encoder.encode("Password123"), Role.COORDINATOR, "Lock", null));

        for (int i = 0; i < 5; i++) {
            mvc.perform(formLogin("/login").user("Lock.Case").password("wrong"));
        }

        assertNotNull(users.findByUsername("lock.case").orElseThrow().getLockedUntil(),
                "USR-03: 5 consecutive failed logins must lock the account");
    }

    @Test
    @DisplayName("TC-USR-004 USR-03 a locked account refuses even the correct password")
    void lockedAccountRefusesTheCorrectPassword() throws Exception {
        users.save(new User("lock.exact", encoder.encode("Password123"), Role.COORDINATOR, "Lock", null));

        for (int i = 0; i < 5; i++) {
            mvc.perform(formLogin("/login").user("lock.exact").password("wrong"));
        }

        mvc.perform(formLogin("/login").user("lock.exact").password("Password123"))
                .andExpect(redirectedUrl("/login?error=locked"));
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-USR-005 USR-04 after logging out the old session is no longer valid (defect: still valid)")
    void logoutEndsTheSession() throws Exception {
        users.save(new User("logout.user", encoder.encode("Password123"), Role.COORDINATOR, "Logout", null));
        MockHttpSession session = (MockHttpSession) mvc
                .perform(formLogin("/login").user("logout.user").password("Password123"))
                .andReturn().getRequest().getSession();

        mvc.perform(get("/dashboard").session(session)).andExpect(status().isOk());

        // the Log out button of the page posts to /account/logout
        mvc.perform(post("/account/logout").session(session).with(csrf()));

        mvc.perform(get("/dashboard").session(session))
                .andExpect(status().is3xxRedirection());
    }

    // ------------------------------------------------------------------ USR-05: who can see which record

    @Test
    @Tag("known-defect")
    @DisplayName("TC-USR-006 USR-05 a student cannot open another student's application (defect: page is shown)")
    void studentCannotViewAnotherStudentsApplication() throws Exception {
        Application application = someoneElsesApplication();
        User other = studentUser(student("3.10", List.of("Java")));

        mvc.perform(get("/applications/" + application.getId()).with(user(other.getUsername()).roles("STUDENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-USR-007 USR-05 a recruiter of another company cannot open the application (defect: page is shown)")
    void otherCompanysRecruiterCannotViewTheApplication() throws Exception {
        Application application = someoneElsesApplication();
        User recruiter = recruiter(company("Gulf Bank", CompanyStatus.APPROVED));

        mvc.perform(get("/applications/" + application.getId()).with(user(recruiter.getUsername()).roles("RECRUITER")))
                .andExpect(status().isForbidden());
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-USR-008 USR-05 a recruiter cannot download a document of a student who did not apply to the company")
    void recruiterCannotDownloadAnUnrelatedStudentsDocument() throws Exception {
        Student owner = student("3.00", List.of("Java"));
        validDocuments(owner);
        Long documentId = documents.findByStudent(owner).get(0).getId();
        User recruiter = recruiter(company("Gulf Bank", CompanyStatus.APPROVED));

        mvc.perform(get("/documents/" + documentId).with(user(recruiter.getUsername()).roles("RECRUITER")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("TC-USR-009 USR-05 a student cannot download another student's document")
    void studentCannotDownloadAnotherStudentsDocument() throws Exception {
        Student owner = student("3.00", List.of("Java"));
        validDocuments(owner);
        Long documentId = documents.findByStudent(owner).get(0).getId();
        User other = studentUser(student("3.10", List.of("Java")));

        mvc.perform(get("/documents/" + documentId).with(user(other.getUsername()).roles("STUDENT")))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ STU-02: what a student may change

    @Test
    @DisplayName("TC-STU-005 STU-02 a student cannot change the GPA, directly or through the coordinator page")
    void studentCannotChangeAcademicFields() throws Exception {
        Student s = student("3.00", List.of("Java"));
        User account = studentUser(s);

        // the profile form is sent with an extra gpa field
        mvc.perform(post("/student/profile").with(user(account.getUsername()).roles("STUDENT")).with(csrf())
                .param("fullName", "New Name").param("email", "new@students.test").param("skills", "Java")
                .param("gpa", "4.00"));
        assertEquals(0, new BigDecimal("3.00").compareTo(students.findById(s.getId()).orElseThrow().getGpa()));

        // the coordinator page is closed to students
        mvc.perform(post("/coordinator/students/" + s.getId()).with(user(account.getUsername()).roles("STUDENT"))
                        .with(csrf()).param("gpa", "4.00").param("creditsCompleted", "60")
                        .param("priorInternships", "0"))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ SEC-02 and SEC-04: settings page

    @Test
    @Tag("known-defect")
    @DisplayName("TC-SEC-A01 SEC-02 saving Settings without a CSRF token is refused (defect: accepted)")
    void settingsFormNeedsACsrfToken() throws Exception {
        users.save(new User("coord.csrf", encoder.encode("Password123"), Role.COORDINATOR, "Coord", null));

        // control: another coordinator form without a token is refused
        mvc.perform(post("/coordinator/users").with(user("coord.csrf").roles("COORDINATOR"))
                        .param("username", "new.user").param("password", "Password123")
                        .param("role", "COORDINATOR").param("displayName", "New"))
                .andExpect(status().isForbidden());

        // the Settings form without a token
        mvc.perform(post("/coordinator/settings").with(user("coord.csrf").roles("COORDINATOR"))
                        .param("shortlist.threshold", "61"))
                .andExpect(status().isForbidden());
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-SEC-A03 SEC-04 an API key saved in Settings is not written to the log (defect: written in clear)")
    void apiKeyIsNotWrittenToTheLog(CapturedOutput output) throws Exception {
        users.save(new User("coord.log", encoder.encode("Password123"), Role.COORDINATOR, "Coord", null));

        mvc.perform(post("/coordinator/settings").with(user("coord.log").roles("COORDINATOR")).with(csrf())
                .param("ai.apiKey", "sk-test-SECRET1234"));

        assertFalse(output.getAll().contains("sk-test-SECRET1234"),
                "SEC-04: secrets must never be written to the logs");
    }

    // ------------------------------------------------------------------ helper

    /** An application of a student, on a posting of QTech Solutions. */
    private Application someoneElsesApplication() {
        Company qtech = company("QTech Solutions", CompanyStatus.APPROVED);
        Posting posting = openPosting(qtech, "Backend Developer Intern", List.of("Java"), 1);
        Student owner = student("3.00", List.of("Java"));
        return application(owner, posting, ApplicationState.SUBMITTED, 70);
    }
}
