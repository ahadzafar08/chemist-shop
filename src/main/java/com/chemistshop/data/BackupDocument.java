package com.chemistshop.data;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record BackupDocument(
        int formatVersion,
        String shopId,
        Instant createdAt,
        Map<String, List<Map<String, String>>> tables) {
}
