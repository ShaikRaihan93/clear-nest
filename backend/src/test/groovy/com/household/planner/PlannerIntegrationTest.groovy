package com.household.planner

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.BeforeEach
import org.springframework.security.test.context.support.WithMockUser
import org.springframework.security.crypto.password.PasswordEncoder
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import com.fasterxml.jackson.databind.ObjectMapper
import java.time.LocalDate
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*
import static org.assertj.core.api.Assertions.*

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test") @WithMockUser(username="planner-test@example.com")
class PlannerIntegrationTest {
    @Autowired MockMvc mvc
    @Autowired ObjectMapper json
    @Autowired UserRepository users
    @Autowired PasswordEncoder encoder
    @BeforeEach void account(){
        if(users.findByEmail("planner-test@example.com").isEmpty()){
            def u=new AppUser();u.displayName="Planner test";u.email="planner-test@example.com";u.passwordHash=encoder.encode("TestPassword123");u.role="USER";users.save(u)
        }
    }
    private long create(String method) throws Exception {
        String body="""
            {"name":"Family home","lender":"SBI","category":"HOME","principal":1000000,
             "annualRate":8.5,"termMonths":240,"openingDate":"%s","firstPaymentDate":"%s",
             "interestMethod":"%s","reminderDays":3}
            """.formatted(LocalDate.now().minusDays(30),LocalDate.now(),method)
        String response=mvc.perform(post("/api/loans").with(csrf()).contentType("application/json").content(body)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()
        return json.readTree(response).path("loan").path("id").asLong()
    }
    @Test void loanPaymentsScenariosUndoAndDelete() throws Exception {
        long id=create("MONTHLY")
        String payment="""
            {"type":"EXTRA","amount":100000,"paidOn":"%s","note":"Bonus"}
            """.formatted(LocalDate.now())
        String response=mvc.perform(post("/api/loans/"+id+"/payments").with(csrf()).contentType("application/json").content(payment)).andExpect(status().isCreated()).andExpect(jsonPath('$.principalPart').value(100000)).andReturn().getResponse().getContentAsString()
        long paymentId=json.readTree(response).path("id").asLong()
        mvc.perform(post("/api/loans/"+id+"/scenarios").with(csrf()).contentType("application/json").content("{\"oneTime\":100000,\"monthlyExtra\":5000}"))
            .andExpect(status().isOk()).andExpect(jsonPath('$.monthsSaved').isNumber())
        mvc.perform(post("/api/loans/"+id+"/payments").with(csrf()).contentType("application/json").content(payment.replace("100000","99999999"))).andExpect(status().isBadRequest())
        mvc.perform(delete("/api/loans/"+id+"/payments/"+paymentId).with(csrf())).andExpect(status().isNoContent())
        mvc.perform(delete("/api/loans/"+id).with(csrf())).andExpect(status().isNoContent())
        mvc.perform(post("/api/loans/"+id+"/scenarios").with(csrf()).contentType("application/json").content("{\"oneTime\":0,\"monthlyExtra\":0}")).andExpect(status().isNotFound())
    }
    @Test void emiInterestDiffersBetweenMonthlyAndDaily() throws Exception {
        long id=create("DAILY")
        String payment="{\"type\":\"EMI\",\"amount\":0.01,\"paidOn\":\""+LocalDate.now()+"\",\"note\":\"\"}"
        def response=mvc.perform(post("/api/loans/"+id+"/payments").with(csrf()).contentType("application/json").content(payment)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()
        def value=json.readTree(response)
        assertThat(value.path("interestPart").decimalValue()).isEqualByComparingTo("6986.30")
        assertThat(value.path("amount").decimalValue()).isEqualByComparingTo("8678.23")
        assertThat(value.path("principalPart").decimalValue()).isEqualByComparingTo("1691.93")
        mvc.perform(delete("/api/loans/"+id).with(csrf())).andExpect(status().isNoContent())
    }
    @Test void dailyPrepaymentPreservesAccruedInterestAndZeroScenarioMatchesBaseline() throws Exception {
        long id=create("DAILY")
        String extra="{\"type\":\"EXTRA\",\"amount\":100000,\"paidOn\":\""+LocalDate.now().minusDays(15)+"\",\"note\":\"Bonus\"}"
        mvc.perform(post("/api/loans/"+id+"/payments").with(csrf()).contentType("application/json").content(extra)).andExpect(status().isCreated())
        String scenario=mvc.perform(post("/api/loans/"+id+"/scenarios").with(csrf()).contentType("application/json").content("{\"oneTime\":0,\"monthlyExtra\":0}"))
            .andExpect(status().isOk()).andExpect(jsonPath('$.interestSaved').value(0)).andExpect(jsonPath('$.monthsSaved').value(0)).andReturn().getResponse().getContentAsString()
        assertThat(json.readTree(scenario).path("baseline").path("schedule").get(0).path("interest").decimalValue()).isEqualByComparingTo("6636.99")
        String emi="{\"type\":\"EMI\",\"amount\":0.01,\"paidOn\":\""+LocalDate.now()+"\",\"note\":\"\"}"
        mvc.perform(post("/api/loans/"+id+"/payments").with(csrf()).contentType("application/json").content(emi)).andExpect(status().isCreated()).andExpect(jsonPath('$.interestPart').value(6636.99))
        mvc.perform(delete("/api/loans/"+id).with(csrf())).andExpect(status().isNoContent())
    }
    @Test void invalidInputsAreRejected() throws Exception {
        mvc.perform(post("/api/loans").with(csrf()).contentType("application/json").content("{\"name\":\"\"}")).andExpect(status().isBadRequest())
        long id=create("MONTHLY")
        mvc.perform(post("/api/loans/"+id+"/payments").with(csrf()).contentType("application/json").content("{\"type\":\"EXTRA\",\"amount\":1,\"paidOn\":\""+LocalDate.now().plusDays(1)+"\",\"note\":\"\"}")).andExpect(status().isBadRequest())
        mvc.perform(post("/api/loans/"+id+"/scenarios").with(csrf()).contentType("application/json").content("{\"oneTime\":-1,\"monthlyExtra\":0}")).andExpect(status().isBadRequest())
        mvc.perform(delete("/api/loans/"+id).with(csrf())).andExpect(status().isNoContent())
    }
}
