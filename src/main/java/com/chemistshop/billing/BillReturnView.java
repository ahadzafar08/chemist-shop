package com.chemistshop.billing;

import java.util.List;

public record BillReturnView(BillReturn billReturn, List<BillReturnLine> items, BillRefund refund) {
}
