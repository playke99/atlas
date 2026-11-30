package com.labmanage.module.item.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.labmanage.common.core.BaseEntity;

import java.time.Instant;

@TableName("purchase_analysis_run")
public class PurchaseAnalysisRun extends BaseEntity {

    private String triggerType;
    private String status;
    private Instant analysisStartAt;
    private Instant analysisEndAt;
    private Integer analysisDays;
    private Integer targetCoverageDays;
    private Integer evaluatedCount;
    private Integer recommendedCount;
    private String errorMessage;
    private Instant startedAt;
    private Instant finishedAt;

    public String getTriggerType() { return triggerType; }
    public void setTriggerType(String triggerType) { this.triggerType = triggerType; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getAnalysisStartAt() { return analysisStartAt; }
    public void setAnalysisStartAt(Instant analysisStartAt) { this.analysisStartAt = analysisStartAt; }
    public Instant getAnalysisEndAt() { return analysisEndAt; }
    public void setAnalysisEndAt(Instant analysisEndAt) { this.analysisEndAt = analysisEndAt; }
    public Integer getAnalysisDays() { return analysisDays; }
    public void setAnalysisDays(Integer analysisDays) { this.analysisDays = analysisDays; }
    public Integer getTargetCoverageDays() { return targetCoverageDays; }
    public void setTargetCoverageDays(Integer targetCoverageDays) { this.targetCoverageDays = targetCoverageDays; }
    public Integer getEvaluatedCount() { return evaluatedCount; }
    public void setEvaluatedCount(Integer evaluatedCount) { this.evaluatedCount = evaluatedCount; }
    public Integer getRecommendedCount() { return recommendedCount; }
    public void setRecommendedCount(Integer recommendedCount) { this.recommendedCount = recommendedCount; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public void setFinishedAt(Instant finishedAt) { this.finishedAt = finishedAt; }
}
