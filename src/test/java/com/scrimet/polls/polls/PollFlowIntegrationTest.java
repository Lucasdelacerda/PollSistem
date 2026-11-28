package com.scrimet.polls.polls;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.scrimet.polls.polls.controller.PollsController;
import com.scrimet.polls.polls.services.PollResultsService;
import com.scrimet.polls.polls.services.PollResultsStreamService;
import com.scrimet.polls.polls.services.PollsService;
import com.scrimet.polls.votes.services.VoteService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PollFlowIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void createsUsersAndValidatesUserRequests() throws Exception {
        String email = uniqueEmail();
        String requestBody = objectMapper.writeValueAsString(Map.of("name", "Voter", "email", email, "password", "secret123"));

        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.name").value("Voter"))
                .andExpect(jsonPath("$.user.email").value(email))
                .andExpect(jsonPath("$.token").isNotEmpty());

        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Invalid", "email", "not-an-email", "password", "secret123"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Invalid", "email", "user@example.org", "password", "secret123"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void loginIssuesJwtAndRejectsInvalidCredentials() throws Exception {
        TestUser user = createUser("login");
        mockMvc.perform(post("/users/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", user.email(),
                                "password", "secret123"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.id").value(user.id()));

        mockMvc.perform(post("/users/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", user.email(),
                                "password", "wrong-password"
                        ))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createsListsAndRetrievesPolls() throws Exception {
        TestUser owner = createUser("owner");
        String title = "Poll-" + UUID.randomUUID();
        CreatedPoll poll = createPoll(owner, title);

        MvcResult listResult = mockMvc.perform(get("/polls"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode polls = objectMapper.readTree(listResult.getResponse().getContentAsString());
        boolean found = false;
        for (JsonNode item : polls) {
            if (title.equals(item.get("title").asText())) {
                found = true;
                break;
            }
        }
        assertTrue(found, "The created poll should appear in the poll list");

        mockMvc.perform(get("/poll/{pollId}", poll.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value(title))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.options.length()").value(2));
    }

    @Test
    void rejectsInvalidPollCreationRequests() throws Exception {
        TestUser owner = createUser("creator");
        String validFinishDate = LocalDateTime.now().plusDays(1).withNano(0).toString();

        mockMvc.perform(post("/poll")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pollRequest("Unknown owner", validFinishDate, List.of("First", "Second"))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/poll")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .param("userId", Long.toString(owner.id() + 999_999))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pollRequest("Expired", LocalDateTime.now().minusHours(1).toString(),
                                List.of("First", "Second"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/poll")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .param("userId", Long.toString(owner.id() + 999_999))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pollRequest("Too few options", validFinishDate, List.of("Only one"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/poll")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .param("userId", Long.toString(owner.id() + 999_999))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pollRequest("Authenticated owner", validFinishDate, List.of("First", "Second"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(owner.id()));
    }

    @Test
    void votesOnceAndReturnsUpdatedRankedResults() throws Exception {
        TestUser owner = createUser("owner");
        TestUser firstVoter = createUser("first-voter");
        TestUser secondVoter = createUser("second-voter");
        CreatedPoll poll = createPoll(owner, "Voting-" + UUID.randomUUID());

        mockMvc.perform(post("/polls/{pollId}/vote", poll.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(firstVoter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(voteRequest(poll.firstOptionId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVotes").value(1));

        mockMvc.perform(post("/polls/{pollId}/vote", poll.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(firstVoter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(voteRequest(poll.secondOptionId())))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/polls/{pollId}/vote", poll.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(secondVoter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(voteRequest(poll.secondOptionId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVotes").value(2));

        MvcResult resultsResult = mockMvc.perform(get("/polls/{pollId}/results", poll.id())
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ranking[0].votes").value(1))
                .andExpect(jsonPath("$.ranking[0].rank").value(1))
                .andExpect(jsonPath("$.ranking[1].rank").value(1))
                .andExpect(jsonPath("$.winners.length()").value(2))
                .andReturn();
        JsonNode results = objectMapper.readTree(resultsResult.getResponse().getContentAsString());
        assertEquals(2, results.get("totalVotes").asInt());
        assertEquals(50.0, results.get("ranking").get(0).get("percentage").doubleValue());
    }

    @Test
    void rejectsUnauthenticatedVotesAndInvalidOptions() throws Exception {
        TestUser owner = createUser("owner");
        TestUser voter = createUser("voter");
        CreatedPoll poll = createPoll(owner, "Vote validation-" + UUID.randomUUID());
        CreatedPoll otherPoll = createPoll(owner, "Other poll-" + UUID.randomUUID());

        mockMvc.perform(post("/polls/{pollId}/vote", poll.id())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(voteRequest(poll.firstOptionId())))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/polls/{pollId}/vote", poll.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(voteRequest(poll.firstOptionId())))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/polls/{pollId}/vote", poll.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(voter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(voteRequest(poll.firstOptionId() + 999_999)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/polls/{pollId}/vote", poll.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(voter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(voteRequest(otherPoll.firstOptionId())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void onlyCreatorCanEditPollAndChangingAnOptionClearsItsVotes() throws Exception {
        TestUser owner = createUser("owner");
        TestUser firstVoter = createUser("first-voter");
        TestUser secondVoter = createUser("second-voter");
        TestUser thirdVoter = createUser("third-voter");
        CreatedPoll poll = createPoll(owner, "Editable-" + UUID.randomUUID());

        mockMvc.perform(post("/polls/{pollId}/vote", poll.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(firstVoter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(voteRequest(poll.firstOptionId())))
                .andExpect(status().isOk());
        mockMvc.perform(post("/polls/{pollId}/vote", poll.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(secondVoter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(voteRequest(poll.firstOptionId())))
                .andExpect(status().isOk());
        mockMvc.perform(post("/polls/{pollId}/vote", poll.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(thirdVoter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(voteRequest(poll.secondOptionId())))
                .andExpect(status().isOk());

        List<Map<String, Object>> options = List.of(
                Map.of("id", poll.firstOptionId(), "text", "Changed first"),
                Map.of("id", poll.secondOptionId(), "text", "Second"),
                Map.of("text", "New option")
        );
        mockMvc.perform(put("/poll/{pollId}", poll.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatePollRequest("Updated title", "Updated question", options)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Updated title"))
                .andExpect(jsonPath("$.question").value("Updated question"))
                .andExpect(jsonPath("$.options.length()").value(3));

        mockMvc.perform(get("/polls/{pollId}/results", poll.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVotes").value(1))
                .andExpect(jsonPath("$.ranking[0].optionId").value(poll.secondOptionId()))
                .andExpect(jsonPath("$.ranking[0].votes").value(1));

        mockMvc.perform(put("/poll/{pollId}", poll.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(thirdVoter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatePollRequest("Not allowed", "Not allowed", options)))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/poll/{pollId}", poll.id())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatePollRequest("Not allowed", "Not allowed", options)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void finishesCancelsAndDeletesPolls() throws Exception {
        TestUser owner = createUser("owner");
        TestUser otherUser = createUser("other-user");
        CreatedPoll pollToFinish = createPoll(owner, "Finish-" + UUID.randomUUID());

        mockMvc.perform(patch("/polls/{pollId}/finish", pollToFinish.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        mockMvc.perform(patch("/polls/{pollId}/finish", pollToFinish.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherUser)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/polls/{pollId}/vote", pollToFinish.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(voteRequest(pollToFinish.firstOptionId())))
                .andExpect(status().isConflict());

        CreatedPoll pollToCancel = createPoll(owner, "Cancel-" + UUID.randomUUID());
        mockMvc.perform(patch("/polls/{pollId}/cancel", pollToCancel.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(post("/polls/{pollId}/vote", pollToCancel.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(voteRequest(pollToCancel.firstOptionId())))
                .andExpect(status().isConflict());

        CreatedPoll pollToDelete = createPoll(owner, "Delete-" + UUID.randomUUID());
        mockMvc.perform(delete("/poll/{pollId}", pollToDelete.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherUser)))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/poll/{pollId}", pollToDelete.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/poll/{pollId}", pollToDelete.id()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/polls/{pollId}/results", pollToDelete.id()))
                .andExpect(status().isNotFound());
    }

    private TestUser createUser(String name) throws Exception {
        String email = uniqueEmail();
        MvcResult result = mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", name, "email", email, "password", "secret123"))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        return new TestUser(response.get("user").get("id").asLong(), email, response.get("token").asText());
    }

    private CreatedPoll createPoll(TestUser owner, String title) throws Exception {
        MvcResult result = mockMvc.perform(post("/poll")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pollRequest(
                                title,
                                LocalDateTime.now().plusDays(1).withNano(0).toString(),
                                List.of("First", "Second")
                        )))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode poll = objectMapper.readTree(result.getResponse().getContentAsString());
        assertEquals("OPEN", poll.get("status").asText());
        return new CreatedPoll(
                poll.get("id").asLong(),
                poll.get("options").get(0).get("id").asLong(),
                poll.get("options").get(1).get("id").asLong()
        );
    }

    private String pollRequest(String title, String finishDate, List<String> options) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "title", title,
                "question", "Choose one",
                "finishDate", finishDate,
                "options", options
        ));
    }

    private String voteRequest(long optionId) throws Exception {
        return objectMapper.writeValueAsString(Map.of("optionId", optionId));
    }

    private String updatePollRequest(String title, String question, List<?> options) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "title", title,
                "question", question,
                "options", options
        ));
    }

    private String bearer(TestUser user) {
        return "Bearer " + user.token();
    }

    private String uniqueEmail() {
        return UUID.randomUUID() + "@example.test";
    }

    private record CreatedPoll(long id, long firstOptionId, long secondOptionId) {
    }

    private record TestUser(long id, String email, String token) {
    }
    @Test
    void mapsTheServerSentEventsEndpoint() throws Exception {
        PollsService pollsService = mock(PollsService.class);
        VoteService voteService = mock(VoteService.class);
        PollResultsService pollResultsService = mock(PollResultsService.class);
        PollResultsStreamService streamService = mock(PollResultsStreamService.class);
        SseEmitter emitter = new SseEmitter();
        when(streamService.subscribe(7L)).thenReturn(emitter);

        MockMvc sseMockMvc = MockMvcBuilders.standaloneSetup(
                new PollsController(pollsService, voteService, pollResultsService, streamService)
        ).build();

        MvcResult result = sseMockMvc.perform(get("/polls/{pollId}/results", 7L)
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted())
                .andReturn();

        assertEquals(200, result.getResponse().getStatus());
        verify(streamService).subscribe(7L);
        emitter.complete();
    }
}
