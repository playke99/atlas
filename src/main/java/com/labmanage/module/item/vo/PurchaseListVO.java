package com.labmanage.module.item.vo;

import java.math.BigDecimal;
import java.util.List;

public record PurchaseListVO(
        String id,
        String listNo,
        String status,
        String remark,
        Integer version,
        List<Line> lines
) {
    public record Line(
            String id,
            String materialId,
            String materialType,
            String materialName,
            String specification,
            String baseUnit,
            BigDecimal quantity,
            String sourceType,
            String remark,
            Integer version
    ) {
    }
}
