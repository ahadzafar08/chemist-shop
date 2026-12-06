package com.chemistshop.billing;

import java.util.List;

public record BillView(
        Bill bill,
        List<BillLine> items,
        Payment payment,
        List<BillReturnView> returns,
        BillRefund cancellationRefund) {
}
