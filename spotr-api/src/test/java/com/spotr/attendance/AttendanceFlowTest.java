package com.spotr.attendance;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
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
import com.spotr.auth.JwtService;
import com.spotr.config.TimeConfig;
import com.spotr.plan.PlanFlowTest;

/** Check-ins against the local SQL Server (PRD-005 §6). Member tokens are minted directly with JwtService. */
@SpringBootTest
@AutoConfigureMockMvc
class AttendanceFlowTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtService jwtService;

    final LocalDate today = LocalDate.now(TimeConfig.GYM_ZONE);

    @AfterEach
    void cleanUp() {
        TestAccounts.cleanUp(jdbc);
    }

    record Setup(Owner owner, UUID gymId, String code, String monthly) {
    }

    Setup gym(String name) throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, name);
        String me = mvc.perform(get("/api/app/me").header("Authorization", owner.bearer())).andReturn().getResponse().getContentAsString();
        UUID gymId = UUID.fromString(JsonPath.read(me, "$.gym.id"));
        String code = JsonPath.read(mvc.perform(get("/api/app/checkins/code").header("Authorization", owner.bearer()))
            .andReturn().getResponse().getContentAsString(), "$.code");
        return new Setup(owner, gymId, code, PlanFlowTest.createPlan(mvc, owner, "monthly", 1, "MONTHS", 120000));
    }

    String member(Setup g, String name, String planId, LocalDate start) throws Exception {
        String membership = planId == null ? "" : ",\"membership\":{\"planId\":\"%s\",\"startDate\":\"%s\"}".formatted(planId, start);
        String body = mvc.perform(post("/api/app/members").header("Authorization", g.owner().bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"%s\",\"phone\":\"%s\"%s}".formatted(name, TestAccounts.randomPhone(), membership)))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    String memberToken(Setup g, String memberId) {
        return "Bearer " + jwtService.issueMember(UUID.fromString(memberId), g.gymId());
    }

    ResultActions scan(String token, String code) throws Exception {
        return mvc.perform(post("/api/me/checkins").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"code\":\"" + code + "\"}"));
    }

    @Test
    void scanOncePerDayWithTheRightCodeAndARunningPlan() throws Exception {
        Setup g = gym("Iron House");
        String asha = member(g, "Asha", g.monthly(), today.minusDays(3));
        String token = memberToken(g, asha);

        scan(token, g.code()).andExpect(status().isCreated())
            .andExpect(jsonPath("$.alreadyCheckedIn").value(false))
            .andExpect(jsonPath("$.visitsThisMonth").value(1));
        scan(token, g.code().toUpperCase()).andExpect(status().isOk())
            .andExpect(jsonPath("$.alreadyCheckedIn").value(true))
            .andExpect(jsonPath("$.visitsThisMonth").value(1));

        mvc.perform(get("/api/me").header("Authorization", token))
            .andExpect(jsonPath("$.checkedInToday").value(true))
            .andExpect(jsonPath("$.visitsThisMonth").value(1))
            .andExpect(jsonPath("$.lastVisit").value(today.toString()));
        mvc.perform(get("/api/app/checkins/today").header("Authorization", g.owner().bearer()))
            .andExpect(jsonPath("$.count").value(1))
            .andExpect(jsonPath("$.items[0].name").value("Asha"))
            .andExpect(jsonPath("$.items[0].source").value("MEMBER"));
    }

    @Test
    void wrongCodeAndPlanRules() throws Exception {
        Setup a = gym("Gym A");
        Setup b = gym("Gym B");
        String tokenA = memberToken(a, member(a, "Asha", a.monthly(), today));
        scan(tokenA, b.code()).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.code").value("this QR is for a different gym"));
        scan(tokenA, "nonsense12").andExpect(status().isBadRequest());

        scan(memberToken(a, member(a, "No Plan", null, null)), a.code()).andExpect(status().isConflict())
            .andExpect(jsonPath("$.detail").value("you don't have a plan yet. ask at the desk."));
        scan(memberToken(a, member(a, "Later", a.monthly(), today.plusDays(5))), a.code()).andExpect(status().isConflict())
            .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith("your plan starts on ")));
        scan(memberToken(a, member(a, "Lapsed", a.monthly(), today.minusMonths(3))), a.code()).andExpect(status().isConflict())
            .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.endsWith(". renew at the desk to check in.")));
    }

    @Test
    void earlyRenewalStillLetsTheRunningPlanCheckIn() throws Exception {
        Setup g = gym("Gym A");
        String asha = member(g, "Asha", g.monthly(), today.minusDays(10));
        // renewed early: the new plan starts the day after the running one ends (the default start)
        mvc.perform(post("/api/app/members/" + asha + "/memberships").header("Authorization", g.owner().bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"planId\":\"%s\"}".formatted(g.monthly())))
            .andExpect(status().isCreated());
        scan(memberToken(g, asha), g.code()).andExpect(status().isCreated())
            .andExpect(jsonPath("$.alreadyCheckedIn").value(false));
    }

    @Test
    void deskCheckInUndoAndCodeRotation() throws Exception {
        Setup g = gym("Iron House");
        String lapsed = member(g, "Lapsed", g.monthly(), today.minusMonths(3));
        mvc.perform(post("/api/app/members/" + lapsed + "/checkins").header("Authorization", g.owner().bearer()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.checkedInToday").value(true))
            .andExpect(jsonPath("$.visitsThisMonth").value(1));
        mvc.perform(post("/api/app/members/" + lapsed + "/checkins").header("Authorization", g.owner().bearer()))
            .andExpect(jsonPath("$.visitsThisMonth").value(1));   // still one row
        mvc.perform(delete("/api/app/members/" + lapsed + "/checkins/today").header("Authorization", g.owner().bearer()))
            .andExpect(jsonPath("$.checkedInToday").value(false));
        mvc.perform(delete("/api/app/members/" + lapsed + "/checkins/today").header("Authorization", g.owner().bearer()))
            .andExpect(status().isNotFound());

        mvc.perform(post("/api/app/members/" + lapsed + "/archive").header("Authorization", g.owner().bearer()));
        mvc.perform(post("/api/app/members/" + lapsed + "/checkins").header("Authorization", g.owner().bearer()))
            .andExpect(status().isConflict());

        String token = memberToken(g, member(g, "Asha", g.monthly(), today));
        String fresh = JsonPath.read(mvc.perform(post("/api/app/gym/checkin-code").header("Authorization", g.owner().bearer()))
            .andReturn().getResponse().getContentAsString(), "$.code");
        scan(token, g.code()).andExpect(status().isBadRequest());     // old poster stopped working
        scan(token, fresh).andExpect(status().isCreated());
    }

    @Test
    void inactiveMembersList() throws Exception {
        Setup g = gym("Iron House");
        String never = member(g, "Never Came", g.monthly(), today.minusDays(5));
        String recent = member(g, "Came Yesterday", g.monthly(), today.minusDays(5));
        String absent = member(g, "Absent Ten Days", g.monthly(), today.minusDays(20));
        member(g, "Expired", g.monthly(), today.minusMonths(3));   // not on a running plan: excluded
        member(g, "No Plan", null, null);                            // excluded
        insertVisit(g, recent, today.minusDays(1));
        insertVisit(g, absent, today.minusDays(10));

        mvc.perform(get("/api/app/checkins/inactive").param("days", "7").header("Authorization", g.owner().bearer()))
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].name").value("Never Came"))
            .andExpect(jsonPath("$[0].lastVisit").isEmpty())
            .andExpect(jsonPath("$[1].name").value("Absent Ten Days"));
        mvc.perform(get("/api/app/checkins/inactive").param("days", "14").header("Authorization", g.owner().bearer()))
            .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/app/checkins/inactive").param("days", "5").header("Authorization", g.owner().bearer()))
            .andExpect(status().isBadRequest());
        mvc.perform(get("/api/app/members/" + never).header("Authorization", g.owner().bearer()))
            .andExpect(jsonPath("$.lastVisit").isEmpty()).andExpect(jsonPath("$.visitsThisMonth").value(0));
    }

    @Test
    void gymBCantSeeOrChangeGymAsCheckIns() throws Exception {
        Setup a = gym("Gym A");
        Setup b = gym("Gym B");
        String asha = member(a, "Asha", a.monthly(), today);
        mvc.perform(post("/api/app/members/" + asha + "/checkins").header("Authorization", a.owner().bearer()));

        mvc.perform(get("/api/app/checkins/today").header("Authorization", b.owner().bearer())).andExpect(jsonPath("$.count").value(0));
        mvc.perform(post("/api/app/members/" + asha + "/checkins").header("Authorization", b.owner().bearer())).andExpect(status().isNotFound());
        mvc.perform(delete("/api/app/members/" + asha + "/checkins/today").header("Authorization", b.owner().bearer())).andExpect(status().isNotFound());
        mvc.perform(get("/api/app/checkins/inactive").header("Authorization", b.owner().bearer())).andExpect(jsonPath("$.length()").value(0));
    }

    void insertVisit(Setup g, String memberId, LocalDate day) {
        jdbc.update("INSERT INTO check_ins (gym_id, member_id, checked_in_on, checked_in_at, source) VALUES (?, ?, ?, SYSUTCDATETIME(), 'STAFF')",
            g.gymId(), UUID.fromString(memberId), day);
    }
}
