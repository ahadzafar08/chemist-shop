package com.chemistshop.billing;

import jakarta.validation.constraints.NotNull;

public record ConfirmBillInput(@NotNull PaymentMethod paymentMethod) {
}
