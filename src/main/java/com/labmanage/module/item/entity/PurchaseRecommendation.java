package com.labmanage.module.item.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.labmanage.common.core.BaseEntity;

import java.math.BigDecimal;
import java.time.Instant;

@TableName("purchase_recommendation")
public class PurchaseRecommendation extends BaseEntity {

    private Long runId;
    private Long materialId;
    private String materialNameSnapshot;
    private String specificationSnapshot;
    private String baseUnitSnapshot;
    private BigDecimal issuedQuantity;
    private BigDecimal returnedQuantity;
    private BigDecimal consumedQuantity;
    private BigDecimal lostQuantity;
    private BigDecimal damagedQuantity;
    private BigDecimal outstandingIssueQuantity;
    private BigDecimal estimatedUsageQuantity;
    private Integer usageDays;
    private BigDecimal dailyUsageQuantity;
    private BigDecimal targetStockQuantity;
    private BigDecimal availableQuantity;
    private BigDecimal reservedQuantity;
    private BigDecimal cartQuantity;
    private BigDecimal recommendedQuantity;
    private String reasonText;
    private String status;
    private BigDecimal acceptedQuantity;
    private Long acceptedLineId;
    private Long decisionBy;
    private Instant decisionAt;
    private String decisionReason;

    public Long getRunId() { return runId; }
    public void setRunId(Long runId) { this.runId = runId; }
    public Long getMaterialId() { return materialId; }
    public void setMaterialId(Long materialId) { this.materialId = materialId; }
    public String getMaterialNameSnapshot() { return materialNameSnapshot; }
    public void setMaterialNameSnapshot(String materialNameSnapshot) { this.materialNameSnapshot = materialNameSnapshot; }
    public String getSpecificationSnapshot() { return specificationSnapshot; }
    public void setSpecificationSnapshot(String specificationSnapshot) { this.specificationSnapshot = specificationSnapshot; }
    public String getBaseUnitSnapshot() { return baseUnitSnapshot; }
    public void setBaseUnitSnapshot(String baseUnitSnapshot) { this.baseUnitSnapshot = baseUnitSnapshot; }
    public BigDecimal getIssuedQuantity() { return issuedQuantity; }
    public void setIssuedQuantity(BigDecimal issuedQuantity) { this.issuedQuantity = issuedQuantity; }
    public BigDecimal getReturnedQuantity() { return returnedQuantity; }
    public void setReturnedQuantity(BigDecimal returnedQuantity) { this.returnedQuantity = returnedQuantity; }
    public BigDecimal getConsumedQuantity() { return consumedQuantity; }
    public void setConsumedQuantity(BigDecimal consumedQuantity) { this.consumedQuantity = consumedQuantity; }
    public BigDecimal getLostQuantity() { return lostQuantity; }
    public void setLostQuantity(BigDecimal lostQuantity) { this.lostQuantity = lostQuantity; }
    public BigDecimal getDamagedQuantity() { return damagedQuantity; }
    public void setDamagedQuantity(BigDecimal damagedQuantity) { this.damagedQuantity = damagedQuantity; }
    public BigDecimal getOutstandingIssueQuantity() { return outstandingIssueQuantity; }
    public void setOutstandingIssueQuantity(BigDecimal outstandingIssueQuantity) { this.outstandingIssueQuantity = outstandingIssueQuantity; }
    public BigDecimal getEstimatedUsageQuantity() { return estimatedUsageQuantity; }
    public void setEstimatedUsageQuantity(BigDecimal estimatedUsageQuantity) { this.estimatedUsageQuantity = estimatedUsageQuantity; }
    public Integer getUsageDays() { return usageDays; }
    public void setUsageDays(Integer usageDays) { this.usageDays = usageDays; }
    public BigDecimal getDailyUsageQuantity() { return dailyUsageQuantity; }
    public void setDailyUsageQuantity(BigDecimal dailyUsageQuantity) { this.dailyUsageQuantity = dailyUsageQuantity; }
    public BigDecimal getTargetStockQuantity() { return targetStockQuantity; }
    public void setTargetStockQuantity(BigDecimal targetStockQuantity) { this.targetStockQuantity = targetStockQuantity; }
    public BigDecimal getAvailableQuantity() { return availableQuantity; }
    public void setAvailableQuantity(BigDecimal availableQuantity) { this.availableQuantity = availableQuantity; }
    public BigDecimal getReservedQuantity() { return reservedQuantity; }
    public void setReservedQuantity(BigDecimal reservedQuantity) { this.reservedQuantity = reservedQuantity; }
    public BigDecimal getCartQuantity() { return cartQuantity; }
    public void setCartQuantity(BigDecimal cartQuantity) { this.cartQuantity = cartQuantity; }
    public BigDecimal getRecommendedQuantity() { return recommendedQuantity; }
    public void setRecommendedQuantity(BigDecimal recommendedQuantity) { this.recommendedQuantity = recommendedQuantity; }
    public String getReasonText() { return reasonText; }
    public void setReasonText(String reasonText) { this.reasonText = reasonText; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public BigDecimal getAcceptedQuantity() { return acceptedQuantity; }
    public void setAcceptedQuantity(BigDecimal acceptedQuantity) { this.acceptedQuantity = acceptedQuantity; }
    public Long getAcceptedLineId() { return acceptedLineId; }
    public void setAcceptedLineId(Long acceptedLineId) { this.acceptedLineId = acceptedLineId; }
    public Long getDecisionBy() { return decisionBy; }
    public void setDecisionBy(Long decisionBy) { this.decisionBy = decisionBy; }
    public Instant getDecisionAt() { return decisionAt; }
    public void setDecisionAt(Instant decisionAt) { this.decisionAt = decisionAt; }
    public String getDecisionReason() { return decisionReason; }
    public void setDecisionReason(String decisionReason) { this.decisionReason = decisionReason; }
}
