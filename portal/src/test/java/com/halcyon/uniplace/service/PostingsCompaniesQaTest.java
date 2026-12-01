package com.halcyon.uniplace.service;

import com.halcyon.uniplace.domain.Company;
import com.halcyon.uniplace.domain.CompanyStatus;
import com.halcyon.uniplace.domain.Posting;
import com.halcyon.uniplace.domain.PostingStatus;
import com.halcyon.uniplace.domain.User;
import com.halcyon.uniplace.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Module B (Companies and Postings): QA test cases TC-POS-* and TC-COM-* from docs/test-cases.md.
 *
 * <p>White-box tests at service level, designed from the requirements with boundary value analysis,
 * equivalence partitioning and decision tables. Tests tagged {@code known-defect} assert the requirement and
 * fail on the vendor's code; each one names the defect it demonstrates. See tests/README.md.
 */
class PostingsCompaniesQaTest extends IntegrationTest {

    @Autowired PostingService postingService;
    @Autowired CompanyService companyService;

    Company qtech;
    User qtechRecruiter;

    @BeforeEach
    void setUp() {
        qtech = company("QTech Solutions", CompanyStatus.APPROVED);
        qtechRecruiter = recruiter(qtech);
    }

    /** A posting form that satisfies every POS-01 and POS-02 rule; each test changes one field. */
    private PostingForm validForm() {
        PostingForm f = new PostingForm();
        f.setTitle("Backend Developer Intern");
        f.setDescription("Build and test REST services with the platform team.");
        f.setRequiredSkills("Java, SQL");
        f.setNiceToHaveSkills("Docker");
        f.setMinGpa(new BigDecimal("2.00"));
        f.setMinCredits(45);
        f.setSeats(2);
        f.setDeadline(today().plusDays(10));
        f.setStartDate(today().plusDays(30));
        f.setEndDate(today().plusDays(30).plusMonths(3));
        f.setWeeklyHours(40);
        f.setMonthlyAllowance(new BigDecimal("3000"));
        return f;
    }

    // ------------------------------------------------------------------ POS-01: field domains (BVA)

    @ParameterizedTest(name = "TC-POS-001 seats = {0} accepted: {1}")
    @CsvSource({"0,false", "1,true", "20,true", "21,false"})
    @DisplayName("TC-POS-001 POS-01 seats must be between 1 and 20")
    void seatsBoundaries(int seats, boolean accepted) {
        PostingForm f = validForm();
        f.setSeats(seats);
        assertOutcome(accepted, f);
    }

    @ParameterizedTest(name = "TC-POS-002 weekly hours = {0} accepted: {1}")
    @CsvSource({"9,false", "10,true", "40,true", "41,false"})
    @DisplayName("TC-POS-002 POS-01 weekly hours must be between 10 and 40")
    void weeklyHoursBoundaries(int hours, boolean accepted) {
        PostingForm f = validForm();
        f.setWeeklyHours(hours);
        assertOutcome(accepted, f);
    }

    @ParameterizedTest(name = "TC-POS-003 monthly allowance = {0} accepted: {1}")
    @CsvSource({"-0.01,false", "0,true", "5000,true", "5000.01,false"})
    @DisplayName("TC-POS-003 POS-01 monthly allowance must be between 0 and 5,000")
    void allowanceBoundaries(String allowance, boolean accepted) {
        PostingForm f = validForm();
        f.setMonthlyAllowance(new BigDecimal(allowance));
        assertOutcome(accepted, f);
    }

    @Test
    @DisplayName("TC-POS-004 POS-01 a posting needs at least one required skill")
    void requiredSkillIsMandatory() {
        PostingForm f = validForm();
        f.setRequiredSkills(" , ");
        assertThrows(BusinessRuleException.class, () -> postingService.create(qtechRecruiter, f));
    }

    // ------------------------------------------------------------------ POS-02: dates (BVA)

    @Test
    @DisplayName("TC-POS-005 POS-02 the deadline is today or later")
    void deadlineTodayOrLater() {
        PostingForm today = validForm();
        today.setDeadline(today());
        assertDoesNotThrow(() -> postingService.create(qtechRecruiter, today));

        PostingForm yesterday = validForm();
        yesterday.setDeadline(today().minusDays(1));
        assertThrows(BusinessRuleException.class, () -> postingService.create(qtechRecruiter, yesterday));
    }

    @Test
    @DisplayName("TC-POS-006 POS-02 the start date is after the deadline")
    void startAfterDeadline() {
        PostingForm sameDay = validForm();
        sameDay.setStartDate(sameDay.getDeadline());
        sameDay.setEndDate(sameDay.getDeadline().plusMonths(2));
        assertThrows(BusinessRuleException.class, () -> postingService.create(qtechRecruiter, sameDay));

        PostingForm nextDay = validForm();
        nextDay.setStartDate(nextDay.getDeadline().plusDays(1));
        nextDay.setEndDate(nextDay.getStartDate().plusMonths(2));
        assertDoesNotThrow(() -> postingService.create(qtechRecruiter, nextDay));
    }

    @ParameterizedTest(name = "TC-POS-007 end = start + {0} days accepted: {1}")
    @CsvSource({"27,false", "28,true"})
    @DisplayName("TC-POS-007 POS-02 the internship lasts at least 4 weeks")
    void minimumDuration(int days, boolean accepted) {
        PostingForm f = validForm();
        f.setEndDate(f.getStartDate().plusDays(days));
        assertOutcome(accepted, f);
    }

    @ParameterizedTest(name = "TC-POS-008 end = start + 6 months + {0} days accepted: {1}")
    @CsvSource({"0,true", "1,false"})
    @DisplayName("TC-POS-008 POS-02 the internship lasts at most 6 months")
    void maximumDuration(int extraDays, boolean accepted) {
        PostingForm f = validForm();
        f.setEndDate(f.getStartDate().plusMonths(6).plusDays(extraDays));
        assertOutcome(accepted, f);
    }

    // ------------------------------------------------------------------ POS-03, POS-04, COM-02: lifecycle

    @Test
    @DisplayName("TC-POS-009 POS-03/COM-02 a draft is published only by an APPROVED company")
    void publishRequiresApprovedCompany() {
        Posting approved = postingService.create(qtechRecruiter, validForm());
        assertEquals(PostingStatus.DRAFT, approved.getStatus());
        assertEquals(PostingStatus.OPEN, postingService.publish(approved.getId()).getStatus());

        Company pending = company("Desert Bloom Media", CompanyStatus.PENDING);
        Posting draft = postingService.create(recruiter(pending), validForm());
        assertThrows(BusinessRuleException.class, () -> postingService.publish(draft.getId()));
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-POS-010 POS-04 applications are accepted on the deadline day (defect: refused)")
    void deadlineDayIsInclusive() {
        Posting p = openPosting(qtech, "QA Automation Intern", List.of("Java"), 1);
        p.setDeadline(today());
        postings.save(p);

        assertTrue(postingService.acceptsApplications(p, today()), "POS-04: accepted until 23:59 on the deadline");
        assertFalse(postingService.acceptsApplications(p, today().plusDays(1)), "closed the day after");
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-POS-011 POS-06 search by company is sorted by deadline, earliest first (defect: id order)")
    void companySearchSortedByDeadline() {
        Posting later = openPosting(qtech, "Backend Developer Intern", List.of("Java"), 1);
        later.setDeadline(today().plusDays(14));
        postings.save(later);
        Posting sooner = openPosting(qtech, "QA Automation Intern", List.of("Java"), 1);
        sooner.setDeadline(today().plusDays(1));
        postings.save(sooner);

        List<String> titles = postingService.search(null, qtech.getId(), null).stream().map(Posting::getTitle).toList();

        assertEquals(List.of("QA Automation Intern", "Backend Developer Intern"), titles);
    }

    @Test
    @DisplayName("TC-POS-012 POS-06 search by skill ignores case and filters by minimum allowance")
    void searchBySkillAndAllowance() {
        Posting java = openPosting(qtech, "Backend Developer Intern", List.of("Java"), 1);
        java.setMonthlyAllowance(new BigDecimal("3500"));
        postings.save(java);
        Posting python = openPosting(qtech, "Data Intern", List.of("Python"), 1);
        python.setMonthlyAllowance(new BigDecimal("2000"));
        postings.save(python);

        assertEquals(List.of("Backend Developer Intern"),
                postingService.search("  jAvA ", null, null).stream().map(Posting::getTitle).toList());
        assertEquals(List.of("Backend Developer Intern"),
                postingService.search(null, null, new BigDecimal("3000")).stream().map(Posting::getTitle).toList());
    }

    @Test
    @DisplayName("TC-POS-013 POS-07/COM-02 visibility: recently closed shown, suspended company hidden")
    void visibilityToStudents() {
        Posting closed = openPosting(qtech, "Closed Intern", List.of("Java"), 1);
        closed.setStatus(PostingStatus.CLOSED);
        closed.setDeadline(today().minusDays(3));
        assertTrue(postingService.visibleToStudents(closed, today()), "POS-07: recently closed stays visible");

        Posting open = openPosting(qtech, "Open Intern", List.of("Java"), 1);
        qtech.setStatus(CompanyStatus.SUSPENDED);
        assertFalse(postingService.visibleToStudents(open, today()), "COM-02: suspended company's postings hidden");
    }

    // ------------------------------------------------------------------ COM-01, COM-03: companies

    @Test
    @DisplayName("TC-COM-001 COM-01 a newly registered company is PENDING")
    void newCompanyIsPending() {
        User newcomer = recruiter(null);
        Company c = companyService.register(newcomer, "Lusail Robotics", "Technology", "jobs@lusail-robotics.qa");
        assertEquals(CompanyStatus.PENDING, c.getStatus());
    }

    @ParameterizedTest(name = "TC-COM-002 register \"{0}\" when \"QTech Solutions\" exists")
    @CsvSource(delimiter = '|', value = {"qtech solutions", "  QTECH SOLUTIONS  ", "QTech Solutions"})
    @DisplayName("TC-COM-002 COM-03 registration refuses a name equal ignoring case and spaces")
    void registrationNameIsUnique(String name) {
        assertThrows(BusinessRuleException.class,
                () -> companyService.register(recruiter(null), name, "Technology", "a@b.qa"));
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-COM-003 COM-03 renaming refuses a name equal ignoring case and spaces (defect: accepted)")
    void renameNameIsUnique() {
        Company pearl = company("Pearl Logistics", CompanyStatus.APPROVED);
        User pearlRecruiter = recruiter(pearl);

        assertThrows(BusinessRuleException.class,
                () -> companyService.update(pearlRecruiter, "  QTECH SOLUTIONS ", "Logistics", "jobs@pearl.qa"));
    }

    @Test
    @DisplayName("TC-COM-004 COM-01 only an APPROVED company can be suspended")
    void suspendOnlyApproved() {
        Company pending = company("Desert Bloom Media", CompanyStatus.PENDING);
        assertThrows(BusinessRuleException.class, () -> companyService.suspend(pending.getId()));

        companyService.suspend(qtech.getId());
        assertEquals(CompanyStatus.SUSPENDED, companies.findById(qtech.getId()).orElseThrow().getStatus());
    }

    private void assertOutcome(boolean accepted, PostingForm f) {
        if (accepted) {
            assertDoesNotThrow(() -> postingService.create(qtechRecruiter, f));
        } else {
            assertThrows(BusinessRuleException.class, () -> postingService.create(qtechRecruiter, f));
        }
    }
}
