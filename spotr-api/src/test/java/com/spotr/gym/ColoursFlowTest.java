package com.spotr.gym;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

/** Gym brand colours and personal colours (PRD-010 §6), against the local SQL Server. */
@SpringBootTest
@AutoConfigureMockMvc
class ColoursFlowTest {

    static final String RED = "{\"lightMain\":\"#C8102E\",\"lightAccent\":\"#1d3557\",\"darkMain\":\"#ff4d5e\",\"darkAccent\":null}";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtService jwtService;

    @AfterEach
    void cleanUp() {
        TestAccounts.cleanUp(jdbc);
    }

    ResultActions putJson(String url, String bearer, String body) throws Exception {
        return mvc.perform(put(url).header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    String trainer(Owner owner) throws Exception {
        String token = JsonPath.read(mvc.perform(post("/api/app/trainers/invites").header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Ravi\",\"phone\":\"%s\"}".formatted(TestAccounts.randomPhone())))
            .andReturn().getResponse().getContentAsString(), "$.token");
        return "Bearer " + TestAccounts.accessToken(mvc.perform(post("/api/auth/staff/accept-invite").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"%s\",\"email\":\"%s\",\"password\":\"password123\"}".formatted(token, TestAccounts.randomEmail())))
            .andReturn().getResponse());
    }

    @Test
    void ownerSetsGymColoursEveryoneSeesThem() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        mvc.perform(get("/api/app/me").header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$.gym.colours.lightMain").doesNotExist());   // default until set

        putJson("/api/app/gym/colours", owner.bearer(), RED)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.colours.lightMain").value("#c8102e"))       // stored lowercase
            .andExpect(jsonPath("$.colours.darkMain").value("#ff4d5e"))
            .andExpect(jsonPath("$.colours.darkAccent").doesNotExist());

        String trainer = trainer(owner);
        mvc.perform(get("/api/app/me").header("Authorization", trainer)).andExpect(jsonPath("$.gym.colours.lightMain").value("#c8102e"));
        mvc.perform(get("/api/public/gyms/" + owner.slug())).andExpect(jsonPath("$.colours.lightAccent").value("#1d3557"));
        putJson("/api/app/gym/colours", trainer, RED).andExpect(status().isForbidden());

        // reset
        putJson("/api/app/gym/colours", owner.bearer(), "{}").andExpect(jsonPath("$.colours.lightMain").doesNotExist());
    }

    @Test
    void everyoneSetsTheirOwnColours() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String trainer = trainer(owner);
        putJson("/api/app/me/colours", trainer, "{\"darkMain\":\"#3a86ff\",\"darkAccent\":\"#ffbe0b\"}")
            .andExpect(status().isOk()).andExpect(jsonPath("$.darkMain").value("#3a86ff"));
        mvc.perform(get("/api/app/me").header("Authorization", trainer)).andExpect(jsonPath("$.staff.colours.darkAccent").value("#ffbe0b"));
        // the owner's own colours are untouched
        mvc.perform(get("/api/app/me").header("Authorization", owner.bearer())).andExpect(jsonPath("$.staff.colours.darkMain").doesNotExist());

        // a member
        String gymId = JsonPath.read(mvc.perform(get("/api/app/me").header("Authorization", owner.bearer()))
            .andReturn().getResponse().getContentAsString(), "$.gym.id");
        String memberId = JsonPath.read(mvc.perform(post("/api/app/members").header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Asha\",\"phone\":\"%s\"}".formatted(TestAccounts.randomPhone())))
            .andReturn().getResponse().getContentAsString(), "$.id");
        String member = "Bearer " + jwtService.issueMember(UUID.fromString(memberId), UUID.fromString(gymId));
        putJson("/api/app/gym/colours", owner.bearer(), RED);
        putJson("/api/me/colours", member, "{\"lightMain\":\"#2a9d8f\"}").andExpect(jsonPath("$.lightMain").value("#2a9d8f"));
        mvc.perform(get("/api/me").header("Authorization", member))
            .andExpect(jsonPath("$.colours.lightMain").value("#2a9d8f"))        // personal
            .andExpect(jsonPath("$.gym.colours.lightMain").value("#c8102e"));   // and the gym's, for "use gym colours"
        putJson("/api/app/gym/colours", member, RED).andExpect(status().isForbidden());
        putJson("/api/me/colours", member, "{}").andExpect(jsonPath("$.lightMain").doesNotExist());
    }

    @Test
    void onlyRealColoursAreAccepted() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        for (String bad : new String[] { "red", "#12345", "#1234567", "#gggggg", "12345a" }) {
            putJson("/api/app/gym/colours", owner.bearer(), "{\"lightMain\":\"" + bad + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.lightMain").value("pick a colour like #1a2b3c"));
        }
        putJson("/api/app/gym/colours", owner.bearer(), "{\"lightMain\":\"  \"}").andExpect(jsonPath("$.colours.lightMain").doesNotExist());
        // the database refuses anything else too, even if the API were bypassed
        assertThatThrownBy(() -> jdbc.update("UPDATE gyms SET light_main = 'red' WHERE slug = ?", owner.slug()))
            .hasMessageContaining("ck_gyms_light_main");
    }

    @Test
    void gymBsColoursDontReachGymA() throws Exception {
        Owner a = TestAccounts.ownerWithGym(mvc, "Gym A");
        Owner b = TestAccounts.ownerWithGym(mvc, "Gym B");
        putJson("/api/app/gym/colours", b.bearer(), RED).andExpect(status().isOk());
        mvc.perform(get("/api/public/gyms/" + a.slug())).andExpect(jsonPath("$.colours.lightMain").doesNotExist());
        mvc.perform(get("/api/public/gyms/" + b.slug())).andExpect(jsonPath("$.colours.lightMain").value("#c8102e"));
    }
}
