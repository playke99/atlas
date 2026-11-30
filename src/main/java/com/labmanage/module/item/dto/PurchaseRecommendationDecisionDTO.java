package com.labmanage.module.item.dto;

import jakarta.validation.constraints.Size;

public record PurchaseRecommendationDecisionDTO(
        @Size(max = 512, message = "处理备注不能超过512字") String reason
) {
}
