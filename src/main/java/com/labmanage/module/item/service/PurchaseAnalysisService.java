package com.labmanage.module.item.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.labmanage.common.exception.BusinessException;
import com.labmanage.common.result.ResultCode;
import com.labmanage.common.utils.SecurityUtils;
import com.labmanage.module.item.entity.Material;
import com.labmanage.module.item.entity.MaterialReservation;
import com.labmanage.module.item.entity.PurchaseAnalysisRun;
import com.labmanage.module.item.entity.PurchaseList;
import com.labmanage.module.item.entity.PurchaseListLine;
import com.labmanage.module.item.entity.PurchaseRecommendation;
import com.labmanage.module.item.entity.StockBalance;
import com.labmanage.module.item.enums.MaterialType;
import com.labmanage.module.item.mapper.MaterialMapper;
import com.labmanage.module.item.mapper.MaterialReservationMapper;
import com.labmanage.module.item.mapper.PurchaseAnalysisMapper;
import com.labmanage.module.item.mapper.PurchaseAnalysisRunMapper;
import com.labmanage.module.item.mapper.PurchaseListLineMapper;
import com.labmanage.module.item.mapper.PurchaseListMapper;
import com.labmanage.module.item.mapper.PurchaseRecommendationMapper;
import com.labmanage.module.item.mapper.StockBalanceMapper;
import com.labmanage.module.item.vo.PurchaseAnalysisRunVO;
import com.labmanage.module.item.vo.PurchaseRecommendationVO;
import com.labmanage.roles.service.SysScopeService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PurchaseAnalysisService {

    private static final int ANALYSIS_DAYS = 30;
    private static final int TARGET_COVERAGE_DAYS = 30;

    private final MaterialMapper materialMapper;
    private final PurchaseAnalysisMapper analysisMapper;
    private final StockBalanceMapper balanceMapper;
    private final MaterialReservationMapper reservationMapper;
    private final PurchaseAnalysisRunMapper runMapper;
    private final PurchaseRecommendationMapper recommendationMapper;
    private final PurchaseListMapper listMapper;
    private final PurchaseListLineMapper lineMapper;
    private final ItemTimeService timeService;
    private final SysScopeService scopeService;
    private final TransactionTemplate transactionTemplate;

    public PurchaseAnalysisService(MaterialMapper materialMapper,
                                   PurchaseAnalysisMapper analysisMapper,
                                   StockBalanceMapper balanceMapper,
                                   MaterialReservationMapper reservationMapper,
                                   PurchaseAnalysisRunMapper runMapper,
                                   PurchaseRecommendationMapper recommendationMapper,
                                   PurchaseListMapper listMapper,
                                   PurchaseListLineMapper lineMapper,
                                   ItemTimeService timeService,
                                   SysScopeService scopeService,
                                   TransactionTemplate transactionTemplate) {
        this.materialMapper = materialMapper;
        this.analysisMapper = analysisMapper;
        this.balanceMapper = balanceMapper;
        this.reservationMapper = reservationMapper;
        this.runMapper = runMapper;
        this.recommendationMapper = recommendationMapper;
        this.listMapper = listMapper;
        this.lineMapper = lineMapper;
        this.timeService = timeService;
        this.scopeService = scopeService;
        this.transactionTemplate = transactionTemplate;
    }

    public synchronized PurchaseAnalysisRunVO analyze(String triggerType) {
        if (!"MANUAL".equals(triggerType) && !"SCHEDULED".equals(triggerType)) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "推荐分析触发类型不正确");
        }
        if ("MANUAL".equals(triggerType)) {
            scopeService.requireAllWrite();
        }
        Long running = runMapper.selectCount(Wrappers.<PurchaseAnalysisRun>lambdaQuery()
                .eq(PurchaseAnalysisRun::getStatus, "RUNNING"));
        if (running != null && running > 0) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(), "已有进货推荐分析正在执行");
        }
        Instant now = timeService.now();
        LocalDate today = timeService.shanghaiDate(now);
        Instant startAt = today.minusDays(ANALYSIS_DAYS - 1L).atStartOfDay(ItemTimeService.SHANGHAI).toInstant();
        Long operatorId = SecurityUtils.isLogin() ? SecurityUtils.currentUserId() : null;
        PurchaseAnalysisRun run = new PurchaseAnalysisRun();
        run.setId(IdWorker.getId());
        run.setTriggerType(triggerType);
        run.setStatus("RUNNING");
        run.setAnalysisStartAt(startAt);
        run.setAnalysisEndAt(now);
        run.setAnalysisDays(ANALYSIS_DAYS);
        run.setTargetCoverageDays(TARGET_COVERAGE_DAYS);
        run.setEvaluatedCount(0);
        run.setRecommendedCount(0);
        run.setStartedAt(now);
        runMapper.insert(run);
        try {
            List<Material> materials = materialMapper.selectList(Wrappers.<Material>lambdaQuery()
                    .eq(Material::getMaterialType, MaterialType.CONSUMABLE)
                    .eq(Material::getEnabled, 1)
                    .orderByAsc(Material::getId));
            List<PurchaseRecommendation> recommendations = buildRecommendations(run, materials, startAt, now);
            transactionTemplate.executeWithoutResult(status -> {
                for (PurchaseRecommendation recommendation : recommendations) {
                    recommendationMapper.insert(recommendation);
                }
                recommendationMapper.supersedePendingExcept(run.getId(), now, operatorId);
                run.setEvaluatedCount(materials.size());
                run.setRecommendedCount(recommendations.size());
                run.setStatus("SUCCEEDED");
                run.setFinishedAt(now);
                runMapper.updateById(run);
            });
        } catch (Exception exception) {
            run.setStatus("FAILED");
            run.setFinishedAt(timeService.now());
            run.setErrorMessage(shortError(exception));
            runMapper.updateById(run);
            throw exception;
        }
        return toRunVO(run);
    }

    public PurchaseAnalysisRunVO latestRun() {
        scopeService.requireAllWrite();
        PurchaseAnalysisRun run = runMapper.selectOne(Wrappers.<PurchaseAnalysisRun>lambdaQuery()
                .orderByDesc(PurchaseAnalysisRun::getCreateTime)
                .last("LIMIT 1"));
        return run == null ? null : toRunVO(run);
    }

    public List<PurchaseRecommendationVO> recommendations(String status, Long runId) {
        scopeService.requireAllWrite();
        Long effectiveRunId = runId;
        if (effectiveRunId == null) {
            PurchaseAnalysisRun latest = runMapper.selectOne(Wrappers.<PurchaseAnalysisRun>lambdaQuery()
                    .eq(PurchaseAnalysisRun::getStatus, "SUCCEEDED")
                    .orderByDesc(PurchaseAnalysisRun::getFinishedAt)
                    .last("LIMIT 1"));
            if (latest == null) {
                return List.of();
            }
            effectiveRunId = latest.getId();
        }
        return recommendationMapper.selectList(Wrappers.<PurchaseRecommendation>lambdaQuery()
                        .eq(PurchaseRecommendation::getRunId, effectiveRunId)
                        .eq(status != null && !status.isBlank(), PurchaseRecommendation::getStatus, status)
                        .orderByDesc(PurchaseRecommendation::getRecommendedQuantity)
                        .orderByAsc(PurchaseRecommendation::getId)
                        .last("LIMIT 200"))
                .stream().map(this::toRecommendationVO).toList();
    }

    private List<PurchaseRecommendation> buildRecommendations(PurchaseAnalysisRun run,
                                                               List<Material> materials,
                                                               Instant startAt,
                                                               Instant endAt) {
        Map<Long, PurchaseAnalysisMapper.IssueMetric> issueMetrics = analysisMapper
                .selectIssueMetrics(startAt, endAt).stream().collect(Collectors.toMap(
                        PurchaseAnalysisMapper.IssueMetric::materialId, Function.identity()));
        Map<Long, PurchaseAnalysisMapper.LossMetric> lossMetrics = analysisMapper
                .selectLossMetrics(startAt, endAt).stream().collect(Collectors.toMap(
                        PurchaseAnalysisMapper.LossMetric::materialId, Function.identity()));
        Map<Long, BigDecimal> cartQuantities = currentCartQuantities();
        return materials.stream()
                .map(material -> buildRecommendation(run, material,
                        issueMetrics.get(material.getId()), lossMetrics.get(material.getId()),
                        cartQuantities.getOrDefault(material.getId(), BigDecimal.ZERO), endAt))
                .filter(Objects::nonNull)
                .toList();
    }

    private PurchaseRecommendation buildRecommendation(PurchaseAnalysisRun run,
                                                        Material material,
                                                        PurchaseAnalysisMapper.IssueMetric issue,
                                                        PurchaseAnalysisMapper.LossMetric loss,
                                                        BigDecimal cartQuantity,
                                                        Instant now) {
        BigDecimal issued = issue == null ? BigDecimal.ZERO : issue.issuedQuantity();
        BigDecimal returned = issue == null ? BigDecimal.ZERO : issue.returnedQuantity();
        BigDecimal issueConsumed = issue == null ? BigDecimal.ZERO : issue.consumedQuantity();
        BigDecimal issueLost = issue == null ? BigDecimal.ZERO : issue.lostQuantity();
        BigDecimal issueDamaged = issue == null ? BigDecimal.ZERO : issue.damagedQuantity();
        BigDecimal outstanding = issued.subtract(returned).subtract(issueConsumed)
                .subtract(issueLost).subtract(issueDamaged).max(BigDecimal.ZERO);
        BigDecimal consumed = loss == null ? BigDecimal.ZERO : loss.consumedQuantity();
        BigDecimal lost = loss == null ? BigDecimal.ZERO : loss.lostQuantity();
        BigDecimal damaged = loss == null ? BigDecimal.ZERO : loss.damagedQuantity();
        BigDecimal estimatedUsage = consumed.add(lost).add(damaged).add(outstanding);
        if (estimatedUsage.signum() <= 0) {
            return null;
        }
        Instant firstUsage = earliest(issue == null ? null : issue.firstUsageAt(), loss == null ? null : loss.firstUsageAt());
        Instant lastUsage = latest(issue == null ? null : issue.lastUsageAt(), loss == null ? null : loss.lastUsageAt());
        int usageDays = usageDays(firstUsage, lastUsage, run.getAnalysisDays());
        BigDecimal dailyUsage = estimatedUsage.divide(BigDecimal.valueOf(usageDays), 6, RoundingMode.HALF_UP);
        BigDecimal targetStock = estimatedUsage.multiply(BigDecimal.valueOf(run.getTargetCoverageDays()))
                .divide(BigDecimal.valueOf(usageDays), 0, RoundingMode.CEILING);
        BigDecimal available = balanceMapper.selectByMaterialId(material.getId(), false).stream()
                .map(StockBalance::getAvailableQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal reserved = reservationMapper.selectList(Wrappers.<MaterialReservation>lambdaQuery()
                        .eq(MaterialReservation::getMaterialId, material.getId())
                        .eq(MaterialReservation::getStatus, "ACTIVE")
                        .apply("reserved_quantity > consumed_quantity + released_quantity"))
                .stream()
                .map(item -> item.getReservedQuantity().subtract(item.getConsumedQuantity())
                        .subtract(item.getReleasedQuantity()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal usableStock = available.subtract(reserved).max(BigDecimal.ZERO);
        BigDecimal recommended = targetStock.subtract(usableStock).subtract(cartQuantity)
                .max(BigDecimal.ZERO).setScale(0, RoundingMode.CEILING);
        if (recommended.signum() <= 0) {
            return null;
        }
        PurchaseRecommendation recommendation = new PurchaseRecommendation();
        recommendation.setId(IdWorker.getId());
        recommendation.setRunId(run.getId());
        recommendation.setMaterialId(material.getId());
        recommendation.setMaterialNameSnapshot(material.getMaterialName());
        recommendation.setSpecificationSnapshot(material.getSpecification());
        recommendation.setBaseUnitSnapshot(material.getBaseUnit());
        recommendation.setIssuedQuantity(issued);
        recommendation.setReturnedQuantity(returned);
        recommendation.setConsumedQuantity(consumed);
        recommendation.setLostQuantity(lost);
        recommendation.setDamagedQuantity(damaged);
        recommendation.setOutstandingIssueQuantity(outstanding);
        recommendation.setEstimatedUsageQuantity(estimatedUsage);
        recommendation.setUsageDays(usageDays);
        recommendation.setDailyUsageQuantity(dailyUsage);
        recommendation.setTargetStockQuantity(targetStock);
        recommendation.setAvailableQuantity(available);
        recommendation.setReservedQuantity(reserved);
        recommendation.setCartQuantity(cartQuantity);
        recommendation.setRecommendedQuantity(recommended);
        recommendation.setReasonText(String.format(
                "近%d天估算使用%s%s，有效使用%d天，目标覆盖%d天；可用库存%s，有效预占%s，清单已计划%s，建议补货%s%s。",
                run.getAnalysisDays(), plain(estimatedUsage), material.getBaseUnit(), usageDays,
                run.getTargetCoverageDays(), plain(available), plain(reserved), plain(cartQuantity),
                plain(recommended), material.getBaseUnit()));
        recommendation.setStatus("PENDING");
        recommendation.setCreateUserId(run.getCreateUserId());
        recommendation.setUpdateUserId(run.getUpdateUserId());
        return recommendation;
    }

    private Map<Long, BigDecimal> currentCartQuantities() {
        PurchaseList list = listMapper.selectOpen();
        if (list == null) {
            return Map.of();
        }
        return lineMapper.selectList(Wrappers.<PurchaseListLine>lambdaQuery()
                        .eq(PurchaseListLine::getPurchaseListId, list.getId())
                        .eq(PurchaseListLine::getDeleted, 0))
                .stream().collect(Collectors.toMap(PurchaseListLine::getMaterialId,
                        PurchaseListLine::getQuantity, BigDecimal::add));
    }

    private int usageDays(Instant firstUsage, Instant lastUsage, int analysisDays) {
        if (firstUsage == null || lastUsage == null) {
            return 1;
        }
        LocalDate first = timeService.shanghaiDate(firstUsage);
        LocalDate last = timeService.shanghaiDate(lastUsage);
        long days = ChronoUnit.DAYS.between(first, last) + 1;
        return (int) Math.max(1, Math.min(analysisDays, days));
    }

    private Instant earliest(Instant left, Instant right) {
        if (left == null) return right;
        if (right == null) return left;
        return left.isBefore(right) ? left : right;
    }

    private Instant latest(Instant left, Instant right) {
        if (left == null) return right;
        if (right == null) return left;
        return left.isAfter(right) ? left : right;
    }

    private String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private String shortError(Exception exception) {
        String message = exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();
        return message.length() <= 1000 ? message : message.substring(0, 1000);
    }

    private PurchaseAnalysisRunVO toRunVO(PurchaseAnalysisRun run) {
        return new PurchaseAnalysisRunVO(String.valueOf(run.getId()), run.getTriggerType(), run.getStatus(),
                run.getAnalysisStartAt(), run.getAnalysisEndAt(), run.getAnalysisDays(), run.getTargetCoverageDays(),
                run.getEvaluatedCount(), run.getRecommendedCount(), run.getErrorMessage(),
                run.getStartedAt(), run.getFinishedAt());
    }

    private PurchaseRecommendationVO toRecommendationVO(PurchaseRecommendation item) {
        return new PurchaseRecommendationVO(String.valueOf(item.getId()), String.valueOf(item.getRunId()),
                String.valueOf(item.getMaterialId()), item.getMaterialNameSnapshot(), item.getSpecificationSnapshot(),
                item.getBaseUnitSnapshot(), item.getIssuedQuantity(), item.getReturnedQuantity(),
                item.getConsumedQuantity(), item.getLostQuantity(), item.getDamagedQuantity(),
                item.getOutstandingIssueQuantity(), item.getEstimatedUsageQuantity(), item.getUsageDays(),
                item.getDailyUsageQuantity(), item.getTargetStockQuantity(), item.getAvailableQuantity(),
                item.getReservedQuantity(), item.getCartQuantity(), item.getRecommendedQuantity(),
                item.getReasonText(), item.getStatus(), item.getAcceptedQuantity(),
                item.getAcceptedLineId() == null ? null : String.valueOf(item.getAcceptedLineId()),
                item.getDecisionReason(), item.getCreateTime());
    }
}
