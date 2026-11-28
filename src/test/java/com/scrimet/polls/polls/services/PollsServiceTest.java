package com.scrimet.polls.polls.services;

import com.scrimet.polls.polls.dtos.CreatePollDTO;
import com.scrimet.polls.polls.dtos.PollOptionUpdateDTO;
import com.scrimet.polls.polls.enums.Status;
import com.scrimet.polls.polls.infrastructure.models.Poll;
import com.scrimet.polls.polls.infrastructure.repositories.PollRepository;
import com.scrimet.polls.polloptions.infrastructure.models.PollOptions;
import com.scrimet.polls.polloptions.services.PollOptionsService;
import com.scrimet.polls.users.infrastructure.models.Users;
import com.scrimet.polls.users.infrastructure.repositories.UserRepository;
import com.scrimet.polls.votes.repositories.VoteRepository;
import com.scrimet.polls.polls.dtos.UpdatePollDTO;
import com.scrimet.polls.votes.events.PollVoteRecordedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class PollsServiceTest {
    @Mock
    private PollRepository pollRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PollOptionsService pollOptionsService;

    @Mock
    private VoteRepository voteRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private PollsService pollsService;

    @Test
    void rejectsPollWithFinishDateThatIsNotInTheFuture() {
        Long userId = 1L;
        CreatePollDTO createPollDTO = new CreatePollDTO(
                "Title",
                "Question",
                LocalDateTime.now().minusSeconds(1),
                List.of("First", "Second")
        );

        assertThrows(ResponseStatusException.class, () -> pollsService.createPoll(createPollDTO, userId));
    }

    @Test
    void closesExpiredOpenPolls() {
        Poll poll = new Poll();
        poll.setStatus(Status.OPEN);
        poll.setFinishDate(LocalDateTime.now().minusSeconds(1));
        when(pollRepository.findByStatusAndFinishDateLessThanEqual(eq(Status.OPEN), any(LocalDateTime.class)))
                .thenReturn(List.of(poll));

        pollsService.closeExpiredPolls();

        assertEquals(Status.CLOSED, poll.getStatus());
    }

    @Test
    void allowsCreatorToClosePoll() {
        Long userId = 1L;
        Users creator = new Users();
        creator.setId(userId);
        Poll poll = new Poll();
        poll.setId(2L);
        poll.setUsers(creator);
        poll.setStatus(Status.OPEN);
        poll.setFinishDate(LocalDateTime.now().plusHours(1));
        when(pollRepository.findById(poll.getId())).thenReturn(Optional.of(poll));

        pollsService.finishPoll(poll.getId(), userId);

        assertEquals(Status.CLOSED, poll.getStatus());
    }

    @Test
    void changingAnOptionResetsOnlyItsVotesAndKeepsUnchangedOptions() {
        Poll poll = openPollWithOptions();
        when(pollRepository.findById(poll.getId())).thenReturn(Optional.of(poll));

        pollsService.updatePoll(poll.getId(), 1L, new UpdatePollDTO(
                "Updated title",
                "Updated question",
                List.of(
                        new PollOptionUpdateDTO(10L, "Changed option"),
                        new PollOptionUpdateDTO(11L, "Unchanged option"),
                        new PollOptionUpdateDTO(null, "New option")
                )
        ));

        assertEquals("Updated title", poll.getTitle());
        assertEquals("Updated question", poll.getQuestion());
        assertEquals(0L, poll.getOptions().get(0).getPollQuantity());
        assertEquals("Changed option", poll.getOptions().get(0).getText());
        assertEquals(3L, poll.getOptions().get(1).getPollQuantity());
        assertEquals("Unchanged option", poll.getOptions().get(1).getText());
        assertEquals(3, poll.getOptions().size());
        assertEquals(0L, poll.getOptions().get(2).getPollQuantity());
        verify(voteRepository).deleteByOption_Id(10L);
        verify(voteRepository, never()).deleteByOption_Id(11L);
        verify(voteRepository).deleteByOption_Id(12L);
        verify(eventPublisher).publishEvent(new PollVoteRecordedEvent(poll.getId()));
    }

    @Test
    void rejectsPollEditsFromNonCreators() {
        Poll poll = openPollWithOptions();
        when(pollRepository.findById(poll.getId())).thenReturn(Optional.of(poll));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> pollsService.updatePoll(
                poll.getId(),
                2L,
                new UpdatePollDTO("Title", "Question", List.of(
                        new PollOptionUpdateDTO(10L, "First"),
                        new PollOptionUpdateDTO(11L, "Second")
                ))
        ));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verify(voteRepository, never()).deleteByOption_Id(any());
    }

    private Poll openPollWithOptions() {
        Users creator = new Users();
        creator.setId(1L);
        Poll poll = new Poll();
        poll.setId(2L);
        poll.setUsers(creator);
        poll.setStatus(Status.OPEN);
        poll.setFinishDate(LocalDateTime.now().plusHours(1));

        PollOptions changed = new PollOptions();
        changed.setId(10L);
        changed.setText("Old option");
        changed.setPollQuantity(2L);
        changed.setPoll(poll);
        PollOptions unchanged = new PollOptions();
        unchanged.setId(11L);
        unchanged.setText("Unchanged option");
        unchanged.setPollQuantity(3L);
        unchanged.setPoll(poll);
        PollOptions removed = new PollOptions();
        removed.setId(12L);
        removed.setText("Removed option");
        removed.setPollQuantity(4L);
        removed.setPoll(poll);
        poll.setOptions(new ArrayList<>(List.of(changed, unchanged, removed)));
        return poll;
    }
}
