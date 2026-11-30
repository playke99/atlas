package com.labmanage.module.item.vo;

import java.time.Instant;

public record PurchaseAnalysisRunVO(
        String id,
        String triggerType,
        String status,
        Instant analysisStartAt,
        Instant analysisEndAt,
        Integer analysisDays,
        Integer targetCoverageDays,
        Integer evaluatedCount,
        Integer recommendedCount,
        String errorMessage,
        Instant startedAt,
        Instant finishedAt
) {
}
