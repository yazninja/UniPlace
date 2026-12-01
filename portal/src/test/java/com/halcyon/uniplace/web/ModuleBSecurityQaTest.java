package com.halcyon.uniplace.web;

import com.halcyon.uniplace.domain.Company;
import com.halcyon.uniplace.domain.CompanyStatus;
import com.halcyon.uniplace.domain.Posting;
import com.halcyon.uniplace.domain.Student;
import com.halcyon.uniplace.domain.User;
import com.halcyon.uniplace.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Module B security checks at the web layer: TC-SEC-B01 to TC-SEC-B03 in docs/test-cases.md.
 *
 * <p>These go through the real Spring Security filter chain and controllers (MockMvc), because the defects
 * sit in the controllers and templates, not in the services. Tests tagged {@code known-defect} assert the
 * requirement and fail on the vendor's code. See tests/README.md.
 */
@AutoConfigureMockMvc
class ModuleBSecurityQaTest extends IntegrationTest {

    @Autowired MockMvc mvc;

    Company qtech;
    Company lusail;
    User qtechRecruiter;
    User lusailRecruiter;
    User amal;
    Posting qtechPosting;

    @BeforeEach
    void setUp() {
        qtech = company("QTech Solutions", CompanyStatus.APPROVED);
        lusail = company("Lusail Health Group", CompanyStatus.APPROVED);
        qtechRecruiter = recruiter(qtech);
        lusailRecruiter = recruiter(lusail);
        Student s = student("3.40", List.of("Java", "SQL"));
        amal = studentUser(s);
        qtechPosting = openPosting(qtech, "Backend Developer Intern", List.of("Java", "SQL"), 2);
    }

    @Test
    @DisplayName("TC-SEC-B01 POS-05/USR-05 the edit form of another company's posting is denied")
    void otherCompanyEditFormDenied() throws Exception {
        mvc.perform(get("/recruiter/postings/" + qtechPosting.getId() + "/edit")
                        .with(user(lusailRecruiter.getUsername()).roles("RECRUITER")))
                .andExpect(status().isForbidden());
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-SEC-B02 POS-05/SEC-05 saving another company's posting is denied (defect: saved)")
    void otherCompanyUpdateDenied() throws Exception {
        mvc.perform(post("/recruiter/postings/" + qtechPosting.getId())
                .with(user(lusailRecruiter.getUsername()).roles("RECRUITER")).with(csrf())
                .param("title", "CHANGED BY LUSAIL")
                .param("description", "Edited by another company.")
                .param("requiredSkills", "Java, SQL")
                .param("niceToHaveSkills", "")
                .param("minGpa", "2.00")
                .param("minCredits", "30")
                .param("seats", "2")
                .param("deadline", qtechPosting.getDeadline().toString())
                .param("startDate", qtechPosting.getStartDate().toString())
                .param("endDate", qtechPosting.getEndDate().toString())
                .param("weeklyHours", "40")
                .param("monthlyAllowance", "3000"));

        assertEquals("Backend Developer Intern", postings.findById(qtechPosting.getId()).orElseThrow().getTitle(),
                "SEC-05: a recruiter must not change another company's posting");
    }

    @Test
    @Tag("known-defect")
    @DisplayName("TC-SEC-B03 SEC-07 the company name is escaped on the student postings list (defect: raw HTML)")
    void companyNameEscapedOnPostingList() throws Exception {
        qtech.setName("QTech <img src=x onerror=alert(1)>");
        companies.save(qtech);

        String page = mvc.perform(get("/postings").with(user(amal.getUsername()).roles("STUDENT")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertFalse(page.contains("<img src=x onerror=alert(1)>"), "SEC-07: user-entered text must be escaped");
    }
}
