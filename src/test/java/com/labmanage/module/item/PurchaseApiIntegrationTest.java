package com.labmanage.module.item;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.labmanage.common.result.Result;
import com.labmanage.common.security.AuthContext;
import com.labmanage.common.security.JwtService;
import com.labmanage.module.item.entity.Material;
import com.labmanage.module.item.entity.MaterialDocument;
import com.labmanage.module.item.entity.MaterialDocumentLine;
import com.labmanage.module.item.entity.MaterialSettlement;
import com.labmanage.module.item.enums.MaterialType;
import com.labmanage.module.item.enums.QuantityMode;
import com.labmanage.module.item.enums.TrackMode;
import com.labmanage.module.item.mapper.MaterialDocumentLineMapper;
import com.labmanage.module.item.mapper.MaterialDocumentMapper;
import com.labmanage.module.item.mapper.MaterialMapper;
import com.labmanage.module.item.mapper.MaterialSettlementMapper;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:purchase_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.sql.init.mode=always",
        "spring.sql.init.encoding=UTF-8",
        "spring.sql.init.schema-locations=classpath:sql/booking_schema_h2.sql,classpath:sql/item_schema_h2.sql",
        "spring.sql.init.data-locations=classpath:sql/booking_data_h2.sql,classpath:sql/item_data_h2.sql"
}, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PurchaseApiIntegrationTest.TestAuthConfig.class)
class PurchaseApiIntegrationTest {

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @TestConfiguration(proxyBeanMethods = false)
    static class TestAuthConfig {
        @RestController
        static class TestAuthController {
            private final JwtService jwtService;

            TestAuthController(JwtService jwtService) {
                this.jwtService = jwtService;
            }

            @GetMapping("/test/login")
            Result<String> login(@RequestParam long userId) {
                return Result.success(jwtService.issueAccess(userId, null));
            }
        }
    }

    @MockitoBean(name = "itemClock")
    private Clock itemClock;

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private MaterialMapper materialMapper;
    @Autowired
    private MaterialDocumentMapper documentMapper;
    @Autowired
    private MaterialDocumentLineMapper documentLineMapper;
    @Autowired
    private MaterialSettlementMapper settlementMapper;

    private String admin;
    private String teacher;

    @BeforeEach
    void setUp() throws Exception {
        Mockito.when(itemClock.instant()).thenReturn(Instant.parse("2026-11-10T00:30:00Z"));
        Mockito.lenient().when(itemClock.getZone()).thenReturn(ZoneOffset.UTC);
        admin = login(11);
        teacher = login(21);
    }

    @AfterEach
    void clearAuth() {
        AuthContext.clear();
    }

    @Test
    @DisplayName("耗材与固定资产均可手工加入共享清单，同物料合并且版本受控")
    void manualListSupportsBothTypesAndMerge() throws Exception {
        long consumableId = createMaterial(MaterialType.CONSUMABLE, "清单耗材");
        long assetId = createMaterial(MaterialType.FIXED_ASSET, "清单固定资产");

        assertThat(post("/api/v1/item/purchase/list/lines",
                "{\"materialId\":\"" + consumableId + "\",\"quantity\":2}", admin).path("code").asInt()).isZero();
        JsonNode merged = post("/api/v1/item/purchase/list/lines",
                "{\"materialId\":\"" + consumableId + "\",\"quantity\":3}", admin);
        assertThat(merged.path("code").asInt()).isZero();
        JsonNode consumableLine = findLine(merged, consumableId);
        assertThat(consumableLine.path("quantity").decimalValue()).isEqualByComparingTo("5");
        assertThat(consumableLine.path("sourceType").asText()).isEqualTo("MANUAL");

        JsonNode withAsset = post("/api/v1/item/purchase/list/lines",
                "{\"materialId\":\"" + assetId + "\",\"quantity\":2}", admin);
        assertThat(withAsset.path("code").asInt()).isZero();
        assertThat(findLine(withAsset, assetId).path("materialType").asText()).isEqualTo("FIXED_ASSET");

        HttpResponse<byte[]> exportResponse = HTTP.send(HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + "/api/v1/item/purchase/list/export"))
                .header("Authorization", "Bearer " + admin).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
        assertThat(exportResponse.statusCode()).isEqualTo(200);
        assertThat(exportResponse.headers().firstValue("Content-Type").orElseThrow())
                .contains("spreadsheetml.sheet");
        assertThat(exportResponse.body()).startsWith(new byte[]{'P', 'K'});
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(exportResponse.body()))) {
            var sheet = workbook.getSheetAt(0);
            assertThat(sheet.getSheetName()).isEqualTo("进货清单");
            assertThat(sheet.getRow(2).getCell(5).getStringCellValue()).isEqualTo("计划进货数量");
            // 共享 H2 中可能残留其他用例的清单行，按内容查找而非固定行号
            org.apache.poi.ss.usermodel.Row consumableRow = null;
            org.apache.poi.ss.usermodel.Row assetRow = null;
            for (int i = 3; i <= sheet.getLastRowNum(); i++) {
                var row = sheet.getRow(i);
                if (row == null) continue;
                String name = row.getCell(1).getStringCellValue();
                if (name.contains("清单耗材")) {
                    consumableRow = row;
                } else if (name.contains("清单固定资产")) {
                    assetRow = row;
                }
            }
            assertThat(consumableRow).as("应存在清单耗材行").isNotNull();
            assertThat(assetRow).as("应存在清单固定资产行").isNotNull();
            assertThat(assetRow.getCell(2).getStringCellValue()).isEqualTo("固定资产");
        }

        JsonNode updated = put("/api/v1/item/purchase/list/lines/" + consumableLine.path("id").asText(),
                "{\"materialId\":\"" + consumableId + "\",\"quantity\":7,\"version\":"
                        + consumableLine.path("version").asInt() + "}", admin);
        assertThat(updated.path("code").asInt()).isZero();
        JsonNode updatedLine = findLine(updated, consumableId);
        assertThat(updatedLine.path("quantity").decimalValue()).isEqualByComparingTo("7");

        JsonNode deleted = sendWithBody("DELETE", "/api/v1/item/purchase/list/lines/"
                + updatedLine.path("id").asText() + "?version=" + updatedLine.path("version").asInt(), "", admin);
        assertThat(deleted.path("code").asInt()).isZero();
        assertThat(findLine(deleted, consumableId)).isNull();
        assertThat(findLine(deleted, assetId)).isNotNull();

        assertThat(post("/api/v1/item/purchase/list/lines",
                "{\"materialId\":\"" + assetId + "\",\"quantity\":1.5}", admin).path("code").asInt())
                .isEqualTo(40000);
        assertThat(get("/api/v1/item/purchase/list", teacher).path("code").asInt()).isEqualTo(40300);
    }

    @Test
    @DisplayName("推荐公式不重复计算实发与损耗，接受拒绝及下一批扣减清单数量正确")
    void analysisAndRecommendationLifecycle() throws Exception {
        long fastId = createMaterial(MaterialType.CONSUMABLE, "半月耗尽二极管");
        long slowId = createMaterial(MaterialType.CONSUMABLE, "整月耗尽二极管");
        long partialId = createMaterial(MaterialType.CONSUMABLE, "部分归还部分消耗物料");
        long assetId = createMaterial(MaterialType.FIXED_ASSET, "不参与推荐设备");
        createConsumedIssue(fastId, 500, "2026-10-27T01:00:00Z");
        createConsumedIssue(fastId, 500, "2026-11-10T00:00:00Z");
        createConsumedIssue(slowId, 500, "2026-10-12T01:00:00Z");
        createConsumedIssue(slowId, 500, "2026-11-10T00:00:00Z");
        createProcessingIssue(partialId, 100, 40, 30, "2026-10-27T01:00:00Z");
        createConsumedIssue(assetId, 10, "2026-11-01T01:00:00Z");

        JsonNode firstRun = post("/api/v1/item/purchase/analysis", "", admin);
        assertThat(firstRun.path("code").asInt()).as(firstRun.toString()).isZero();
        String firstRunId = firstRun.path("data").path("id").asText();
        JsonNode firstRecommendations = get("/api/v1/item/purchase/recommendations?status=PENDING&runId=" + firstRunId, admin);
        JsonNode fast = findRecommendation(firstRecommendations, fastId);
        JsonNode slow = findRecommendation(firstRecommendations, slowId);
        JsonNode partial = findRecommendation(firstRecommendations, partialId);
        assertThat(fast.path("recommendedQuantity").decimalValue()).isEqualByComparingTo("2000");
        assertThat(fast.path("usageDays").asInt()).isEqualTo(15);
        assertThat(fast.path("outstandingIssueQuantity").decimalValue()).isEqualByComparingTo("0");
        assertThat(slow.path("recommendedQuantity").decimalValue()).isEqualByComparingTo("1000");
        assertThat(slow.path("usageDays").asInt()).isEqualTo(30);
        assertThat(partial.path("outstandingIssueQuantity").decimalValue()).isEqualByComparingTo("30");
        assertThat(partial.path("estimatedUsageQuantity").decimalValue()).isEqualByComparingTo("60");
        assertThat(partial.path("recommendedQuantity").decimalValue()).isEqualByComparingTo("1800");
        assertThat(findRecommendation(firstRecommendations, assetId)).isNull();

        String fastRecommendationId = fast.path("id").asText();
        JsonNode accepted = post("/api/v1/item/purchase/recommendations/" + fastRecommendationId + "/accept", "{}", admin);
        assertThat(accepted.path("code").asInt()).isZero();
        assertThat(findLine(accepted, fastId).path("quantity").decimalValue()).isEqualByComparingTo("2000");
        JsonNode acceptedAgain = post("/api/v1/item/purchase/recommendations/" + fastRecommendationId + "/accept", "{}", admin);
        assertThat(findLine(acceptedAgain, fastId).path("quantity").decimalValue()).isEqualByComparingTo("2000");

        assertThat(post("/api/v1/item/purchase/recommendations/" + slow.path("id").asText() + "/reject",
                "{\"reason\":\"测试拒绝\"}", admin).path("code").asInt()).isZero();
        assertThat(post("/api/v1/item/purchase/recommendations/" + slow.path("id").asText() + "/accept", "{}", admin)
                .path("code").asInt()).isEqualTo(40900);

        JsonNode secondRun = post("/api/v1/item/purchase/analysis", "", admin);
        assertThat(secondRun.path("code").asInt()).isZero();
        JsonNode secondRecommendations = get("/api/v1/item/purchase/recommendations?status=PENDING&runId="
                + secondRun.path("data").path("id").asText(), admin);
        assertThat(findRecommendation(secondRecommendations, fastId)).isNull();
        assertThat(post("/api/v1/item/purchase/analysis", "", teacher).path("code").asInt()).isEqualTo(40300);
    }

    private long createMaterial(MaterialType type, String name) {
        long id = IdWorker.getId();
        Material material = new Material();
        material.setId(id);
        material.setMaterialType(type);
        material.setTrackMode(type == MaterialType.CONSUMABLE ? TrackMode.QUANTITY : TrackMode.SERIAL);
        material.setSkuCode(type == MaterialType.CONSUMABLE ? null : "PURCHASE_SKU_" + id);
        material.setMaterialName(name + id);
        material.setSpecification("进货测试规格");
        material.setBaseUnit(type == MaterialType.CONSUMABLE ? "个" : "台");
        material.setQuantityMode(QuantityMode.EXACT);
        material.setEnabled(1);
        materialMapper.insert(material);
        return id;
    }

    private void createConsumedIssue(long materialId, int quantity, String postedAt) {
        createProcessingIssue(materialId, quantity, 0, quantity, postedAt);
    }

    private void createProcessingIssue(long materialId, int issued, int returned, int consumed, String postedAt) {
        long documentId = IdWorker.getId();
        long lineId = IdWorker.getId();
        Instant occurredAt = Instant.parse(postedAt);
        MaterialDocument document = new MaterialDocument();
        document.setId(documentId);
        document.setBizDocumentId(IdWorker.getId());
        document.setDocumentNo("PURCHASE_TEST_" + documentId);
        document.setBusinessChainId(IdWorker.getId());
        document.setDocumentType("OUTBOUND");
        document.setBusinessScene("CLAIM_ISSUE");
        document.setLocationId(101L);
        document.setOperatorId(11L);
        document.setOccurredAt(occurredAt);
        document.setPostedAt(occurredAt);
        document.setIdempotencyKey("purchase-test-" + documentId);
        document.setVersion(0);
        documentMapper.insert(document);

        MaterialDocumentLine line = new MaterialDocumentLine();
        line.setId(lineId);
        line.setMaterialDocumentId(documentId);
        line.setMaterialId(materialId);
        line.setQuantity(BigDecimal.valueOf(issued));
        documentLineMapper.insert(line);

        MaterialSettlement settlement = new MaterialSettlement();
        settlement.setId(IdWorker.getId());
        settlement.setMaterialDocumentId(documentId);
        settlement.setSourceMaterialDocumentLineId(lineId);
        settlement.setMaterialId(materialId);
        settlement.setSettlementType("CONSUMED");
        settlement.setQuantity(BigDecimal.valueOf(consumed));
        settlement.setReason("进货推荐测试教学消耗");
        settlementMapper.insert(settlement);

        if (returned > 0) {
            long returnDocumentId = IdWorker.getId();
            MaterialDocument returnDocument = new MaterialDocument();
            returnDocument.setId(returnDocumentId);
            returnDocument.setBizDocumentId(IdWorker.getId());
            returnDocument.setDocumentNo("PURCHASE_RETURN_" + returnDocumentId);
            returnDocument.setBusinessChainId(document.getBusinessChainId());
            returnDocument.setDocumentType("INBOUND");
            returnDocument.setBusinessScene("CLAIM_RETURN");
            returnDocument.setSourceMaterialDocumentId(documentId);
            returnDocument.setLocationId(101L);
            returnDocument.setOperatorId(11L);
            returnDocument.setOccurredAt(occurredAt);
            returnDocument.setPostedAt(occurredAt);
            returnDocument.setIdempotencyKey("purchase-return-" + returnDocumentId);
            returnDocument.setVersion(0);
            documentMapper.insert(returnDocument);

            MaterialDocumentLine returnLine = new MaterialDocumentLine();
            returnLine.setId(IdWorker.getId());
            returnLine.setMaterialDocumentId(returnDocumentId);
            returnLine.setSourceMaterialDocumentLineId(lineId);
            returnLine.setMaterialId(materialId);
            returnLine.setQuantity(BigDecimal.valueOf(returned));
            documentLineMapper.insert(returnLine);
        }
    }

    private JsonNode findRecommendation(JsonNode response, long materialId) {
        for (JsonNode item : response.path("data")) {
            if (String.valueOf(materialId).equals(item.path("materialId").asText())) {
                return item;
            }
        }
        return null;
    }

    private JsonNode findLine(JsonNode response, long materialId) {
        for (JsonNode item : response.path("data").path("lines")) {
            if (String.valueOf(materialId).equals(item.path("materialId").asText())) {
                return item;
            }
        }
        return null;
    }

    private String login(long userId) throws Exception {
        HttpResponse<String> response = HTTP.send(HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + "/test/login?userId=" + userId))
                .GET().build(), HttpResponse.BodyHandlers.ofString());
        return objectMapper.readTree(response.body()).path("data").asText();
    }

    private JsonNode get(String path, String token) throws Exception {
        return send(HttpRequest.newBuilder().uri(URI.create("http://127.0.0.1:" + port + path))
                .header("Authorization", "Bearer " + token).GET().build());
    }

    private JsonNode post(String path, String json, String token) throws Exception {
        return sendWithBody("POST", path, json, token);
    }

    private JsonNode put(String path, String json, String token) throws Exception {
        return sendWithBody("PUT", path, json, token);
    }

    private JsonNode sendWithBody(String method, String path, String json, String token) throws Exception {
        return send(HttpRequest.newBuilder().uri(URI.create("http://127.0.0.1:" + port + path))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8)).build());
    }

    private JsonNode send(HttpRequest request) throws Exception {
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        return objectMapper.readTree(response.body());
    }
}
