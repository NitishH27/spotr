package com.spotr.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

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

/** Members, memberships, status, search and tenancy against the local SQL Server (PRD-002 §5.4–5.16, §6). */
@SpringBootTest
@AutoConfigureMockMvc
class MemberFlowTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired MemberRepository memberRepository;

    final LocalDate today = LocalDate.now(TimeConfig.GYM_ZONE);

    @AfterEach
    void cleanUp() {
        TestAccounts.cleanUp(jdbc);
    }

    static String memberJson(String name, String phone, String planId, LocalDate start) {
        String membership = planId == null ? "" : ",\"membership\":{\"planId\":\"%s\"%s}"
            .formatted(planId, start == null ? "" : ",\"startDate\":\"" + start + "\"");
        return "{\"name\":\"%s\",\"phone\":\"%s\"%s}".formatted(name, phone, membership);
    }

    static String startJson(String planId, LocalDate start) {
        return "{\"planId\":\"%s\"%s}".formatted(planId, start == null ? "" : ",\"startDate\":\"" + start + "\"");
    }

    ResultActions addMember(Owner owner, String json) throws Exception {
        return mvc.perform(post("/api/app/members").header("Authorization", owner.bearer())
            .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    String addMemberId(Owner owner, String name, String phone, String planId, LocalDate start) throws Exception {
        String body = addMember(owner, memberJson(name, phone, planId, start))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    UUID gymIdOf(Owner owner) throws Exception {
        String body = mvc.perform(get("/api/app/me").header("Authorization", owner.bearer()))
            .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.gym.id"));
    }

    @Test
    void addWithAndWithoutAPlan() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String monthly = PlanFlowTest.createPlan(mvc, owner, "monthly", 1, "MONTHS", 120000);

        addMember(owner, memberJson("No Plan", TestAccounts.randomPhone(), null, null))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("NO_PLAN"))
            .andExpect(jsonPath("$.memberships.length()").value(0));

        LocalDate start = LocalDate.of(2027, 1, 31).isAfter(today.plusDays(30)) ? today : LocalDate.of(2027, 1, 31);
        addMember(owner, """
                {"name":"  Asha  ","phone":"98765 %s","gender":"FEMALE","dateOfBirth":"1995-06-01",
                 "emergencyPhone":"","notes":" knee injury ","membership":{"planId":"%s","startDate":"%s"}}"""
                .formatted(TestAccounts.randomPhone().substring(5), monthly, start))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.name").value("Asha"))
            .andExpect(jsonPath("$.phone").value(org.hamcrest.Matchers.startsWith("+9198765")))
            .andExpect(jsonPath("$.emergencyPhone").isEmpty())
            .andExpect(jsonPath("$.notes").value("knee injury"))
            .andExpect(jsonPath("$.memberships[0].planName").value("monthly"))
            .andExpect(jsonPath("$.memberships[0].priceMinor").value(120000))
            .andExpect(jsonPath("$.memberships[0].endDate")
                .value(MembershipDates.endDate(start, 1, com.spotr.plan.DurationUnit.MONTHS).toString()));
    }

    @Test
    void startDateRules() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String monthly = PlanFlowTest.createPlan(mvc, owner, "monthly", 1, "MONTHS", 120000);
        addMember(owner, memberJson("Too Late", TestAccounts.randomPhone(), monthly, today.plusDays(31)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.startDate").value("pick a start date within 30 days"));
        addMember(owner, memberJson("From Register", TestAccounts.randomPhone(), monthly, today.minusYears(1)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("EXPIRED"));
        addMember(owner, memberJson("Next Month", TestAccounts.randomPhone(), monthly, today.plusDays(30)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("ACTIVE"));   // a future start counts as active
    }

    @Test
    void phoneIsUniquePerGymIncludingArchived() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String phone = TestAccounts.randomPhone();
        String id = addMemberId(owner, "First", phone, null, null);

        addMember(owner, memberJson("Second", "+91" + phone, null, null))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errors.phone").value("this number is already a member here"));

        mvc.perform(post("/api/app/members/" + id + "/archive").header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$.archived").value(true));
        addMember(owner, memberJson("Second", phone, null, null))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errors.phone").value("this number belongs to an archived member; restore them instead"));

        Owner other = TestAccounts.ownerWithGym(mvc, "Other Gym");
        addMember(other, memberJson("Same Person", phone, null, null)).andExpect(status().isCreated());
    }

    @Test
    void startAPlanRemoveTheLatestAndKeepHistory() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String monthly = PlanFlowTest.createPlan(mvc, owner, "monthly", 1, "MONTHS", 120000);
        String noPlan = addMemberId(owner, "No Plan", TestAccounts.randomPhone(), null, null);
        String expired = addMemberId(owner, "Expired", TestAccounts.randomPhone(), monthly, today.minusMonths(3));

        // a no-plan member gets a plan, starting today by default
        mvc.perform(post("/api/app/members/" + noPlan + "/memberships").header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(startJson(monthly, null)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("ACTIVE"))
            .andExpect(jsonPath("$.memberships[0].startDate").value(today.toString()));

        // an expired member renews; overlapping the old plan is refused
        LocalDate oldEnd = MembershipDates.endDate(today.minusMonths(3), 1, com.spotr.plan.DurationUnit.MONTHS);
        mvc.perform(post("/api/app/members/" + expired + "/memberships").header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(startJson(monthly, oldEnd)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.startDate").value("start after the current plan ends"));

        // a plan's price change applies to new memberships only (grill Q3)
        mvc.perform(put("/api/app/plans/" + monthly).header("Authorization", owner.bearer())
            .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"monthly\",\"durationCount\":1,\"durationUnit\":\"MONTHS\",\"priceMinor\":140000}"));
        String body = mvc.perform(post("/api/app/members/" + expired + "/memberships").header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(startJson(monthly, null)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.memberships.length()").value(2))
            .andExpect(jsonPath("$.memberships[0].priceMinor").value(140000))
            .andExpect(jsonPath("$.memberships[1].priceMinor").value(120000))
            .andReturn().getResponse().getContentAsString();
        String newest = JsonPath.read(body, "$.memberships[0].id");
        String oldest = JsonPath.read(body, "$.memberships[1].id");

        mvc.perform(delete("/api/app/members/" + expired + "/memberships/" + oldest).header("Authorization", owner.bearer()))
            .andExpect(status().isConflict());
        mvc.perform(delete("/api/app/members/" + expired + "/memberships/" + newest).header("Authorization", owner.bearer()))
            .andExpect(status().isNoContent());
        mvc.perform(get("/api/app/members/" + expired).header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$.status").value("EXPIRED"))
            .andExpect(jsonPath("$.memberships.length()").value(1));

        // archived plans can't be picked; archived members can't start one
        mvc.perform(post("/api/app/plans/" + monthly + "/archive").header("Authorization", owner.bearer()));
        mvc.perform(post("/api/app/members/" + expired + "/memberships").header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(startJson(monthly, null)))
            .andExpect(jsonPath("$.errors.planId").value("this plan is archived; pick another"));
        mvc.perform(post("/api/app/members/" + noPlan + "/archive").header("Authorization", owner.bearer()));
        mvc.perform(post("/api/app/members/" + noPlan + "/memberships").header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(startJson(monthly, null)))
            .andExpect(status().isConflict());
    }

    @Test
    void editDetails() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String id = addMemberId(owner, "Rahul", TestAccounts.randomPhone(), null, null);
        mvc.perform(put("/api/app/members/" + id).header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"name":"Rahul K","phone":"%s","gender":"MALE","dateOfBirth":"1910-01-01"}""".formatted(TestAccounts.randomPhone())))
            .andExpect(jsonPath("$.errors.dateOfBirth").value("check the year"));
        mvc.perform(put("/api/app/members/" + id).header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"name":"Rahul K","phone":"%s","gender":"MALE","emergencyPhone":"9123456789"}""".formatted(TestAccounts.randomPhone())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Rahul K"))
            .andExpect(jsonPath("$.emergencyPhone").value("+919123456789"));
    }

    @Test
    void statusOnTheBoundaryDays() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        UUID gymId = gymIdOf(owner);
        String oneDay = PlanFlowTest.createPlan(mvc, owner, "1 day", 1, "DAYS", 10000);   // end = start
        LocalDate t = today.minusDays(60);                                                  // the pinned "today"
        addMemberId(owner, "Ends T+7", TestAccounts.randomPhone(), oneDay, t.plusDays(7));
        addMemberId(owner, "Ends T+6", TestAccounts.randomPhone(), oneDay, t.plusDays(6));
        addMemberId(owner, "Ends T", TestAccounts.randomPhone(), oneDay, t);
        addMemberId(owner, "Ends T-1", TestAccounts.randomPhone(), oneDay, t.minusDays(1));
        addMemberId(owner, "Starts T+20", TestAccounts.randomPhone(), oneDay, t.plusDays(20));
        addMemberId(owner, "Nothing", TestAccounts.randomPhone(), null, null);

        List<MemberRepository.MemberRowView> rows =
            memberRepository.findPage(gymId, t, false, "", "", "", "name", 0, 50);
        // (the database's collation decides the name order of "T+6" vs "T-1", so only the statuses are compared here)
        assertThat(rows).extracting(r -> r.getName() + "=" + r.getStatus()).containsExactlyInAnyOrder(
            "Ends T+6=EXPIRING", "Ends T+7=ACTIVE", "Ends T-1=EXPIRED", "Ends T=EXPIRING", "Nothing=NO_PLAN", "Starts T+20=ACTIVE");

        MemberRepository.SummaryView s = memberRepository.summary(gymId, t);
        assertThat(List.of(s.getActive(), s.getExpiring(), s.getExpired(), s.getNoPlan())).containsExactly(2L, 2L, 1L, 1L);

        // sort by end date: soonest first, no plan last
        assertThat(memberRepository.findPage(gymId, t, false, "", "", "", "endDate", 0, 50))
            .extracting(MemberRepository.MemberRowView::getName)
            .containsExactly("Ends T-1", "Ends T", "Ends T+6", "Ends T+7", "Starts T+20", "Nothing");
    }

    @Test
    void listSearchFiltersAndCountsAgree() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String monthly = PlanFlowTest.createPlan(mvc, owner, "monthly", 1, "MONTHS", 120000);
        addMemberId(owner, "Asha Patel", "9876543210", monthly, today);
        addMemberId(owner, "Rahul 50% Off", "9123456789", monthly, today.minusYears(1));
        addMemberId(owner, "Neha", "9000000001", null, null);
        String archived = addMemberId(owner, "Gone", "9000000002", null, null);
        mvc.perform(post("/api/app/members/" + archived + "/archive").header("Authorization", owner.bearer()));

        mvc.perform(get("/api/app/members").param("q", "ash").header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$.total").value(1))
            .andExpect(jsonPath("$.items[0].name").value("Asha Patel"))
            .andExpect(jsonPath("$.items[0].planName").value("monthly"));
        mvc.perform(get("/api/app/members").param("q", "98765").header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$.items[0].name").value("Asha Patel"));
        mvc.perform(get("/api/app/members").param("q", "50%").header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$.total").value(1));   // % is literal text, not "match anything"
        mvc.perform(get("/api/app/members").header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$.total").value(3))      // archived hidden
            .andExpect(jsonPath("$.pageSize").value(50));
        mvc.perform(get("/api/app/members").param("status", "ARCHIVED").header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$.items[0].name").value("Gone"));
        mvc.perform(get("/api/app/members").param("status", "WRONG").header("Authorization", owner.bearer()))
            .andExpect(status().isBadRequest());

        String summary = mvc.perform(get("/api/app/members/summary").header("Authorization", owner.bearer()))
            .andReturn().getResponse().getContentAsString();
        for (String st : List.of("ACTIVE", "EXPIRED", "NO_PLAN", "EXPIRING")) {
            String key = switch (st) { case "ACTIVE" -> "active"; case "EXPIRED" -> "expired"; case "NO_PLAN" -> "noPlan"; default -> "expiring"; };
            int count = JsonPath.read(summary, "$." + key);
            mvc.perform(get("/api/app/members").param("status", st).header("Authorization", owner.bearer()))
                .andExpect(jsonPath("$.total").value(count));
        }
    }

    @Test
    void gymBCantTouchGymAsMembers() throws Exception {
        Owner a = TestAccounts.ownerWithGym(mvc, "Gym A");
        Owner b = TestAccounts.ownerWithGym(mvc, "Gym B");
        String planA = PlanFlowTest.createPlan(mvc, a, "monthly", 1, "MONTHS", 120000);
        String planB = PlanFlowTest.createPlan(mvc, b, "monthly", 1, "MONTHS", 120000);
        String memberA = addMemberId(a, "Asha", TestAccounts.randomPhone(), planA, today);
        String membershipA = JsonPath.read(mvc.perform(get("/api/app/members/" + memberA).header("Authorization", a.bearer()))
            .andReturn().getResponse().getContentAsString(), "$.memberships[0].id");

        mvc.perform(get("/api/app/members").header("Authorization", b.bearer())).andExpect(jsonPath("$.total").value(0));
        mvc.perform(get("/api/app/members/summary").header("Authorization", b.bearer())).andExpect(jsonPath("$.active").value(0));
        mvc.perform(get("/api/app/members/" + memberA).header("Authorization", b.bearer())).andExpect(status().isNotFound());
        mvc.perform(put("/api/app/members/" + memberA).header("Authorization", b.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(memberJson("Hacked", TestAccounts.randomPhone(), null, null)))
            .andExpect(status().isNotFound());
        mvc.perform(post("/api/app/members/" + memberA + "/archive").header("Authorization", b.bearer())).andExpect(status().isNotFound());
        mvc.perform(post("/api/app/members/" + memberA + "/restore").header("Authorization", b.bearer())).andExpect(status().isNotFound());
        mvc.perform(post("/api/app/members/" + memberA + "/memberships").header("Authorization", b.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(startJson(planB, null)))
            .andExpect(status().isNotFound());
        mvc.perform(delete("/api/app/members/" + memberA + "/memberships/" + membershipA).header("Authorization", b.bearer()))
            .andExpect(status().isNotFound());
        // B can't use A's plan for B's own member either
        addMember(b, memberJson("Bee", TestAccounts.randomPhone(), planA, null)).andExpect(status().isNotFound());
    }
}
