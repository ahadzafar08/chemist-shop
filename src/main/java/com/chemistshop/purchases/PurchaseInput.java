package com.chemistshop.purchases;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PurchaseInput(
        @NotBlank @Size(max = 255) String supplierName,
        @NotBlank @Size(max = 120) String supplierBillNumber,
        @NotNull LocalDate supplierBillDate,
        @NotEmpty @Size(max = 100) List<@Valid PurchaseLineInput> items) {
}
