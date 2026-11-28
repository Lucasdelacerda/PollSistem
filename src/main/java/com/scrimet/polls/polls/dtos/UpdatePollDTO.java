package com.scrimet.polls.polls.dtos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record UpdatePollDTO(
        @NotBlank String title,
        @NotBlank String question,
        @NotEmpty @Size(min = 2) List<@NotNull @Valid PollOptionUpdateDTO> options
) {
}
