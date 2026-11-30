package com.labmanage.module.item.controller;

import com.labmanage.common.log.OperationLog;
import com.labmanage.common.result.Result;
import com.labmanage.common.security.RequirePermission;
import com.labmanage.common.utils.Ids;
import com.labmanage.module.item.dto.PurchaseListLineUpsertDTO;
import com.labmanage.module.item.dto.PurchaseRecommendationDecisionDTO;
import com.labmanage.module.item.service.PurchaseAnalysisService;
import com.labmanage.module.item.service.PurchaseExportService;
import com.labmanage.module.item.service.PurchaseListService;
import com.labmanage.module.item.vo.MaterialOptionVO;
import com.labmanage.module.item.vo.PurchaseAnalysisRunVO;
import com.labmanage.module.item.vo.PurchaseListVO;
import com.labmanage.module.item.vo.PurchaseRecommendationVO;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/v1/item/purchase")
public class PurchaseController {

    private final PurchaseAnalysisService analysisService;
    private final PurchaseListService listService;
    private final PurchaseExportService exportService;

    public PurchaseController(PurchaseAnalysisService analysisService, PurchaseListService listService,
                              PurchaseExportService exportService) {
        this.analysisService = analysisService;
        this.listService = listService;
        this.exportService = exportService;
    }

    @GetMapping("/analysis/latest")
    @RequirePermission("item:purchase:list")
    public Result<PurchaseAnalysisRunVO> latestAnalysis() {
        return Result.success(analysisService.latestRun());
    }

    @PostMapping("/analysis")
    @RequirePermission("item:purchase:analyze")
    @OperationLog(moduleCode = "item", actionCode = "item:purchase:analyze",
            targetTable = "purchase_analysis_run", targetId = "#result?.data?.id")
    public Result<PurchaseAnalysisRunVO> analyze() {
        return Result.success(analysisService.analyze("MANUAL"));
    }

    @GetMapping("/recommendations")
    @RequirePermission("item:purchase:list")
    public Result<List<PurchaseRecommendationVO>> recommendations(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String runId) {
        return Result.success(analysisService.recommendations(status, runId == null ? null : Ids.parse(runId)));
    }

    @PostMapping("/recommendations/{id}/accept")
    @RequirePermission("item:purchase:manage")
    @OperationLog(moduleCode = "item", actionCode = "item:purchase:accept",
            targetTable = "purchase_recommendation", targetId = "#id")
    public Result<PurchaseListVO> accept(@PathVariable String id,
                                         @Valid @RequestBody PurchaseRecommendationDecisionDTO dto) {
        return Result.success(listService.accept(Ids.parse(id), dto));
    }

    @PostMapping("/recommendations/{id}/reject")
    @RequirePermission("item:purchase:manage")
    @OperationLog(moduleCode = "item", actionCode = "item:purchase:reject",
            targetTable = "purchase_recommendation", targetId = "#id")
    public Result<Void> reject(@PathVariable String id,
                               @Valid @RequestBody PurchaseRecommendationDecisionDTO dto) {
        listService.reject(Ids.parse(id), dto);
        return Result.success(null);
    }

    @GetMapping("/list")
    @RequirePermission("item:purchase:list")
    public Result<PurchaseListVO> currentList() {
        return Result.success(listService.current());
    }

    @GetMapping("/list/export")
    @RequirePermission("item:purchase:list")
    @OperationLog(moduleCode = "item", actionCode = "item:purchase:export", targetTable = "purchase_list")
    public ResponseEntity<byte[]> exportList() {
        PurchaseExportService.PurchaseExportFile file = exportService.exportCurrent();
        String filename = URLEncoder.encode(file.fileName(), StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + filename)
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(file.content());
    }

    @GetMapping("/materials")
    @RequirePermission("item:purchase:list")
    public Result<List<MaterialOptionVO>> materials(@RequestParam(required = false) String keyword) {
        return Result.success(listService.materialOptions(keyword));
    }

    @PostMapping("/list/lines")
    @RequirePermission("item:purchase:manage")
    @OperationLog(moduleCode = "item", actionCode = "item:purchase:add",
            targetTable = "purchase_list_line")
    public Result<PurchaseListVO> addLine(@Valid @RequestBody PurchaseListLineUpsertDTO dto) {
        return Result.success(listService.addLine(dto));
    }

    @PutMapping("/list/lines/{id}")
    @RequirePermission("item:purchase:manage")
    @OperationLog(moduleCode = "item", actionCode = "item:purchase:update",
            targetTable = "purchase_list_line", targetId = "#id")
    public Result<PurchaseListVO> updateLine(@PathVariable String id,
                                             @Valid @RequestBody PurchaseListLineUpsertDTO dto) {
        return Result.success(listService.updateLine(Ids.parse(id), dto));
    }

    @DeleteMapping("/list/lines/{id}")
    @RequirePermission("item:purchase:manage")
    @OperationLog(moduleCode = "item", actionCode = "item:purchase:delete",
            targetTable = "purchase_list_line", targetId = "#id")
    public Result<PurchaseListVO> deleteLine(@PathVariable String id, @RequestParam Integer version) {
        return Result.success(listService.deleteLine(Ids.parse(id), version));
    }

    @PostMapping("/list/close")
    @RequirePermission("item:purchase:manage")
    @OperationLog(moduleCode = "item", actionCode = "item:purchase:close", targetTable = "purchase_list")
    public Result<PurchaseListVO> closeList() {
        return Result.success(listService.closeCurrent());
    }
}
