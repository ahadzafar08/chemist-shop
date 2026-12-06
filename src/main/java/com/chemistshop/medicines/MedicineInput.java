package com.chemistshop.medicines;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MedicineInput(
        @NotBlank @Size(max = 255) String brandName,
        @NotBlank @Size(max = 500) String composition,
        @NotBlank @Size(max = 120) String strength,
        @NotBlank @Size(max = 120) String dosageForm,
        boolean allowLooseSale) {
}
