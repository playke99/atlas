package com.labmanage.module.item.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.labmanage.common.exception.BusinessException;
import com.labmanage.common.result.ResultCode;
import com.labmanage.common.utils.Ids;
import com.labmanage.common.utils.SecurityUtils;
import com.labmanage.module.item.dto.PurchaseListLineUpsertDTO;
import com.labmanage.module.item.dto.PurchaseRecommendationDecisionDTO;
import com.labmanage.module.item.entity.Material;
import com.labmanage.module.item.entity.PurchaseAnalysisRun;
import com.labmanage.module.item.entity.PurchaseList;
import com.labmanage.module.item.entity.PurchaseListLine;
import com.labmanage.module.item.entity.PurchaseRecommendation;
import com.labmanage.module.item.mapper.MaterialMapper;
import com.labmanage.module.item.mapper.PurchaseAnalysisRunMapper;
import com.labmanage.module.item.mapper.PurchaseListLineMapper;
import com.labmanage.module.item.mapper.PurchaseListMapper;
import com.labmanage.module.item.mapper.PurchaseRecommendationMapper;
import com.labmanage.module.item.vo.MaterialOptionVO;
import com.labmanage.module.item.vo.PurchaseListVO;
import com.labmanage.roles.service.SysScopeService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

@Service
public class PurchaseListService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final MaterialMapper materialMapper;
    private final PurchaseListMapper listMapper;
    private final PurchaseListLineMapper lineMapper;
    private final PurchaseAnalysisRunMapper runMapper;
    private final PurchaseRecommendationMapper recommendationMapper;
    private final ItemTimeService timeService;
    private final SysScopeService scopeService;

    public PurchaseListService(MaterialMapper materialMapper,
                               PurchaseListMapper listMapper,
                               PurchaseListLineMapper lineMapper,
                               PurchaseAnalysisRunMapper runMapper,
                               PurchaseRecommendationMapper recommendationMapper,
                               ItemTimeService timeService,
                               SysScopeService scopeService) {
        this.materialMapper = materialMapper;
        this.listMapper = listMapper;
        this.lineMapper = lineMapper;
        this.runMapper = runMapper;
        this.recommendationMapper = recommendationMapper;
        this.timeService = timeService;
        this.scopeService = scopeService;
    }

    public PurchaseListVO current() {
        scopeService.requireAllWrite();
        PurchaseList list = listMapper.selectOpen();
        return toListVO(list);
    }

    public List<MaterialOptionVO> materialOptions(String keyword) {
        scopeService.requireAllWrite();
        String normalized = keyword == null ? "" : keyword.trim();
        return materialMapper.selectList(Wrappers.<Material>lambdaQuery()
                        .eq(Material::getEnabled, 1)
                        .and(!normalized.isEmpty(), wrapper -> wrapper
                                .like(Material::getMaterialName, normalized)
                                .or().like(Material::getSpecification, normalized)
                                .or().like(Material::getSkuCode, normalized))
                        .orderByAsc(Material::getMaterialName)
                        .orderByAsc(Material::getId)
                        .last("LIMIT 50"))
                .stream().map(this::toMaterialOption).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public PurchaseListVO addLine(PurchaseListLineUpsertDTO dto) {
        scopeService.requireAllWrite();
        Material material = requireEnabledMaterial(Ids.parse(dto.materialId()));
        PurchaseList list = requireOpenListForUpdate();
        mergeQuantity(list, material, dto.quantity(), normalizeRemark(dto.remark()), "MANUAL", dto.version());
        return toListVO(listMapper.selectById(list.getId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public PurchaseListVO updateLine(Long lineId, PurchaseListLineUpsertDTO dto) {
        scopeService.requireAllWrite();
        if (dto.version() == null) {
            throw conflict("清单行版本不能为空，请刷新后重试");
        }
        PurchaseList list = requireOpenListForUpdate();
        PurchaseListLine line = requireLineForUpdate(lineId);
        if (!list.getId().equals(line.getPurchaseListId()) || !line.getMaterialId().equals(Ids.parse(dto.materialId()))) {
            throw conflict("清单行不属于当前清单或物料不一致");
        }
        if (Integer.valueOf(1).equals(line.getDeleted())) {
            throw conflict("清单行已删除，请刷新后重试");
        }
        updateActiveLine(line, dto.quantity(), line.getSourceType(), normalizeRemark(dto.remark()), dto.version());
        return toListVO(listMapper.selectById(list.getId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public PurchaseListVO deleteLine(Long lineId, Integer version) {
        scopeService.requireAllWrite();
        if (version == null) {
            throw conflict("清单行版本不能为空，请刷新后重试");
        }
        PurchaseList list = requireOpenListForUpdate();
        PurchaseListLine line = requireLineForUpdate(lineId);
        if (!list.getId().equals(line.getPurchaseListId()) || Integer.valueOf(1).equals(line.getDeleted())) {
            throw conflict("清单行不存在或已删除");
        }
        Long operatorId = SecurityUtils.currentUserId();
        int updated = lineMapper.update(null, Wrappers.<PurchaseListLine>lambdaUpdate()
                .eq(PurchaseListLine::getId, lineId)
                .eq(PurchaseListLine::getVersion, version)
                .set(PurchaseListLine::getDeleted, 1)
                .set(PurchaseListLine::getVersion, version + 1)
                .set(PurchaseListLine::getUpdateTime, timeService.now())
                .set(PurchaseListLine::getUpdateUserId, operatorId));
        if (updated != 1) {
            throw conflict("清单行已被他人修改，请刷新后重试");
        }
        return toListVO(listMapper.selectById(list.getId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public PurchaseListVO closeCurrent() {
        scopeService.requireAllWrite();
        PurchaseList list = requireOpenListForUpdate();
        Long operatorId = SecurityUtils.currentUserId();
        Instant now = timeService.now();
        int updated = listMapper.update(null, Wrappers.<PurchaseList>lambdaUpdate()
                .eq(PurchaseList::getId, list.getId())
                .eq(PurchaseList::getStatus, "OPEN")
                .eq(PurchaseList::getVersion, list.getVersion())
                .set(PurchaseList::getStatus, "CLOSED")
                .set(PurchaseList::getClosedBy, operatorId)
                .set(PurchaseList::getClosedAt, now)
                .set(PurchaseList::getVersion, list.getVersion() + 1)
                .set(PurchaseList::getUpdateTime, now)
                .set(PurchaseList::getUpdateUserId, operatorId));
        if (updated != 1) {
            throw conflict("清单状态已变化，请刷新后重试");
        }
        return new PurchaseListVO(String.valueOf(list.getId()), list.getListNo(), "CLOSED",
                list.getRemark(), list.getVersion() + 1, List.of());
    }

    @Transactional(rollbackFor = Exception.class)
    public PurchaseListVO accept(Long recommendationId, PurchaseRecommendationDecisionDTO dto) {
        scopeService.requireAllWrite();
        PurchaseRecommendation recommendation = recommendationMapper.selectByIdForUpdate(recommendationId);
        if (recommendation == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "进货推荐不存在");
        }
        if ("ACCEPTED".equals(recommendation.getStatus())) {
            return current();
        }
        requireLatestPending(recommendation);
        Material material = requireEnabledMaterial(recommendation.getMaterialId());
        PurchaseList list = requireOpenListForUpdate();
        PurchaseListLine line = mergeQuantity(list, material, recommendation.getRecommendedQuantity(),
                normalizeRemark(dto.reason()), "RECOMMENDATION", null);
        Long operatorId = SecurityUtils.currentUserId();
        Instant now = timeService.now();
        int updated = recommendationMapper.update(null, Wrappers.<PurchaseRecommendation>lambdaUpdate()
                .eq(PurchaseRecommendation::getId, recommendationId)
                .eq(PurchaseRecommendation::getStatus, "PENDING")
                .set(PurchaseRecommendation::getStatus, "ACCEPTED")
                .set(PurchaseRecommendation::getAcceptedQuantity, recommendation.getRecommendedQuantity())
                .set(PurchaseRecommendation::getAcceptedLineId, line.getId())
                .set(PurchaseRecommendation::getDecisionBy, operatorId)
                .set(PurchaseRecommendation::getDecisionAt, now)
                .set(PurchaseRecommendation::getDecisionReason, normalizeRemark(dto.reason()))
                .set(PurchaseRecommendation::getUpdateTime, now)
                .set(PurchaseRecommendation::getUpdateUserId, operatorId));
        if (updated != 1) {
            throw conflict("推荐已被处理，请刷新后重试");
        }
        return toListVO(listMapper.selectById(list.getId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public void reject(Long recommendationId, PurchaseRecommendationDecisionDTO dto) {
        scopeService.requireAllWrite();
        PurchaseRecommendation recommendation = recommendationMapper.selectByIdForUpdate(recommendationId);
        if (recommendation == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "进货推荐不存在");
        }
        if ("REJECTED".equals(recommendation.getStatus())) {
            return;
        }
        requireLatestPending(recommendation);
        Long operatorId = SecurityUtils.currentUserId();
        Instant now = timeService.now();
        int updated = recommendationMapper.update(null, Wrappers.<PurchaseRecommendation>lambdaUpdate()
                .eq(PurchaseRecommendation::getId, recommendationId)
                .eq(PurchaseRecommendation::getStatus, "PENDING")
                .set(PurchaseRecommendation::getStatus, "REJECTED")
                .set(PurchaseRecommendation::getDecisionBy, operatorId)
                .set(PurchaseRecommendation::getDecisionAt, now)
                .set(PurchaseRecommendation::getDecisionReason, normalizeRemark(dto.reason()))
                .set(PurchaseRecommendation::getUpdateTime, now)
                .set(PurchaseRecommendation::getUpdateUserId, operatorId));
        if (updated != 1) {
            throw conflict("推荐已被处理，请刷新后重试");
        }
    }

    private PurchaseListLine mergeQuantity(PurchaseList list, Material material, BigDecimal quantity,
                                           String remark, String incomingSource, Integer expectedVersion) {
        requirePositiveInteger(quantity);
        PurchaseListLine existing = lineMapper.selectByListAndMaterialForUpdate(list.getId(), material.getId());
        if (existing == null) {
            PurchaseListLine line = new PurchaseListLine();
            line.setId(IdWorker.getId());
            line.setPurchaseListId(list.getId());
            fillMaterialSnapshot(line, material);
            line.setQuantity(quantity);
            line.setSourceType(incomingSource);
            line.setRemark(remark);
            line.setVersion(0);
            lineMapper.insert(line);
            return line;
        }
        if (expectedVersion != null && !expectedVersion.equals(existing.getVersion())) {
            throw conflict("清单行已被他人修改，请刷新后重试");
        }
        String source = existing.getSourceType().equals(incomingSource) ? existing.getSourceType() : "MIXED";
        BigDecimal mergedQuantity = existing.getQuantity().add(quantity);
        if (Integer.valueOf(1).equals(existing.getDeleted())) {
            int restored = lineMapper.restoreLine(existing.getId(), mergedQuantity, source, remark,
                    existing.getVersion(), timeService.now(), SecurityUtils.currentUserId());
            if (restored != 1) {
                throw conflict("清单行已被他人修改，请刷新后重试");
            }
        } else {
            updateActiveLine(existing, mergedQuantity, source,
                    remark == null ? existing.getRemark() : remark, existing.getVersion());
        }
        return lineMapper.selectById(existing.getId());
    }

    private void updateActiveLine(PurchaseListLine line, BigDecimal quantity, String sourceType,
                                  String remark, Integer expectedVersion) {
        requirePositiveInteger(quantity);
        int updated = lineMapper.update(null, Wrappers.<PurchaseListLine>lambdaUpdate()
                .eq(PurchaseListLine::getId, line.getId())
                .eq(PurchaseListLine::getVersion, expectedVersion)
                .eq(PurchaseListLine::getDeleted, 0)
                .set(PurchaseListLine::getQuantity, quantity)
                .set(PurchaseListLine::getSourceType, sourceType)
                .set(PurchaseListLine::getRemark, remark)
                .set(PurchaseListLine::getVersion, expectedVersion + 1)
                .set(PurchaseListLine::getUpdateTime, timeService.now())
                .set(PurchaseListLine::getUpdateUserId, SecurityUtils.currentUserId()));
        if (updated != 1) {
            throw conflict("清单行已被他人修改，请刷新后重试");
        }
    }

    private PurchaseList requireOpenListForUpdate() {
        PurchaseList list = listMapper.selectOpenForUpdate();
        if (list != null) {
            return list;
        }
        PurchaseList created = new PurchaseList();
        created.setId(IdWorker.getId());
        created.setListNo(nextListNo());
        created.setStatus("OPEN");
        created.setVersion(0);
        try {
            listMapper.insert(created);
            return created;
        } catch (DuplicateKeyException exception) {
            PurchaseList existing = listMapper.selectOpenForUpdate();
            if (existing == null) {
                throw exception;
            }
            return existing;
        }
    }

    private String nextListNo() {
        String date = DateTimeFormatter.BASIC_ISO_DATE.format(timeService.today());
        for (int attempt = 0; attempt < 16; attempt++) {
            String candidate = "JH" + date + String.format(Locale.ROOT, "%05d", RANDOM.nextInt(100000));
            if (listMapper.selectCount(Wrappers.<PurchaseList>lambdaQuery()
                    .eq(PurchaseList::getListNo, candidate)) == 0) {
                return candidate;
            }
        }
        throw conflict("清单编号生成冲突，请重试");
    }

    private PurchaseListLine requireLineForUpdate(Long lineId) {
        PurchaseListLine line = lineMapper.selectByIdForUpdate(lineId);
        if (line == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "清单行不存在");
        }
        return line;
    }

    private Material requireEnabledMaterial(Long materialId) {
        Material material = materialMapper.selectById(materialId);
        if (material == null || !Integer.valueOf(1).equals(material.getEnabled())) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "物料不存在或已停用");
        }
        return material;
    }

    private void requireLatestPending(PurchaseRecommendation recommendation) {
        if (!"PENDING".equals(recommendation.getStatus())) {
            throw conflict("推荐已处理或已被新批次替代");
        }
        PurchaseAnalysisRun latest = runMapper.selectOne(Wrappers.<PurchaseAnalysisRun>lambdaQuery()
                .eq(PurchaseAnalysisRun::getStatus, "SUCCEEDED")
                .orderByDesc(PurchaseAnalysisRun::getFinishedAt)
                .last("LIMIT 1"));
        if (latest == null || !latest.getId().equals(recommendation.getRunId())) {
            throw conflict("推荐已被新批次替代，请刷新后重试");
        }
    }

    private void requirePositiveInteger(BigDecimal quantity) {
        if (quantity == null || quantity.signum() <= 0 || quantity.stripTrailingZeros().scale() > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "进货数量必须为正整数");
        }
    }

    private String normalizeRemark(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private BusinessException conflict(String message) {
        return new BusinessException(ResultCode.CONFLICT.getCode(), message);
    }

    private void fillMaterialSnapshot(PurchaseListLine line, Material material) {
        line.setMaterialId(material.getId());
        line.setMaterialTypeSnapshot(material.getMaterialType().name());
        line.setMaterialNameSnapshot(material.getMaterialName());
        line.setSpecificationSnapshot(material.getSpecification());
        line.setBaseUnitSnapshot(material.getBaseUnit());
    }

    private MaterialOptionVO toMaterialOption(Material material) {
        return new MaterialOptionVO(String.valueOf(material.getId()), material.getMaterialType(),
                material.getTrackMode(), material.getSkuCode(), material.getMaterialName(),
                material.getSpecification(), material.getBaseUnit(), material.getQuantityMode());
    }

    private PurchaseListVO toListVO(PurchaseList list) {
        if (list == null) {
            return new PurchaseListVO(null, null, "OPEN", null, 0, List.of());
        }
        List<PurchaseListVO.Line> lines = lineMapper.selectList(Wrappers.<PurchaseListLine>lambdaQuery()
                        .eq(PurchaseListLine::getPurchaseListId, list.getId())
                        .eq(PurchaseListLine::getDeleted, 0)
                        .orderByAsc(PurchaseListLine::getId))
                .stream().map(line -> new PurchaseListVO.Line(String.valueOf(line.getId()),
                        String.valueOf(line.getMaterialId()), line.getMaterialTypeSnapshot(),
                        line.getMaterialNameSnapshot(), line.getSpecificationSnapshot(), line.getBaseUnitSnapshot(),
                        line.getQuantity(), line.getSourceType(), line.getRemark(), line.getVersion()))
                .toList();
        return new PurchaseListVO(String.valueOf(list.getId()), list.getListNo(), list.getStatus(),
                list.getRemark(), list.getVersion(), lines);
    }
}
