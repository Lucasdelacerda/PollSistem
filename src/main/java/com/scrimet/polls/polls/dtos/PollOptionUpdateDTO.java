package com.scrimet.polls.polls.dtos;

import jakarta.validation.constraints.NotBlank;

public record PollOptionUpdateDTO(Long id, @NotBlank String text) {
}
