package com.labmanage.module.item.schedule;

import com.labmanage.module.item.service.PurchaseAnalysisService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class PurchaseAnalysisScheduler {

    private static final Logger log = LoggerFactory.getLogger(PurchaseAnalysisScheduler.class);

    private final PurchaseAnalysisService analysisService;

    public PurchaseAnalysisScheduler(PurchaseAnalysisService analysisService) {
        this.analysisService = analysisService;
    }

    @Scheduled(cron = "${lab.item.purchase-analysis-cron:0 0 3 * * *}", zone = "Asia/Shanghai")
    public void analyze() {
        try {
            analysisService.analyze("SCHEDULED");
        } catch (Exception exception) {
            log.error("[物料定时任务] 进货推荐分析异常：{}", exception.getMessage(), exception);
        }
    }
}
