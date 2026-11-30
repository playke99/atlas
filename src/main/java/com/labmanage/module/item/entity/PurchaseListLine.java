package com.labmanage.module.item.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.labmanage.common.core.BaseEntity;

import java.math.BigDecimal;

@TableName("purchase_list_line")
public class PurchaseListLine extends BaseEntity {

    private Long purchaseListId;
    private Long materialId;
    private String materialTypeSnapshot;
    private String materialNameSnapshot;
    private String specificationSnapshot;
    private String baseUnitSnapshot;
    private BigDecimal quantity;
    private String sourceType;
    private String remark;
    private Integer version;

    public Long getPurchaseListId() { return purchaseListId; }
    public void setPurchaseListId(Long purchaseListId) { this.purchaseListId = purchaseListId; }
    public Long getMaterialId() { return materialId; }
    public void setMaterialId(Long materialId) { this.materialId = materialId; }
    public String getMaterialTypeSnapshot() { return materialTypeSnapshot; }
    public void setMaterialTypeSnapshot(String materialTypeSnapshot) { this.materialTypeSnapshot = materialTypeSnapshot; }
    public String getMaterialNameSnapshot() { return materialNameSnapshot; }
    public void setMaterialNameSnapshot(String materialNameSnapshot) { this.materialNameSnapshot = materialNameSnapshot; }
    public String getSpecificationSnapshot() { return specificationSnapshot; }
    public void setSpecificationSnapshot(String specificationSnapshot) { this.specificationSnapshot = specificationSnapshot; }
    public String getBaseUnitSnapshot() { return baseUnitSnapshot; }
    public void setBaseUnitSnapshot(String baseUnitSnapshot) { this.baseUnitSnapshot = baseUnitSnapshot; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public String getSourceType() { return sourceType; }
    public void setSourceType(String sourceType) { this.sourceType = sourceType; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
    public Integer getVersion() { return version; }
    public void setVersion(Integer version) { this.version = version; }
}
