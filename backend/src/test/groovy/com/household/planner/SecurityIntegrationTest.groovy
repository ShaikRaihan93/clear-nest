package com.household.planner

import com.fasterxml.jackson.databind.*
import java.time.LocalDate
import org.junit.jupiter.api.*
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.*
import org.springframework.mock.web.MockHttpSession
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.crypto.password.PasswordEncoder
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*
import static org.assertj.core.api.Assertions.*

@SpringBootTest(properties=["app.setup-token=test-setup-key-at-least-thirty-two-characters","spring.datasource.url=jdbc:h2:mem:security;MODE=MySQL;DB_CLOSE_DELAY=-1"])
@AutoConfigureMockMvc @ActiveProfiles("test")
class SecurityIntegrationTest {
    @Autowired MockMvc mvc
    @Autowired ObjectMapper json
    @Autowired JdbcTemplate jdbc
    @Autowired UserRepository users
    @Autowired PasswordEncoder encoder
    @BeforeEach void clear(){jdbc.update("DELETE FROM admin_audit");jdbc.update("DELETE FROM payments");jdbc.update("DELETE FROM loans");jdbc.update("DELETE FROM app_users");}
    MockHttpSession setup() throws Exception {
        return (MockHttpSession)mvc.perform(post("/api/auth/setup").with(csrf()).contentType("application/json").content("""
            {"setupToken":"test-setup-key-at-least-thirty-two-characters","displayName":"Admin","email":"admin@example.com","password":"AdminPassword123!"}
            """)).andExpect(status().isCreated()).andExpect(jsonPath('$.role').value("ADMIN")).andReturn().getRequest().getSession(false)
    }
    MockHttpSession register(String email) throws Exception {
        return (MockHttpSession)mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json").content("{\"displayName\":\"Test person\",\"email\":\""+email+"\",\"password\":\"UserPassword123!\"}"))
            .andExpect(status().isCreated()).andExpect(jsonPath('$.role').value("USER")).andReturn().getRequest().getSession(false)
    }
    String loanBody(){return """
        {"name":"Private home","lender":"SBI","category":"HOME","principal":1000000,"annualRate":8.5,"termMonths":240,"openingDate":"%s","firstPaymentDate":"%s","interestMethod":"DAILY","reminderDays":3}
        """.formatted(LocalDate.now(),LocalDate.now().plusMonths(1));}
    long loan(MockHttpSession session) throws Exception {
        def r=mvc.perform(post("/api/loans").session(session).with(csrf()).contentType("application/json").content(loanBody())).andExpect(status().isCreated()).andReturn()
        return json.readTree(r.getResponse().getContentAsString()).path("loan").path("id").asLong()
    }
    @Test void setupCannotBeTakenOverAndPasswordsAreHashed() throws Exception {
        mvc.perform(get("/api/auth/status")).andExpect(jsonPath('$.setupRequired').value(true))
        mvc.perform(post("/api/auth/setup").with(csrf()).contentType("application/json").content("{\"setupToken\":\"wrong\",\"displayName\":\"X\",\"email\":\"x@example.com\",\"password\":\"LongPassword123\"}")).andExpect(status().isForbidden())
        setup()
        def admin=users.findByEmail("admin@example.com").orElseThrow()
        assertThat(admin.passwordHash).isNotEqualTo("AdminPassword123!");assertThat(encoder.matches("AdminPassword123!",admin.passwordHash)).isTrue()
        mvc.perform(post("/api/auth/setup").with(csrf()).contentType("application/json").content("{\"setupToken\":\"test-setup-key-at-least-thirty-two-characters\",\"displayName\":\"X\",\"email\":\"x@example.com\",\"password\":\"LongPassword123\"}")).andExpect(status().isConflict())
    }
    @Test void unauthorizedAndCsrfProtectionAndLogout() throws Exception {
        mvc.perform(get("/api/loans")).andExpect(status().isUnauthorized())
        mvc.perform(post("/api/auth/login").contentType("application/json").content("{\"email\":\"a@example.com\",\"password\":\"x\"}")).andExpect(status().isForbidden())
        def admin=setup()
        mvc.perform(get("/api/auth/me").session(admin)).andExpect(status().isOk()).andExpect(jsonPath('$.email').value("admin@example.com")).andExpect(jsonPath('$.passwordHash').doesNotExist())
        mvc.perform(post("/api/auth/logout").session(admin).with(csrf())).andExpect(status().isNoContent())
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized())
        mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json").content("{\"email\":\"ADMIN@EXAMPLE.COM\",\"password\":\"AdminPassword123!\"}")).andExpect(status().isOk())
        mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json").content("{\"email\":\"admin@example.com\",\"password\":\"incorrect\"}")).andExpect(status().isUnauthorized())
    }
    @Test void everyLoanOperationChecksOwnershipIncludingAdmin() throws Exception {
        def admin=setup();def alice=register("alice@example.com");def bob=register("bob@example.com");long id=loan(alice)
        mvc.perform(get("/api/loans").session(bob)).andExpect(jsonPath('$.length()').value(0))
        mvc.perform(get("/api/loans").session(admin)).andExpect(jsonPath('$.length()').value(0))
        for(def other:[bob, admin]){
            mvc.perform(delete("/api/loans/"+id).session(other).with(csrf())).andExpect(status().isNotFound())
            mvc.perform(put("/api/loans/"+id).session(other).with(csrf()).contentType("application/json").content(loanBody())).andExpect(status().isNotFound())
            mvc.perform(post("/api/loans/"+id+"/scenarios").session(other).with(csrf()).contentType("application/json").content("{\"oneTime\":1,\"monthlyExtra\":1}")).andExpect(status().isNotFound())
            mvc.perform(post("/api/loans/"+id+"/target-plan").session(other).with(csrf()).contentType("application/json").content("{\"targetDate\":\""+LocalDate.now().plusYears(5)+"\"}")).andExpect(status().isNotFound())
            mvc.perform(put("/api/loans/"+id+"/goal").session(other).with(csrf()).contentType("application/json").content("{\"targetDate\":\""+LocalDate.now().plusYears(5)+"\"}")).andExpect(status().isNotFound())
            mvc.perform(post("/api/loans/"+id+"/payments").session(other).with(csrf()).contentType("application/json").content("{\"type\":\"EXTRA\",\"amount\":1,\"paidOn\":\""+LocalDate.now()+"\",\"note\":\"\"}")).andExpect(status().isNotFound())
            mvc.perform(delete("/api/loans/"+id+"/payments/1").session(other).with(csrf())).andExpect(status().isNotFound())
        }
        mvc.perform(get("/api/admin/dashboard").session(bob)).andExpect(status().isForbidden())
    }
    @Test void adminChangesApplyToExistingSessionsAndAreAudited() throws Exception {
        def admin=setup();def user=register("person@example.com");long id=users.findByEmail("person@example.com").orElseThrow().id
        mvc.perform(patch("/api/admin/users/"+id).session(admin).with(csrf()).contentType("application/json").content("{\"enabled\":true,\"role\":\"ADMIN\"}")).andExpect(status().isOk())
        mvc.perform(get("/api/admin/dashboard").session(user)).andExpect(status().isOk())
        mvc.perform(patch("/api/admin/users/"+id).session(admin).with(csrf()).contentType("application/json").content("{\"enabled\":false,\"role\":\"USER\"}")).andExpect(status().isOk())
        mvc.perform(get("/api/loans").session(user)).andExpect(status().isUnauthorized())
        long own=users.findByEmail("admin@example.com").orElseThrow().id
        mvc.perform(patch("/api/admin/users/"+own).session(admin).with(csrf()).contentType("application/json").content("{\"enabled\":false,\"role\":\"USER\"}")).andExpect(status().isBadRequest())
        mvc.perform(get("/api/admin/dashboard").session(admin)).andExpect(jsonPath('$.audit.length()').value(2))
    }
    @Test void editPreservesHistoryAndGoalSuggestionsMeetDeadline() throws Exception {
        setup();def user=register("planner@example.com");long id=loan(user);String target=LocalDate.now().plusYears(5).toString()
        def response=mvc.perform(post("/api/loans/"+id+"/target-plan").session(user).with(csrf()).contentType("application/json").content("{\"targetDate\":\""+target+"\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath('$.onTrack').value(false)).andReturn()
        def plan=json.readTree(response.getResponse().getContentAsString())
        assertThat(plan.path("monthlyPlan").path("payoffDate").asText()).isLessThanOrEqualTo(target)
        assertThat(plan.path("oneTimePlan").path("payoffDate").asText()).isLessThanOrEqualTo(target)
        assertThat(plan.path("monthlyExtra").decimalValue()).isPositive()
        mvc.perform(put("/api/loans/"+id+"/goal").session(user).with(csrf()).contentType("application/json").content("{\"targetDate\":\""+target+"\"}")).andExpect(status().isOk()).andExpect(jsonPath('$.loan.targetDate').value(target))
        mvc.perform(put("/api/loans/"+id).session(user).with(csrf()).contentType("application/json").content(loanBody().replace("Private home","Edited home"))).andExpect(status().isOk()).andExpect(jsonPath('$.loan.name').value("Edited home"))
        mvc.perform(post("/api/loans/"+id+"/payments").session(user).with(csrf()).contentType("application/json").content("{\"type\":\"EXTRA\",\"amount\":10000,\"paidOn\":\""+LocalDate.now()+"\",\"note\":\"\"}")).andExpect(status().isCreated())
        mvc.perform(put("/api/loans/"+id).session(user).with(csrf()).contentType("application/json").content(loanBody().replace("1000000","2000000"))).andExpect(status().isBadRequest())
        mvc.perform(put("/api/loans/"+id).session(user).with(csrf()).contentType("application/json").content(loanBody().replace("Private home","Safe rename"))).andExpect(status().isOk()).andExpect(jsonPath('$.balance').value(990000))
    }
}
