package com.chemistshop.billing;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

public record BillInput(
        @NotEmpty @Size(max = 100) List<@Valid BillLineInput> items) {
}
