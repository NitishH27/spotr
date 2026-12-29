package com.spotr.payment;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.YearMonth;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.spotr.TestAccounts;
import com.spotr.TestAccounts.Owner;
import com.spotr.config.TimeConfig;
import com.spotr.plan.PlanFlowTest;

/** Payments, dues and monthly collection against the local SQL Server (PRD-003 §6). */
@SpringBootTest
@AutoConfigureMockMvc
class PaymentFlowTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    final LocalDate today = LocalDate.now(TimeConfig.GYM_ZONE);

    @AfterEach
    void cleanUp() {
        TestAccounts.cleanUp(jdbc);
    }

    /** Adds a member on the plan; returns [memberId, membershipId]. */
    String[] addMember(Owner owner, String planId, String extra) throws Exception {
        String body = mvc.perform(post("/api/app/members").header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"name":"Asha","phone":"%s","membership":{"planId":"%s"%s}}""".formatted(TestAccounts.randomPhone(), planId, extra)))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new String[] { JsonPath.read(body, "$.id"), JsonPath.read(body, "$.memberships[0].id") };
    }

    ResultActions pay(Owner owner, String[] ids, String json) throws Exception {
        return mvc.perform(post("/api/app/members/" + ids[0] + "/memberships/" + ids[1] + "/payments")
            .header("Authorization", owner.bearer()).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void feeDiscountPartialAndFullPayment() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String monthly = PlanFlowTest.createPlan(mvc, owner, "monthly", 1, "MONTHS", 120000);
        String[] ids = addMember(owner, monthly, ",\"joiningFeeMinor\":50000,\"discountMinor\":20000");

        pay(owner, ids, "{\"amountMinor\":100000,\"method\":\"CASH\"}")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.memberships[0].dueMinor").value(150000))
            .andExpect(jsonPath("$.memberships[0].paidMinor").value(100000))
            .andExpect(jsonPath("$.memberships[0].balanceMinor").value(50000))
            .andExpect(jsonPath("$.memberships[0].paymentStatus").value("PARTLY_PAID"))
            .andExpect(jsonPath("$.memberships[0].payments[0].paidOn").value(today.toString()));

        pay(owner, ids, "{\"amountMinor\":50001,\"method\":\"UPI\"}")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.amountMinor").value("that's more than what's left (₹500)"));
        pay(owner, ids, "{\"amountMinor\":0,\"method\":\"UPI\"}").andExpect(status().isBadRequest());
        pay(owner, ids, "{\"amountMinor\":100,\"method\":\"UPI\",\"paidOn\":\"" + today.plusDays(1) + "\"}")
            .andExpect(jsonPath("$.errors.paidOn").value("the payment date can't be in the future"));

        pay(owner, ids, "{\"amountMinor\":50000,\"method\":\"UPI\",\"note\":\" gpay \"}")
            .andExpect(jsonPath("$.memberships[0].paymentStatus").value("PAID"))
            .andExpect(jsonPath("$.memberships[0].payments[0].note").value("gpay"));

        mvc.perform(post("/api/app/members").header("Authorization", owner.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"name":"Big Discount","phone":"%s","membership":{"planId":"%s","discountMinor":120001}}""".formatted(TestAccounts.randomPhone(), monthly)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.discountMinor").value("the discount can't be more than ₹1,200"));
    }

    @Test
    void doubleTapOnRecordNeverOverpays() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String monthly = PlanFlowTest.createPlan(mvc, owner, "monthly", 1, "MONTHS", 120000);
        String[] ids = addMember(owner, monthly, "");
        var pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        var tries = new java.util.ArrayList<java.util.concurrent.Future<Integer>>();
        for (int i = 0; i < 8; i++) {   // 8 × ₹1,000 at once against ₹1,200 due: only one may go through
            tries.add(pool.submit(() -> pay(owner, ids, "{\"amountMinor\":100000,\"method\":\"CASH\"}").andReturn().getResponse().getStatus()));
        }
        int created = 0;
        for (var t : tries) {
            created += t.get() == 201 ? 1 : 0;
        }
        pool.shutdown();
        org.assertj.core.api.Assertions.assertThat(created).isEqualTo(1);
    }

    @Test
    void payWhileJoiningVoidAndRemovalRules() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String monthly = PlanFlowTest.createPlan(mvc, owner, "monthly", 1, "MONTHS", 120000);
        String[] ids = addMember(owner, monthly, ",\"payment\":{\"amountMinor\":120000,\"method\":\"UPI\"}");
        String body = mvc.perform(get("/api/app/members/" + ids[0]).header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$.memberships[0].paymentStatus").value("PAID"))
            .andReturn().getResponse().getContentAsString();
        String paymentId = JsonPath.read(body, "$.memberships[0].payments[0].id");

        // a refused payment rolls back the new membership too
        mvc.perform(post("/api/app/members/" + ids[0] + "/memberships").header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"planId\":\"%s\",\"payment\":{\"amountMinor\":999999,\"method\":\"CASH\"}}".formatted(monthly)))
            .andExpect(status().isBadRequest());
        mvc.perform(get("/api/app/members/" + ids[0]).header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$.memberships.length()").value(1));

        mvc.perform(post("/api/app/payments/" + paymentId + "/void").header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\" \"}"))
            .andExpect(jsonPath("$.errors.reason").value("say why it's being voided"));
        mvc.perform(post("/api/app/payments/" + paymentId + "/void").header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"wrong member\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.memberships[0].paymentStatus").value("UNPAID"))
            .andExpect(jsonPath("$.memberships[0].payments[0].voided").value(true))
            .andExpect(jsonPath("$.memberships[0].payments[0].voidReason").value("wrong member"));
        mvc.perform(post("/api/app/payments/" + paymentId + "/void").header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"again\"}"))
            .andExpect(status().isConflict());

        // a plan with payment history (even voided) can't be removed; one without payments can
        mvc.perform(delete("/api/app/members/" + ids[0] + "/memberships/" + ids[1]).header("Authorization", owner.bearer()))
            .andExpect(status().isConflict());
        String[] other = addMember(owner, monthly, "");
        mvc.perform(delete("/api/app/members/" + other[0] + "/memberships/" + other[1]).header("Authorization", owner.bearer()))
            .andExpect(status().isNoContent());
    }

    @Test
    void duesAndMonthlyCollection() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String monthly = PlanFlowTest.createPlan(mvc, owner, "monthly", 1, "MONTHS", 120000);
        String free = PlanFlowTest.createPlan(mvc, owner, "staff", 1, "MONTHS", 0);
        String[] unpaid = addMember(owner, monthly, "");
        String[] partly = addMember(owner, monthly, ",\"payment\":{\"amountMinor\":20000,\"method\":\"CASH\"}");
        addMember(owner, monthly, ",\"payment\":{\"amountMinor\":120000,\"method\":\"UPI\"}");
        addMember(owner, free, "");                                   // ₹0 plan: never due
        String[] gone = addMember(owner, monthly, "");                // archived: not in dues
        mvc.perform(post("/api/app/members/" + gone[0] + "/archive").header("Authorization", owner.bearer()));
        // a voided payment doesn't count anywhere
        String body = pay(owner, unpaid, "{\"amountMinor\":5000,\"method\":\"UPI\"}").andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/app/payments/" + JsonPath.read(body, "$.memberships[0].payments[0].id") + "/void")
            .header("Authorization", owner.bearer()).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"test\"}"));
        // last month's payment (on its final day) belongs to last month
        YearMonth lastMonth = YearMonth.from(today).minusMonths(1);
        pay(owner, partly, "{\"amountMinor\":10000,\"method\":\"CASH\",\"paidOn\":\"" + lastMonth.atEndOfMonth() + "\"}")
            .andExpect(status().isCreated());

        mvc.perform(get("/api/app/fees/dues").header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$.total").value(2))
            .andExpect(jsonPath("$.items[?(@.membershipId == '" + unpaid[1] + "')].balanceMinor").value(120000))
            .andExpect(jsonPath("$.items[?(@.membershipId == '" + partly[1] + "')].balanceMinor").value(90000));

        mvc.perform(get("/api/app/fees/summary").header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$.collectedMinor").value(140000))
            .andExpect(jsonPath("$.upiMinor").value(120000))
            .andExpect(jsonPath("$.cashMinor").value(20000))
            .andExpect(jsonPath("$.dueMinor").value(210000))
            .andExpect(jsonPath("$.dueCount").value(2));
        mvc.perform(get("/api/app/fees/summary").param("month", lastMonth.toString()).header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$.collectedMinor").value(10000));
        mvc.perform(get("/api/app/fees/payments").header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$.length()").value(3))                     // 2 counted + 1 voided shown
            .andExpect(jsonPath("$[?(@.voided == true)].amountMinor").value(5000));
        mvc.perform(get("/api/app/fees/summary").param("month", "dec-2026").header("Authorization", owner.bearer()))
            .andExpect(status().isBadRequest());
    }

    @Test
    void gymBCantTouchGymAsMoney() throws Exception {
        Owner a = TestAccounts.ownerWithGym(mvc, "Gym A");
        Owner b = TestAccounts.ownerWithGym(mvc, "Gym B");
        String monthly = PlanFlowTest.createPlan(mvc, a, "monthly", 1, "MONTHS", 120000);
        String[] ids = addMember(a, monthly, ",\"payment\":{\"amountMinor\":10000,\"method\":\"CASH\"}");
        String body = mvc.perform(get("/api/app/members/" + ids[0]).header("Authorization", a.bearer()))
            .andReturn().getResponse().getContentAsString();
        String paymentId = JsonPath.read(body, "$.memberships[0].payments[0].id");

        pay(b, ids, "{\"amountMinor\":100,\"method\":\"CASH\"}").andExpect(status().isNotFound());
        mvc.perform(post("/api/app/payments/" + paymentId + "/void").header("Authorization", b.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}"))
            .andExpect(status().isNotFound());
        mvc.perform(get("/api/app/fees/dues").header("Authorization", b.bearer())).andExpect(jsonPath("$.total").value(0));
        mvc.perform(get("/api/app/fees/summary").header("Authorization", b.bearer()))
            .andExpect(jsonPath("$.collectedMinor").value(0)).andExpect(jsonPath("$.dueMinor").value(0));
        mvc.perform(get("/api/app/fees/payments").header("Authorization", b.bearer())).andExpect(jsonPath("$.length()").value(0));
    }
}
