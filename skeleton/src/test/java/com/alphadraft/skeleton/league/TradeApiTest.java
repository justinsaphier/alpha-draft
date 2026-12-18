package com.alphadraft.skeleton.league;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.alphadraft.skeleton.auth.TokenService;
import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.notification.NotificationEmailRepository;
import com.alphadraft.skeleton.repository.UserRepository;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

// The trade endpoints over HTTP: who may call them, what they return, and how refusals read.
@AutoConfigureMockMvc
class TradeApiTest extends MovesTestBase {

    private static final String OUTSIDER = "outsider@moves.test";
    private static final String ADMIN = "admin@moves.test";

    @Autowired MockMvc mockMvc;
    @Autowired TokenService tokens;
    @Autowired UserRepository users;
    @Autowired LeagueRepository leagues;
    @Autowired NotificationEmailRepository emails;

    private ResultActions as(String email, MockHttpServletRequestBuilder request) throws Exception {
        User user = users.findByEmail(email)
                .orElseGet(() -> users.save(new User(email, "hash", ADMIN.equals(email) ? Role.ADMIN : Role.PLAYER)));
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.issue(user)));
    }

    private ResultActions read(String email, String path) throws Exception {
        return as(email, get("/leagues/" + id + path));
    }

    private ResultActions send(String email, String path, String json) throws Exception {
        return as(email, post("/leagues/" + id + path).contentType("application/json").content(json));
    }

    private String offerJson(Team from, Team to, int spot) {
        return "{\"toTeamId\":" + to.getId() + ",\"give\":[\"" + held(from, spot).toLowerCase() + "\"],\"get\":[\""
                + held(to, spot) + "\"],\"message\":\" Deal? \"}";
    }

    @Test
    void onlySignedInMembersGetIn() throws Exception {
        for (String path : List.of("/trades", "/trades/rosters", "/trades/settings", "/trades/pending-count", "/free-agents", "/transactions")) {
            mockMvc.perform(get("/leagues/" + id + path)).andExpect(status().isUnauthorized());
        }
        for (String path : List.of("/trades", "/trades/rosters", "/trades/settings", "/free-agents", "/transactions")) {
            read(OUTSIDER, path).andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(containsString("Only league members")));
            read(ADMIN, path).andExpect(status().isOk());
            read(ALICE, path).andExpect(status().isOk());
        }
        read(OUTSIDER, "/trades/pending-count").andExpect(status().isOk()).andExpect(jsonPath("$.incoming").value(0));
        Trade trade = offer(alice, bob, 1);
        for (String path : List.of("/trades", "/moves", "/trades/" + trade.getId() + "/accept", "/trades/" + trade.getId() + "/reject",
                "/trades/" + trade.getId() + "/cancel", "/moves/claims/1/cancel")) {
            mockMvc.perform(post("/leagues/" + id + path).contentType("application/json").content("{}")).andExpect(status().isUnauthorized());
            send(OUTSIDER, path, "{}").andExpect(status().isForbidden());
        }
        as(ALICE, get("/leagues/999999/trades")).andExpect(status().isNotFound());
    }

    @Test
    void anOfferIsSeenByItsTwoTeamsOnlyUntilItIsDone() throws Exception {
        send(ALICE, "/trades", offerJson(alice, bob, 1)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PROPOSED"))
                .andExpect(jsonPath("$.message").value("Deal?"))
                .andExpect(jsonPath("$.effectiveLabel").value("Jan 2027"))
                .andExpect(jsonPath("$.canCancel").value(true))
                .andExpect(jsonPath("$.swaps[0].give.price").value(100));
        read(BOB, "/trades/pending-count").andExpect(jsonPath("$.incoming").value(1));
        read(BOB, "/trades").andExpect(jsonPath("$.incoming", hasSize(1))).andExpect(jsonPath("$.incoming[0].canAnswer").value(true));
        read(ALICE, "/trades").andExpect(jsonPath("$.outgoing", hasSize(1))).andExpect(jsonPath("$.incoming", hasSize(0)));
        read(CAROL, "/trades").andExpect(jsonPath("$.incoming", hasSize(0))).andExpect(jsonPath("$.league", hasSize(0)));

        long tradeId = tradeRows.ofTeam(id, bob.getId(), org.springframework.data.domain.PageRequest.of(0, 1)).get(0).getId();
        send(CAROL, "/trades/" + tradeId + "/accept", "").andExpect(status().isForbidden());
        send(BOB, "/trades/" + tradeId + "/accept", "").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("EXECUTED"));
        read(CAROL, "/trades").andExpect(jsonPath("$.league", hasSize(1)))
                .andExpect(jsonPath("$.league[0].message").doesNotExist());
        read(CAROL, "/transactions").andExpect(jsonPath("$.entries[0].type").value("TRADE"))
                .andExpect(jsonPath("$.entries[0].swaps", hasSize(1))).andExpect(jsonPath("$.hasMore").value(false));
        send(BOB, "/trades/" + tradeId + "/accept", "").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This offer has already been accepted."));
    }

    @Test
    void onlyManagersReviewTradesAndChangeTheRules() throws Exception {
        MockHttpServletRequestBuilder change = put("/leagues/" + id + "/trades/settings").contentType("application/json")
                .content("{\"reviewEnabled\":true,\"addsPerMonth\":2}");
        as(ALICE, change).andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(containsString("commissioner")));
        as(ADMIN, put("/leagues/" + id + "/trades/settings").contentType("application/json")
                .content("{\"reviewEnabled\":true,\"addsPerMonth\":2}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewEnabled").value(true)).andExpect(jsonPath("$.botsTrade").value(true))
                .andExpect(jsonPath("$.addsPerMonth").value(2));
        read(ALICE, "/trades/settings").andExpect(jsonPath("$.canEdit").value(false))
                .andExpect(jsonPath("$.tradeDeadline").value("2027-04-01T04:00:00Z"));

        Trade trade = trades.accept(id, offer(alice, bob, 1).getId(), bob);
        read(ADMIN, "/trades").andExpect(jsonPath("$.inReview", hasSize(1))).andExpect(jsonPath("$.inReview[0].canVeto").value(true));
        read(CAROL, "/trades").andExpect(jsonPath("$.inReview", hasSize(0)));
        read(ALICE, "/trades").andExpect(jsonPath("$.inReview[0].canVeto").value(false));
        send(ALICE, "/trades/" + trade.getId() + "/veto", "{}").andExpect(status().isForbidden());
        send(ADMIN, "/trades/" + trade.getId() + "/veto", "{\"reason\":\"Collusion\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VETOED"));
        read(BOB, "/transactions").andExpect(jsonPath("$.entries[0].type").value("VETO"))
                .andExpect(jsonPath("$.entries[0].reason").value("Collusion"));
        read(CAROL, "/transactions").andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void addingAndClaimingOverHttp() throws Exception {
        String dropped = held(alice, 1);
        String added = free(1, 0);
        read(ALICE, "/free-agents?spot=1").andExpect(jsonPath("$.addsLeft").value(1)).andExpect(jsonPath("$.roster", hasSize(6)))
                .andExpect(jsonPath("$.stocks[0].ticker").value(added)).andExpect(jsonPath("$.window.label").value("Jan 2027"));
        send(ALICE, "/moves", "{\"add\":\"" + added + "\",\"drop\":\"" + dropped + "\"}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.added").value(true)).andExpect(jsonPath("$.effectiveLabel").value("Jan 2027"));
        String move = "{\"add\":\"" + dropped + "\",\"drop\":\"" + held(bob, 1) + "\"";
        send(BOB, "/moves", move + "}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("on waivers until Dec 12, 10:00 AM ET")));
        send(BOB, "/moves", move + ",\"claim\":true}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.added").value(false)).andExpect(jsonPath("$.claim.status").value("PENDING"));
        read(CAROL, "/free-agents").andExpect(jsonPath("$.claims", hasSize(0)));
        // Nothing but a visit is needed to settle it once the waivers are over.
        clock.advance(Duration.ofHours(48));
        read(BOB, "/free-agents").andExpect(jsonPath("$.claims[0].status").value("WON"));
        read(CAROL, "/transactions?size=1").andExpect(jsonPath("$.total").value(2)).andExpect(jsonPath("$.hasMore").value(true))
                .andExpect(jsonPath("$.entries[0].viaWaivers").value(true)).andExpect(jsonPath("$.entries[0].add").value(dropped));
    }

    @Test
    void theTradeDeskShowsEveryRosterAndWhichBotsHaveBeenAsked() throws Exception {
        Team bot = bot();
        offer(alice, bot, 1);
        read(ALICE, "/trades/rosters").andExpect(status().isOk()).andExpect(jsonPath("$.teams", hasSize(6)))
                .andExpect(jsonPath("$.teams[?(@.team.id == " + bot.getId() + ")].canOffer").value(false))
                .andExpect(jsonPath("$.teams[?(@.team.id == " + bob.getId() + ")].canOffer").value(true))
                .andExpect(jsonPath("$.teams[?(@.team.id == " + alice.getId() + ")].mine").value(true))
                .andExpect(jsonPath("$.teams[0].stocks", hasSize(6)));
    }

    @Test
    void theCommissionerRunsTheTradeRulesWithoutBeingASiteAdmin() throws Exception {
        League run = current();
        run.setCommissionerEmail(CAROL);
        leagues.save(run);
        String rules = "{\"reviewEnabled\":true,\"addsPerMonth\":1}";

        as(BOB, put("/leagues/" + id + "/trades/settings").contentType("application/json").content(rules))
                .andExpect(status().isForbidden());
        as(CAROL, put("/leagues/" + id + "/trades/settings").contentType("application/json").content(rules))
                .andExpect(status().isOk()).andExpect(jsonPath("$.canEdit").value(true));

        Trade trade = trades.accept(id, offer(alice, bob, 1).getId(), bob);
        send(CAROL, "/trades/" + trade.getId() + "/veto", "{}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VETOED"));
    }

    @Test
    void theStockPageShowsWhoHoldsAStockAfterAPickup() throws Exception {
        String added = free(1, 0);
        read(ALICE, "/stocks/" + added).andExpect(jsonPath("$.ownership.available").value(true));

        send(ALICE, "/moves", "{\"add\":\"" + added + "\",\"drop\":\"" + held(alice, 1) + "\"}").andExpect(status().isCreated());

        read(BOB, "/stocks/" + added).andExpect(jsonPath("$.ownership.available").value(false))
                .andExpect(jsonPath("$.ownership.owner.teamId").value(alice.getId()))
                .andExpect(jsonPath("$.ownership.canAdd").value(false));
    }

    @Test
    void anOfferBecomesATradesEmailThatThePlayerCanTurnOff() throws Exception {
        read(BOB, "/trades").andExpect(status().isOk()); // signs Bob up, so he has an inbox
        long bobsId = users.findByEmail(BOB).orElseThrow().getId();

        offer(alice, bob, 1);

        assertTrue(emails.findByUserIdAndKindAndSentAtIsNullOrderByIdAsc(bobsId, "TRADES").stream()
                .anyMatch(mail -> mail.getSubject().contains("trade offer from") && mail.getBody().contains("/trades")));
    }
}
