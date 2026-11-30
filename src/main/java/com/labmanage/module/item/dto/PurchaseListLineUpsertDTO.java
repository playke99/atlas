package com.labmanage.module.item.dto;

import com.labmanage.module.item.validation.IntegerQuantity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record PurchaseListLineUpsertDTO(
        @NotBlank(message = "物料ID不能为空") String materialId,
        @NotNull(message = "进货数量不能为空")
        @Positive(message = "进货数量必须大于0")
        @IntegerQuantity(message = "进货数量必须为整数") BigDecimal quantity,
        @Size(max = 512, message = "行备注不能超过512字") String remark,
        Integer version
) {
}
