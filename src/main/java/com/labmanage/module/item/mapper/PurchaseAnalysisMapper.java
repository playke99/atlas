package com.labmanage.module.item.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Mapper
public interface PurchaseAnalysisMapper {

    @Select("""
            SELECT issue_line.material_id AS materialId,
                   SUM(issue_line.quantity) AS issuedQuantity,
                   COALESCE(SUM(COALESCE(returned.returned_quantity, 0)), 0) AS returnedQuantity,
                   COALESCE(SUM(COALESCE(settled.consumed_quantity, 0)), 0) AS consumedQuantity,
                   COALESCE(SUM(COALESCE(settled.lost_quantity, 0)), 0) AS lostQuantity,
                   COALESCE(SUM(COALESCE(settled.damaged_quantity, 0)), 0) AS damagedQuantity,
                   MIN(issue_doc.posted_at) AS firstUsageAt,
                   MAX(issue_doc.posted_at) AS lastUsageAt
            FROM material_document_line issue_line
            JOIN material_document issue_doc ON issue_doc.id = issue_line.material_document_id
              AND issue_doc.deleted = 0 AND issue_doc.document_type = 'OUTBOUND'
              AND issue_doc.business_scene = 'CLAIM_ISSUE' AND issue_doc.posted_at IS NOT NULL
              AND issue_doc.posted_at >= #{startAt} AND issue_doc.posted_at < #{endAt}
            LEFT JOIN (
                SELECT return_line.source_material_document_line_id AS source_line_id,
                       SUM(return_line.quantity) AS returned_quantity
                FROM material_document_line return_line
                JOIN material_document return_doc ON return_doc.id = return_line.material_document_id
                  AND return_doc.deleted = 0 AND return_doc.business_scene = 'CLAIM_RETURN'
                  AND return_doc.posted_at IS NOT NULL AND return_doc.posted_at < #{endAt}
                WHERE return_line.deleted = 0
                GROUP BY return_line.source_material_document_line_id
            ) returned ON returned.source_line_id = issue_line.id
            LEFT JOIN (
                SELECT settlement.source_material_document_line_id AS source_line_id,
                       SUM(CASE WHEN settlement.settlement_type = 'CONSUMED' THEN settlement.quantity ELSE 0 END) AS consumed_quantity,
                       SUM(CASE WHEN settlement.settlement_type = 'LOST' THEN settlement.quantity ELSE 0 END) AS lost_quantity,
                       SUM(CASE WHEN settlement.settlement_type = 'DAMAGED' THEN settlement.quantity ELSE 0 END) AS damaged_quantity
                FROM material_settlement settlement
                JOIN material_document settlement_doc ON settlement_doc.id = settlement.material_document_id
                  AND settlement_doc.deleted = 0 AND settlement_doc.posted_at IS NOT NULL
                  AND settlement_doc.posted_at < #{endAt}
                WHERE settlement.deleted = 0
                GROUP BY settlement.source_material_document_line_id
            ) settled ON settled.source_line_id = issue_line.id
            WHERE issue_line.deleted = 0
            GROUP BY issue_line.material_id
            """)
    List<IssueMetric> selectIssueMetrics(@Param("startAt") Instant startAt, @Param("endAt") Instant endAt);

    @Select("""
            SELECT settlement.material_id AS materialId,
                   SUM(CASE WHEN settlement.settlement_type = 'CONSUMED' THEN settlement.quantity ELSE 0 END) AS consumedQuantity,
                   SUM(CASE WHEN settlement.settlement_type = 'LOST' THEN settlement.quantity ELSE 0 END) AS lostQuantity,
                   SUM(CASE WHEN settlement.settlement_type = 'DAMAGED' THEN settlement.quantity ELSE 0 END) AS damagedQuantity,
                   MIN(settlement_doc.posted_at) AS firstUsageAt,
                   MAX(settlement_doc.posted_at) AS lastUsageAt
            FROM material_settlement settlement
            JOIN material_document settlement_doc ON settlement_doc.id = settlement.material_document_id
              AND settlement_doc.deleted = 0 AND settlement_doc.posted_at IS NOT NULL
              AND settlement_doc.posted_at >= #{startAt} AND settlement_doc.posted_at < #{endAt}
            WHERE settlement.deleted = 0
              AND settlement.settlement_type IN ('CONSUMED', 'LOST', 'DAMAGED')
            GROUP BY settlement.material_id
            """)
    List<LossMetric> selectLossMetrics(@Param("startAt") Instant startAt, @Param("endAt") Instant endAt);

    record IssueMetric(
            Long materialId,
            BigDecimal issuedQuantity,
            BigDecimal returnedQuantity,
            BigDecimal consumedQuantity,
            BigDecimal lostQuantity,
            BigDecimal damagedQuantity,
            Instant firstUsageAt,
            Instant lastUsageAt
    ) {
    }

    record LossMetric(
            Long materialId,
            BigDecimal consumedQuantity,
            BigDecimal lostQuantity,
            BigDecimal damagedQuantity,
            Instant firstUsageAt,
            Instant lastUsageAt
    ) {
    }
}
