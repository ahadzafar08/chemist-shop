package com.chemistshop.billing;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CancelBillInput(@NotBlank @Size(max = 500) String reason) {
}
