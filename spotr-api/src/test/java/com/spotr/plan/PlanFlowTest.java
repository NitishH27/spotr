package com.spotr.plan;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.spotr.TestAccounts;
import com.spotr.TestAccounts.Owner;

/** Plans against the local SQL Server (PRD-002 §5.1–5.3, §6). */
@SpringBootTest
@AutoConfigureMockMvc
public class PlanFlowTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @AfterEach
    void cleanUp() {
        TestAccounts.cleanUp(jdbc);
    }

    static String planJson(String name, int count, String unit, long priceMinor) {
        return """
            {"name":"%s","durationCount":%d,"durationUnit":"%s","priceMinor":%d}""".formatted(name, count, unit, priceMinor);
    }

    /** Creates a plan and returns its id. */
    public static String createPlan(MockMvc mvc, Owner owner, String name, int count, String unit, long priceMinor) throws Exception {
        String body = mvc.perform(post("/api/app/plans").header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(planJson(name, count, unit, priceMinor)))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    @Test
    void createListEditArchiveRestore() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String monthly = createPlan(mvc, owner, "monthly", 1, "MONTHS", 120000);
        createPlan(mvc, owner, "7-day pass", 7, "DAYS", 40000);

        mvc.perform(get("/api/app/plans").header("Authorization", owner.bearer()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].name").value("7-day pass"))   // sorted by name
            .andExpect(jsonPath("$[1].priceMinor").value(120000));

        mvc.perform(put("/api/app/plans/" + monthly).header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(planJson("monthly", 1, "MONTHS", 140000)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.priceMinor").value(140000));

        mvc.perform(post("/api/app/plans/" + monthly + "/archive").header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$.archived").value(true));
        mvc.perform(get("/api/app/plans").header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/app/plans").param("archived", "true").header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$[0].name").value("monthly"));

        // an archived name can be reused, but then restoring the old one clashes
        createPlan(mvc, owner, "Monthly", 1, "MONTHS", 150000);
        mvc.perform(post("/api/app/plans/" + monthly + "/restore").header("Authorization", owner.bearer()))
            .andExpect(status().isConflict());
    }

    @Test
    void namesAreUniqueAmongActivePlansInAnyCase() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        createPlan(mvc, owner, "monthly", 1, "MONTHS", 120000);
        mvc.perform(post("/api/app/plans").header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(planJson("MONTHLY", 1, "MONTHS", 100000)))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errors.name").value(PlanService.NAME_TAKEN));

        // another gym may use the same name
        Owner other = TestAccounts.ownerWithGym(mvc, "Other Gym");
        createPlan(mvc, other, "monthly", 1, "MONTHS", 100000);
    }

    @Test
    void durationAndPriceLimits() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        mvc.perform(post("/api/app/plans").header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(planJson("too long", 25, "MONTHS", 100)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.durationCount").value("24 months at most"));
        mvc.perform(post("/api/app/plans").header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(planJson("year pass", 366, "DAYS", 100)))
            .andExpect(jsonPath("$.errors.durationCount").value("365 days at most"));
        mvc.perform(post("/api/app/plans").header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(planJson("x", 0, "WEEKS", -1)))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/app/plans").header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(planJson("big", 1, "MONTHS", 100_000_001)))
            .andExpect(jsonPath("$.errors.priceMinor").value("₹10,00,000 at most"));
        createPlan(mvc, owner, "staff", 12, "MONTHS", 0);   // ₹0 is allowed
    }

    @Test
    void gymBCantTouchGymAsPlans() throws Exception {
        Owner a = TestAccounts.ownerWithGym(mvc, "Gym A");
        Owner b = TestAccounts.ownerWithGym(mvc, "Gym B");
        String planA = createPlan(mvc, a, "monthly", 1, "MONTHS", 120000);

        mvc.perform(get("/api/app/plans").header("Authorization", b.bearer()))
            .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(put("/api/app/plans/" + planA).header("Authorization", b.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(planJson("hacked", 1, "MONTHS", 1)))
            .andExpect(status().isNotFound());
        mvc.perform(post("/api/app/plans/" + planA + "/archive").header("Authorization", b.bearer()))
            .andExpect(status().isNotFound());
        mvc.perform(post("/api/app/plans/" + planA + "/restore").header("Authorization", b.bearer()))
            .andExpect(status().isNotFound());
    }

    @Test
    void ownerWithoutGymGets404() throws Exception {
        String token = TestAccounts.accessToken(TestAccounts.signup(mvc));
        mvc.perform(get("/api/app/plans").header("Authorization", "Bearer " + token))
            .andExpect(status().isNotFound());
    }
}
