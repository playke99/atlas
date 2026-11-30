package com.labmanage.module.item.vo;

import java.math.BigDecimal;
import java.time.Instant;

public record PurchaseRecommendationVO(
        String id,
        String runId,
        String materialId,
        String materialName,
        String specification,
        String baseUnit,
        BigDecimal issuedQuantity,
        BigDecimal returnedQuantity,
        BigDecimal consumedQuantity,
        BigDecimal lostQuantity,
        BigDecimal damagedQuantity,
        BigDecimal outstandingIssueQuantity,
        BigDecimal estimatedUsageQuantity,
        Integer usageDays,
        BigDecimal dailyUsageQuantity,
        BigDecimal targetStockQuantity,
        BigDecimal availableQuantity,
        BigDecimal reservedQuantity,
        BigDecimal cartQuantity,
        BigDecimal recommendedQuantity,
        String reasonText,
        String status,
        BigDecimal acceptedQuantity,
        String acceptedLineId,
        String decisionReason,
        Instant createTime
) {
}
