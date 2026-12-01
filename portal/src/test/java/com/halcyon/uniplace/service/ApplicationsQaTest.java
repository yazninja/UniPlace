package com.halcyon.uniplace.service;

import com.halcyon.uniplace.domain.Application;
import com.halcyon.uniplace.domain.ApplicationState;
import com.halcyon.uniplace.domain.Company;
import com.halcyon.uniplace.domain.CompanyStatus;
import com.halcyon.uniplace.domain.Posting;
import com.halcyon.uniplace.domain.PostingStatus;
import com.halcyon.uniplace.domain.Standing;
import com.halcyon.uniplace.domain.Student;
import com.halcyon.uniplace.domain.User;
import com.halcyon.uniplace.engine.EngineClient;
import com.halcyon.uniplace.engine.EngineDtos.EligibilityRequest;
import com.halcyon.uniplace.engine.EngineDtos.EligibilityResult;
import com.halcyon.uniplace.engine.EngineDtos.MatchResult;
import com.halcyon.uniplace.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Module B (Applications): QA test cases TC-APP-* from docs/test-cases.md.
 *
 * <p>White-box tests of {@link ApplicationService} with the Engine replaced by a Mockito mock, so that each
 * Portal rule is tested in isolation (the Engine itself is tested black-box in EngineApiTest). Tests tagged
 * {@code known-defect} assert the requirement and fail on the vendor's code. See tests/README.md.
 */
class ApplicationsQaTest extends IntegrationTest {

    /** 152 characters, inside the 100 to 2,000 range of APP-01. */
    static final String LETTER = "I am applying because this internship matches my studies and the skills I practised "
            + "in coursework projects, and I want to learn from an experienced team.";

    @Autowired ApplicationService service;
    @Autowired SettingsService settings;
    @MockBean EngineClient engine;

    Company company;
    User recruiter;

    @BeforeEach
    void setUp() {
        company = company("QTech Solutions", CompanyStatus.APPROVED);
        recruiter = recruiter(company);
        when(engine.checkEligibility(any())).thenReturn(EligibilityResult.ok());
        when(engine.match(any())).thenReturn(new MatchResult(70, List.of("Java"), List.of(), List.of()));
    }

    private User applicant(String gpa) {
        Student s = student(gpa, List.of("Java", "SQL"));
        validDocuments(s);
        return studentUser(s);
    }

    private Posting posting(String title) {
        return openPosting(company, title, List.of("Java"), 2);
    }

    // ------------------------------------------------------------------ APP-01: letter length (BVA)

    @ParameterizedTest(name = "TC-APP-001 letter of {0} characters is refused")
    @ValueSource(ints = {99, 2001})
    @DisplayName("TC-APP-001 APP-01 letters outside 100 to 2,000 characters are refused")
    void letterOutsideRange(int length) {
        User amal = applicant("3.20");
        Posting p = posting("Backend Developer Intern");
        assertThrows(BusinessRuleException.class, () -> service.submit(amal, p.getId(), "x".repeat(length)));
    }

    @ParameterizedTest(name = "TC-APP-002 letter of {0} characters is accepted")
    @ValueSource(ints = {100, 2000})
    @DisplayName("TC-APP-002 APP-01 letters of exactly 100 and 2,000 characters are accepted")
    void letterOnBoundaries(int length) {
        User amal = applicant("3.20");
        Posting p = posting("Backend Developer Intern");
        assertEquals(ApplicationState.SUBMITTED, service.submit(amal, p.getId(), "x".repeat(length)).getState());
    }

    @Test
    @DisplayName("TC-APP-003 APP-01 a DRAFT posting does not accept applications")
    void draftPostingRefused() {
        User amal = applicant("3.20");
        Posting p = posting("Draft Intern");
        p.setStatus(PostingStatus.DRAFT);
        postings.save(p);
        assertThrows(BusinessRuleException.class, () -> service.submit(amal, p.getId(), LETTER));
    }

    // ------------------------------------------------------------------ APP-02: active limits

    @Test
    @DisplayName("TC-APP-004 APP-02 a GOOD-standing student may hold 5 active applications, not 6")
    void goodStandingLimit() {
        User amal = applicant("3.20");
        for (int i = 1; i <= 5; i++) {
            service.submit(amal, posting("Posting " + i).getId(), LETTER);
        }
        Posting sixth = posting("Posting 6");
        assertThrows(BusinessRuleException.class, () -> service.submit(amal, sixth.getId(), LETTER));
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-APP-005 APP-02 a PROBATION student may hold only 2 active applications (defect: 5)")
    void probationLimit() {
        User omar = applicant("1.85");
        assertEquals(Standing.PROBATION, omar.getStudent().getStanding());
        service.submit(omar, posting("Posting 1").getId(), LETTER);
        service.submit(omar, posting("Posting 2").getId(), LETTER);

        Posting third = posting("Posting 3");
        assertThrows(BusinessRuleException.class, () -> service.submit(omar, third.getId(), LETTER),
                "APP-02: the PROBATION limit is " + settings.maxActiveProbation());
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-APP-006 APP-02 WITHDRAWN applications do not count as active (defect: they do)")
    void withdrawnNotCounted() {
        User amal = applicant("3.20");
        application(amal.getStudent(), posting("Old posting"), ApplicationState.WITHDRAWN, 70);

        assertEquals(0, service.countActive(amal.getStudent()));
    }

    // ------------------------------------------------------------------ APP-03: one active per posting

    @Test
    @DisplayName("TC-APP-007 APP-03 a second active application to the same posting is refused")
    void duplicateActiveRefused() {
        User amal = applicant("3.20");
        Posting p = posting("Backend Developer Intern");
        service.submit(amal, p.getId(), LETTER);
        assertThrows(BusinessRuleException.class, () -> service.submit(amal, p.getId(), LETTER));
    }

    @Test
    @DisplayName("TC-APP-008 APP-03 re-applying after WITHDRAWN is allowed")
    void reapplyAfterWithdrawn() {
        User amal = applicant("3.20");
        Posting p = posting("Backend Developer Intern");
        Application first = service.submit(amal, p.getId(), LETTER);
        service.withdraw(amal, first.getId());
        assertDoesNotThrow(() -> service.submit(amal, p.getId(), LETTER));
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-APP-009 APP-03 re-applying after REJECTED is allowed (defect: refused)")
    void reapplyAfterRejected() {
        User amal = applicant("3.20");
        Posting p = posting("Backend Developer Intern");
        Application first = service.submit(amal, p.getId(), LETTER);
        service.reject(recruiter, first.getId());
        assertDoesNotThrow(() -> service.submit(amal, p.getId(), LETTER));
    }

    // ------------------------------------------------------------------ APP-04: Portal -> Engine eligibility

    @Test
    @Tag("known-defect")
    @DisplayName("TC-APP-010 APP-04/POS-01 the eligibility request carries the posting's minimum GPA (defect: Settings default)")
    void eligibilityUsesPostingMinimumGpa() {
        User omar = applicant("1.85");
        Posting p = posting("Supply Chain Intern");
        p.setMinGpa(new BigDecimal("1.50"));
        postings.save(p);

        service.submit(omar, p.getId(), LETTER);

        ArgumentCaptor<EligibilityRequest> sent = ArgumentCaptor.forClass(EligibilityRequest.class);
        verify(engine).checkEligibility(sent.capture());
        assertEquals(0, new BigDecimal("1.50").compareTo(sent.getValue().minGpa),
                "minGpa sent to the Engine was " + sent.getValue().minGpa);
    }

    @Test
    @DisplayName("TC-APP-011 APP-04 an ineligible student is refused and every Engine reason is kept")
    void ineligibleRefusedWithReasons() {
        when(engine.checkEligibility(any())).thenReturn(
                new EligibilityResult(false, List.of("GPA 1.85 is below 2.00", "Transcript expired")));
        User omar = applicant("1.85");
        Posting p = posting("Backend Developer Intern");

        NotEligibleException ex = assertThrows(NotEligibleException.class,
                () -> service.submit(omar, p.getId(), LETTER));
        assertEquals(2, ex.getReasons().size());
        assertEquals(0, applications.count());
    }

    // ------------------------------------------------------------------ APP-06, APP-07, APP-08, COM-02: states

    @Test
    @DisplayName("TC-APP-012 APP-07 a score below the threshold needs a justification, recorded in the audit")
    void shortlistBelowThresholdNeedsJustification() {
        User amal = applicant("3.20");
        Application a = application(amal.getStudent(), posting("Backend Developer Intern"),
                ApplicationState.SUBMITTED, settings.shortlistThreshold() - 1);
        assertThrows(BusinessRuleException.class, () -> service.shortlist(recruiter, a.getId(), " "));
        assertEquals(ApplicationState.SHORTLISTED,
                service.shortlist(recruiter, a.getId(), "Strong portfolio").getState());
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-APP-013 APP-07 a score equal to the threshold is shortlisted without justification (defect: refused)")
    void shortlistAtThreshold() {
        User amal = applicant("3.20");
        Application a = application(amal.getStudent(), posting("Backend Developer Intern"),
                ApplicationState.SUBMITTED, settings.shortlistThreshold());
        assertDoesNotThrow(() -> service.shortlist(recruiter, a.getId(), null),
                "APP-07: a score at least the threshold needs no justification");
        assertEquals(ApplicationState.SHORTLISTED, applications.findById(a.getId()).orElseThrow().getState());
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-APP-014 APP-08/APP-06 an ACCEPTED application cannot be withdrawn (defect: withdrawn)")
    void acceptedCannotBeWithdrawn() {
        User amal = applicant("3.20");
        Application a = application(amal.getStudent(), posting("Software Support Intern"), ApplicationState.ACCEPTED, 70);
        assertThrows(BusinessRuleException.class, () -> service.withdraw(amal, a.getId()));
        assertEquals(ApplicationState.ACCEPTED, applications.findById(a.getId()).orElseThrow().getState());
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-COM-005 COM-02 applications of a SUSPENDED company are frozen (defect: shortlisted)")
    void suspendedCompanyFrozen() {
        User omar = applicant("3.20");
        Application a = application(omar.getStudent(), posting("Customer Experience Intern"),
                ApplicationState.SUBMITTED, 70);
        company.setStatus(CompanyStatus.SUSPENDED);
        companies.save(company);

        assertThrows(BusinessRuleException.class, () -> service.shortlist(recruiter, a.getId(), null));
    }

    @Test
    @DisplayName("TC-APP-015 USR-05 a recruiter of another company cannot shortlist the application")
    void otherRecruiterForbidden() {
        User amal = applicant("3.20");
        Application a = application(amal.getStudent(), posting("Backend Developer Intern"), ApplicationState.SUBMITTED, 70);
        User other = recruiter(company("Gulf Bank", CompanyStatus.APPROVED));
        assertThrows(ForbiddenException.class, () -> service.shortlist(other, a.getId(), null));
    }
}
