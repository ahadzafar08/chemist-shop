package com.chemistshop.data;

import java.util.List;

public record ImportResult(
        boolean imported,
        int importedMedicines,
        int importedBatches,
        List<ImportProblem> problems) {
}
