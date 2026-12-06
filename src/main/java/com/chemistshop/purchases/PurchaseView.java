package com.chemistshop.purchases;

import java.util.List;

public record PurchaseView(Purchase purchase, List<PurchaseLine> items) {
}
