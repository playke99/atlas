package com.labmanage.module.item.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.labmanage.common.exception.BusinessException;
import com.labmanage.common.result.ResultCode;
import com.labmanage.module.item.entity.PurchaseList;
import com.labmanage.module.item.entity.PurchaseListLine;
import com.labmanage.module.item.mapper.PurchaseListLineMapper;
import com.labmanage.module.item.mapper.PurchaseListMapper;
import com.labmanage.roles.service.SysScopeService;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class PurchaseExportService {

    private static final DateTimeFormatter EXPORT_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final PurchaseListMapper listMapper;
    private final PurchaseListLineMapper lineMapper;
    private final ItemTimeService timeService;
    private final SysScopeService scopeService;

    public PurchaseExportService(PurchaseListMapper listMapper, PurchaseListLineMapper lineMapper,
                                 ItemTimeService timeService, SysScopeService scopeService) {
        this.listMapper = listMapper;
        this.lineMapper = lineMapper;
        this.timeService = timeService;
        this.scopeService = scopeService;
    }

    public PurchaseExportFile exportCurrent() {
        scopeService.requireAllWrite();
        PurchaseList list = listMapper.selectOpen();
        if (list == null) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(), "当前清单暂无物料，无法导出");
        }
        List<PurchaseListLine> lines = lineMapper.selectList(Wrappers.<PurchaseListLine>lambdaQuery()
                .eq(PurchaseListLine::getPurchaseListId, list.getId())
                .eq(PurchaseListLine::getDeleted, 0)
                .orderByAsc(PurchaseListLine::getId));
        if (lines.isEmpty()) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(), "当前清单暂无物料，无法导出");
        }
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("进货清单");
            sheet.setColumnWidth(0, 8 * 256);
            sheet.setColumnWidth(1, 26 * 256);
            sheet.setColumnWidth(2, 14 * 256);
            sheet.setColumnWidth(3, 28 * 256);
            sheet.setColumnWidth(4, 10 * 256);
            sheet.setColumnWidth(5, 16 * 256);
            sheet.setColumnWidth(6, 14 * 256);
            sheet.setColumnWidth(7, 34 * 256);

            CellStyle titleStyle = style(workbook, true, 16, HorizontalAlignment.CENTER, null);
            CellStyle metaStyle = style(workbook, false, 10, HorizontalAlignment.LEFT, null);
            CellStyle headerStyle = style(workbook, true, 11, HorizontalAlignment.CENTER, IndexedColors.ROYAL_BLUE);
            CellStyle bodyStyle = style(workbook, false, 10, HorizontalAlignment.LEFT, null);
            CellStyle quantityStyle = style(workbook, false, 10, HorizontalAlignment.RIGHT, null);
            quantityStyle.setDataFormat(workbook.createDataFormat().getFormat("0"));

            Row title = sheet.createRow(0);
            title.setHeightInPoints(28);
            Cell titleCell = title.createCell(0);
            titleCell.setCellValue("实验室进货清单");
            titleCell.setCellStyle(titleStyle);
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 7));

            Row meta = sheet.createRow(1);
            Cell metaCell = meta.createCell(0);
            metaCell.setCellValue("清单编号：" + list.getListNo() + "    导出时间："
                    + EXPORT_TIME_FORMAT.format(timeService.now().atZone(ItemTimeService.SHANGHAI)));
            metaCell.setCellStyle(metaStyle);
            sheet.addMergedRegion(new CellRangeAddress(1, 1, 0, 7));

            String[] headers = {"序号", "物料名称", "物料类型", "规格型号", "单位", "计划进货数量", "来源", "备注"};
            Row header = sheet.createRow(2);
            header.setHeightInPoints(22);
            for (int column = 0; column < headers.length; column++) {
                Cell cell = header.createCell(column);
                cell.setCellValue(headers[column]);
                cell.setCellStyle(headerStyle);
            }

            int rowIndex = 3;
            for (PurchaseListLine line : lines) {
                Row row = sheet.createRow(rowIndex);
                row.setHeightInPoints(22);
                cell(row, 0, rowIndex - 2, bodyStyle);
                cell(row, 1, line.getMaterialNameSnapshot(), bodyStyle);
                cell(row, 2, "FIXED_ASSET".equals(line.getMaterialTypeSnapshot()) ? "固定资产" : "耗材", bodyStyle);
                cell(row, 3, line.getSpecificationSnapshot() == null ? "" : line.getSpecificationSnapshot(), bodyStyle);
                cell(row, 4, line.getBaseUnitSnapshot(), bodyStyle);
                cell(row, 5, line.getQuantity().doubleValue(), quantityStyle);
                cell(row, 6, sourceLabel(line.getSourceType()), bodyStyle);
                cell(row, 7, line.getRemark() == null ? "" : line.getRemark(), bodyStyle);
                rowIndex++;
            }
            sheet.createFreezePane(0, 3);
            sheet.setAutoFilter(new CellRangeAddress(2, rowIndex - 1, 0, 7));
            workbook.write(output);
            return new PurchaseExportFile("进货清单_" + list.getListNo() + ".xlsx", output.toByteArray());
        } catch (IOException exception) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR.getCode(), "进货清单导出失败");
        }
    }

    private CellStyle style(Workbook workbook, boolean bold, int fontSize,
                            HorizontalAlignment alignment, IndexedColors background) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(bold);
        font.setFontHeightInPoints((short) fontSize);
        if (background != null) {
            font.setColor(IndexedColors.WHITE.getIndex());
            style.setFillForegroundColor(background.getIndex());
            style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        }
        style.setFont(font);
        style.setAlignment(alignment);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        style.setWrapText(true);
        return style;
    }

    private void cell(Row row, int column, Object value, CellStyle style) {
        Cell cell = row.createCell(column);
        if (value instanceof Number number) {
            cell.setCellValue(number.doubleValue());
        } else {
            cell.setCellValue(value == null ? "" : value.toString());
        }
        cell.setCellStyle(style);
    }

    private String sourceLabel(String sourceType) {
        return switch (sourceType) {
            case "RECOMMENDATION" -> "系统推荐";
            case "MIXED" -> "混合来源";
            default -> "手工添加";
        };
    }

    public record PurchaseExportFile(String fileName, byte[] content) {
    }
}
