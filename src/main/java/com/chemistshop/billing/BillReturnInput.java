package com.chemistshop.billing;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record BillReturnInput(
        @NotNull UUID idempotencyKey,
        @NotBlank @Size(max = 500) String reason,
        @NotEmpty @Size(max = 100) List<@NotNull @Valid BillReturnLineInput> items) {
}
