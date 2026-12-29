package com.spotr.trainer;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.spotr.TestAccounts;
import com.spotr.TestAccounts.Owner;
import com.spotr.config.TimeConfig;
import com.spotr.plan.PlanFlowTest;

/** Trainers, permissions and PT packages against the local SQL Server (PRD-006 §6). */
@SpringBootTest
@AutoConfigureMockMvc
class TrainerFlowTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    final LocalDate today = LocalDate.now(TimeConfig.GYM_ZONE);

    @AfterEach
    void cleanUp() {
        TestAccounts.cleanUp(jdbc);
    }

    ResultActions json(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req, String bearer, String body) throws Exception {
        return mvc.perform(req.header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    /** Invites a trainer and accepts the invite; returns [trainer bearer, trainer id, trainer email]. */
    String[] trainer(Owner owner, String name) throws Exception {
        String phone = TestAccounts.randomPhone();
        String token = JsonPath.read(json(post("/api/app/trainers/invites"), owner.bearer(),
                "{\"name\":\"%s\",\"phone\":\"%s\"}".formatted(name, phone))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.token");
        String email = TestAccounts.randomEmail();
        MockHttpServletResponse res = mvc.perform(post("/api/auth/staff/accept-invite").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"%s\",\"email\":\"%s\",\"password\":\"password123\"}".formatted(token, email)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.staff.role").value("TRAINER"))
            .andReturn().getResponse();
        return new String[] { "Bearer " + TestAccounts.accessToken(res), JsonPath.read(res.getContentAsString(), "$.staff.id"), email };
    }

    String member(Owner owner, String planId) throws Exception {
        return JsonPath.read(json(post("/api/app/members"), owner.bearer(),
                "{\"name\":\"Asha\",\"phone\":\"%s\",\"membership\":{\"planId\":\"%s\"}}".formatted(TestAccounts.randomPhone(), planId))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    @Test
    void inviteAcceptAndInviteRules() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String phone = TestAccounts.randomPhone();
        String token = JsonPath.read(json(post("/api/app/trainers/invites"), owner.bearer(),
            "{\"name\":\"Ravi\",\"phone\":\"%s\"}".formatted(phone)).andReturn().getResponse().getContentAsString(), "$.token");

        mvc.perform(get("/api/public/invites/" + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.gymName").value("Iron House"))
            .andExpect(jsonPath("$.name").value("Ravi"));
        mvc.perform(get("/api/app/trainers").header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$.invites.length()").value(1));

        String body = "{\"token\":\"%s\",\"email\":\"%s\",\"password\":\"password123\"}".formatted(token, TestAccounts.randomEmail());
        mvc.perform(post("/api/auth/staff/accept-invite").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated());
        // single use
        mvc.perform(post("/api/auth/staff/accept-invite").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isNotFound());
        mvc.perform(get("/api/public/invites/" + token)).andExpect(status().isNotFound());
        // that phone is now a staff member
        json(post("/api/app/trainers/invites"), owner.bearer(), "{\"name\":\"Again\",\"phone\":\"%s\"}".formatted(phone))
            .andExpect(status().isConflict());
        // expired link
        String old = JsonPath.read(json(post("/api/app/trainers/invites"), owner.bearer(),
            "{\"name\":\"Late\",\"phone\":\"%s\"}".formatted(TestAccounts.randomPhone())).andReturn().getResponse().getContentAsString(), "$.token");
        jdbc.update("UPDATE trainer_invites SET expires_at = DATEADD(day, -1, SYSUTCDATETIME()) WHERE name = 'Late'");
        mvc.perform(get("/api/public/invites/" + old)).andExpect(status().isNotFound());
    }

    @Test
    void trainersReadAndCheckInButNoMoneyOrSetup() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String monthly = PlanFlowTest.createPlan(mvc, owner, "monthly", 1, "MONTHS", 120000);
        String asha = member(owner, monthly);
        String t = trainer(owner, "Ravi")[0];

        mvc.perform(get("/api/app/me").header("Authorization", t)).andExpect(jsonPath("$.staff.role").value("TRAINER"))
            .andExpect(jsonPath("$.gym.name").value("Iron House"));
        mvc.perform(get("/api/app/members").header("Authorization", t)).andExpect(jsonPath("$.total").value(1));
        mvc.perform(get("/api/app/members/" + asha).header("Authorization", t)).andExpect(status().isOk());
        mvc.perform(get("/api/app/plans").header("Authorization", t)).andExpect(status().isOk());
        mvc.perform(post("/api/app/members/" + asha + "/checkins").header("Authorization", t)).andExpect(status().isOk());
        mvc.perform(get("/api/app/checkins/today").header("Authorization", t)).andExpect(jsonPath("$.count").value(1));

        // owner-only things
        json(post("/api/app/members"), t, "{\"name\":\"X\",\"phone\":\"%s\"}".formatted(TestAccounts.randomPhone())).andExpect(status().isForbidden());
        json(post("/api/app/plans"), t, "{\"name\":\"xy\",\"durationCount\":1,\"durationUnit\":\"MONTHS\",\"priceMinor\":1}").andExpect(status().isForbidden());
        mvc.perform(get("/api/app/fees/summary").header("Authorization", t)).andExpect(status().isForbidden());
        mvc.perform(get("/api/app/fees/dues").header("Authorization", t)).andExpect(status().isForbidden());
        mvc.perform(get("/api/app/trainers").header("Authorization", t)).andExpect(status().isForbidden());
        mvc.perform(get("/api/app/checkins/code").header("Authorization", t)).andExpect(status().isForbidden());
        mvc.perform(post("/api/app/members/" + asha + "/archive").header("Authorization", t)).andExpect(status().isForbidden());
        json(put("/api/app/gym"), t, TestAccounts.gymJson("Hacked", null, null)).andExpect(status().isForbidden());
    }

    @Test
    void turnOffAndOnAndShifts() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String[] t = trainer(owner, "Ravi");
        mvc.perform(post("/api/app/trainers/" + t[1] + "/deactivate").header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$.active").value(false));
        mvc.perform(post("/api/auth/staff/signin").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"password123\"}".formatted(t[2])))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.detail").value("your account is turned off. ask the gym owner."));
        mvc.perform(post("/api/app/trainers/" + t[1] + "/activate").header("Authorization", owner.bearer()));
        mvc.perform(post("/api/auth/staff/signin").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"password123\"}".formatted(t[2])))
            .andExpect(status().isOk());

        String shifts = "{\"mon\":{\"open\":true,\"ranges\":[{\"from\":\"06:00\",\"to\":\"10:00\"}]},\"tue\":{\"open\":false},\"wed\":{\"open\":false},"
            + "\"thu\":{\"open\":false},\"fri\":{\"open\":false},\"sat\":{\"open\":false},\"sun\":{\"open\":false}}";
        json(put("/api/app/trainers/" + t[1] + "/shifts"), owner.bearer(), shifts)
            .andExpect(jsonPath("$.shifts.mon.ranges[0].from").value("06:00"));
        mvc.perform(get("/api/app/trainers/me").header("Authorization", t[0]))
            .andExpect(jsonPath("$.shifts.mon.ranges[0].to").value("10:00"));
        json(put("/api/app/trainers/" + t[1] + "/shifts"), owner.bearer(), shifts.replace("10:00", "05:00"))
            .andExpect(status().isBadRequest());
        // the owner isn't a trainer, so can't be turned off
        String ownerId = JsonPath.read(mvc.perform(get("/api/app/me").header("Authorization", owner.bearer()))
            .andReturn().getResponse().getContentAsString(), "$.staff.id");
        mvc.perform(post("/api/app/trainers/" + ownerId + "/deactivate").header("Authorization", owner.bearer()))
            .andExpect(status().isNotFound());
    }

    @Test
    void ptPackagesSessionsAndPayments() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String monthly = PlanFlowTest.createPlan(mvc, owner, "monthly", 1, "MONTHS", 120000);
        String asha = member(owner, monthly);
        String[] ravi = trainer(owner, "Ravi");
        String[] meera = trainer(owner, "Meera");

        String detail = json(post("/api/app/members/" + asha + "/pt-packages"), owner.bearer(),
                "{\"trainerId\":\"%s\",\"sessions\":2,\"priceMinor\":600000,\"method\":\"CASH\"}".formatted(ravi[1]))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.ptPackages[0].trainerName").value("Ravi"))
            .andExpect(jsonPath("$.ptPackages[0].sessionsUsed").value(0))
            .andReturn().getResponse().getContentAsString();
        String pkg = JsonPath.read(detail, "$.ptPackages[0].id");
        // trainers can't sell
        json(post("/api/app/members/" + asha + "/pt-packages"), ravi[0],
            "{\"trainerId\":\"%s\",\"sessions\":2,\"priceMinor\":1,\"method\":\"CASH\"}".formatted(ravi[1])).andExpect(status().isForbidden());

        // paid upfront: counted in this month's cash, listed as PT, never due
        mvc.perform(get("/api/app/fees/summary").param("month", YearMonth.from(today).toString()).header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$.cashMinor").value(600000))
            .andExpect(jsonPath("$.dueCount").value(1));    // only the unpaid membership
        mvc.perform(get("/api/app/fees/payments").header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$[0].planName").value("PT · Ravi"));

        // Meera can't log Ravi's client; Ravi can, up to the limit
        mvc.perform(post("/api/app/pt-packages/" + pkg + "/sessions").header("Authorization", meera[0])).andExpect(status().isForbidden());
        mvc.perform(post("/api/app/pt-packages/" + pkg + "/sessions").header("Authorization", ravi[0])).andExpect(status().isCreated());
        String after = mvc.perform(post("/api/app/pt-packages/" + pkg + "/sessions").header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$.ptPackages[0].sessionsUsed").value(2)).andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/app/pt-packages/" + pkg + "/sessions").header("Authorization", ravi[0]))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value("no sessions left"));
        mvc.perform(get("/api/app/pt/mine").header("Authorization", ravi[0]))
            .andExpect(jsonPath("$[0].memberName").value("Asha")).andExpect(jsonPath("$[0].sessionsUsed").value(2));

        // delete today's session; an older one can't be
        String sessionId = JsonPath.read(after, "$.ptPackages[0].sessions[0].id");
        mvc.perform(delete("/api/app/pt-sessions/" + sessionId).header("Authorization", ravi[0]))
            .andExpect(jsonPath("$.ptPackages[0].sessionsUsed").value(1));
        jdbc.update("UPDATE pt_sessions SET session_on = DATEADD(day, -1, session_on) WHERE package_id = ?", java.util.UUID.fromString(pkg));
        String old = JsonPath.read(mvc.perform(get("/api/app/members/" + asha).header("Authorization", owner.bearer()))
            .andReturn().getResponse().getContentAsString(), "$.ptPackages[0].sessions[0].id");
        mvc.perform(delete("/api/app/pt-sessions/" + old).header("Authorization", owner.bearer())).andExpect(status().isConflict());

        // a turned-off trainer can't be given new clients
        mvc.perform(post("/api/app/trainers/" + meera[1] + "/deactivate").header("Authorization", owner.bearer()));
        json(post("/api/app/members/" + asha + "/pt-packages"), owner.bearer(),
            "{\"trainerId\":\"%s\",\"sessions\":2,\"priceMinor\":1,\"method\":\"CASH\"}".formatted(meera[1]))
            .andExpect(jsonPath("$.errors.trainerId").value("this trainer is turned off"));
    }

    @Test
    void doubleTapOnLogSessionNeverGoesOverThePackage() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String asha = member(owner, PlanFlowTest.createPlan(mvc, owner, "monthly", 1, "MONTHS", 120000));
        String[] ravi = trainer(owner, "Ravi");
        String pkg = JsonPath.read(json(post("/api/app/members/" + asha + "/pt-packages"), owner.bearer(),
                "{\"trainerId\":\"%s\",\"sessions\":2,\"priceMinor\":0,\"method\":\"CASH\"}".formatted(ravi[1]))
            .andReturn().getResponse().getContentAsString(), "$.ptPackages[0].id");
        var pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        var tries = new java.util.ArrayList<java.util.concurrent.Future<Integer>>();
        for (int i = 0; i < 8; i++) {
            tries.add(pool.submit(() -> mvc.perform(post("/api/app/pt-packages/" + pkg + "/sessions").header("Authorization", ravi[0]))
                .andReturn().getResponse().getStatus()));
        }
        for (var f : tries) {
            f.get();
        }
        pool.shutdown();
        Integer used = jdbc.queryForObject("SELECT COUNT(*) FROM pt_sessions WHERE package_id = ?", Integer.class, java.util.UUID.fromString(pkg));
        org.assertj.core.api.Assertions.assertThat(used).isEqualTo(2);
    }

    @Test
    void gymBCantTouchGymAsTrainersOrPt() throws Exception {
        Owner a = TestAccounts.ownerWithGym(mvc, "Gym A");
        Owner b = TestAccounts.ownerWithGym(mvc, "Gym B");
        String monthly = PlanFlowTest.createPlan(mvc, a, "monthly", 1, "MONTHS", 120000);
        String asha = member(a, monthly);
        String[] ravi = trainer(a, "Ravi");
        String pkg = JsonPath.read(json(post("/api/app/members/" + asha + "/pt-packages"), a.bearer(),
                "{\"trainerId\":\"%s\",\"sessions\":5,\"priceMinor\":0,\"method\":\"CASH\"}".formatted(ravi[1]))
            .andReturn().getResponse().getContentAsString(), "$.ptPackages[0].id");

        mvc.perform(get("/api/app/trainers").header("Authorization", b.bearer())).andExpect(jsonPath("$.trainers.length()").value(0));
        mvc.perform(post("/api/app/trainers/" + ravi[1] + "/deactivate").header("Authorization", b.bearer())).andExpect(status().isNotFound());
        mvc.perform(post("/api/app/pt-packages/" + pkg + "/sessions").header("Authorization", b.bearer())).andExpect(status().isNotFound());
        // a gym A trainer sees nothing of gym B
        String bMember = member(b, PlanFlowTest.createPlan(mvc, b, "monthly", 1, "MONTHS", 100));
        mvc.perform(get("/api/app/members/" + bMember).header("Authorization", ravi[0])).andExpect(status().isNotFound());
        // b can't sell gym A's trainer
        json(post("/api/app/members/" + bMember + "/pt-packages"), b.bearer(),
            "{\"trainerId\":\"%s\",\"sessions\":2,\"priceMinor\":1,\"method\":\"CASH\"}".formatted(ravi[1])).andExpect(status().isNotFound());
    }
}
