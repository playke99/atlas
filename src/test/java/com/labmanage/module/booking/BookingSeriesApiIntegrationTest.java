package com.labmanage.module.booking;

import com.labmanage.common.result.Result;
import com.labmanage.common.security.JwtService;
import com.labmanage.common.security.LoginUser;
import com.labmanage.roles.service.AuthService;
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

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 节次时间轴 + 批量周期预约集成测试（H2 内存库 + 真实 HTTP 全链路）。
 * <p>
 * 覆盖：节次列表、周期预约创建（周数/幂等/冲突预检/学生越权）、批准逐周生成
 * 预约单与占用槽、申请人不审自己的单、24h 近期预约。
 * <p>
 * 用户：1=管理员、2=教师（含审批权限，用于自审拦截验证）、3=学生（授予 create
 * 权限以验证服务端身份门禁 40300）。周期用例使用互不重叠的星期/日期组合。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:booking_series_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.sql.init.mode=always",
        "spring.sql.init.encoding=UTF-8",
        "spring.sql.init.schema-locations=classpath:sql/booking_schema_h2.sql",
        "spring.sql.init.data-locations=classpath:sql/booking_data_h2.sql"
}, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(BookingSeriesApiIntegrationTest.TestAuthConfig.class)
class BookingSeriesApiIntegrationTest {

    /** 用户 1=管理员（approve）；用户 2=教师（含 approve，专测自审拦截）；用户 3=学生（含 create，专测身份门禁） */
    private static final List<String> ADMIN_PERMS = List.of(
            "booking:lab:create", "booking:lab:cancel", "booking:lab:list",
            "booking:lab:approve", "booking:lab:view");
    private static final List<String> TEACHER_PERMS = List.of(
            "booking:lab:create", "booking:lab:cancel", "booking:lab:list",
            "booking:lab:approve", "booking:lab:view");
    private static final List<String> STUDENT_PERMS = List.of(
            "booking:lab:create", "booking:lab:view");

    @TestConfiguration(proxyBeanMethods = false)
    static class TestAuthConfig {

        @RestController
        static class TestAuthController {

            private final JwtService jwtService;

            TestAuthController(JwtService jwtService) {
                this.jwtService = jwtService;
            }

            @GetMapping("/test/login")
            Result<String> login(@RequestParam(defaultValue = "1") long userId) {
                return Result.success(jwtService.issueAccess(userId, null));
            }
        }
    }

    @MockitoBean
    private AuthService authService;

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private String adminToken;
    private String teacherToken;
    private String studentToken;

    @BeforeEach
    void login() throws Exception {
        Mockito.when(authService.buildLoginUser(Mockito.eq(1L), Mockito.any()))
                .thenReturn(new LoginUser(1L, "ADMIN", List.of("ADMIN"), ADMIN_PERMS, null));
        Mockito.when(authService.buildLoginUser(Mockito.eq(2L), Mockito.any()))
                .thenReturn(new LoginUser(2L, "TEACHER", List.of("TEACHER"), TEACHER_PERMS, null));
        Mockito.when(authService.buildLoginUser(Mockito.eq(3L), Mockito.any()))
                .thenReturn(new LoginUser(3L, "STUDENT", List.of("STUDENT"), STUDENT_PERMS, null));
        adminToken = login(1);
        teacherToken = login(2);
        studentToken = login(3);
    }

    private String login(long userId) throws Exception {
        HttpResponse<String> response = HTTP.send(
                HttpRequest.newBuilder()
                        .uri(URI.create("http://127.0.0.1:" + port + "/test/login?userId=" + userId))
                        .GET().build(),
                HttpResponse.BodyHandlers.ofString());
        String token = objectMapper.readTree(response.body()).path("data").asText();
        assertThat(token).isNotBlank();
        return token;
    }

    private JsonNode get(String path, String token) throws Exception {
        return send(HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + path))
                .header("Authorization", "Bearer " + token)
                .GET().build());
    }

    private JsonNode post(String path, String json, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + path))
                .header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.ofString(json == null ? "" : json));
        if (json != null) {
            builder.header("Content-Type", "application/json");
        }
        return send(builder.build());
    }

    private JsonNode send(HttpRequest request) throws Exception {
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        return objectMapper.readTree(response.body());
    }

    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");

    /** 下一个该星期的日期（严格大于今天）；weekday 1=周一 … 7=周日 */
    private static LocalDate nextWeekday(int weekday) {
        LocalDate today = LocalDate.now(SHANGHAI);
        DayOfWeek target = DayOfWeek.of(weekday);
        LocalDate cursor = today.plusDays(1);
        while (cursor.getDayOfWeek() != target) {
            cursor = cursor.plusDays(1);
        }
        return cursor;
    }

    /** 周期 JSON：以「下一个该 weekday」为新 cycleStart，并按入参原始跨度折算 cycleEnd，
     *  保留各用例原有的周数差异（如 5 周 / 4 周），且保证日期永远在未来。 */
    private String seriesJson(int weekday, long startPeriod, long endPeriod,
                              String cycleStart, String cycleEnd, String idemKey) {
        LocalDate start = nextWeekday(weekday);
        // 按入参原始 cycleStart/cycleEnd 计算跨度；入参为空串时默认 4 周
        long spanDays;
        if (cycleStart != null && !cycleStart.isEmpty() && cycleEnd != null && !cycleEnd.isEmpty()) {
            spanDays = LocalDate.parse(cycleEnd).toEpochDay() - LocalDate.parse(cycleStart).toEpochDay();
        } else {
            spanDays = 28;
        }
        LocalDate end = start.plusDays(spanDays);
        return """
                {"spaceId": 1, "courseName": "Python 程序设计", "className": "软件 2301",
                 "purpose": "每周固定节次实训", "participantCount": 30,
                 "weekday": %d, "startPeriodId": %d, "endPeriodId": %d,
                 "cycleStartDate": "%s", "cycleEndDate": "%s", "idempotencyKey": "%s"}
                """.formatted(weekday, startPeriod, endPeriod, start, end, idemKey);
    }

    // ------------------------------------------------------------------ 节次

    @Test
    @DisplayName("节次列表：返回 12 个启用节次，含节次号/名称/起止时刻")
    void periods_list() throws Exception {
        JsonNode body = get("/api/v1/booking/periods", studentToken);
        assertThat(body.path("code").asInt()).isZero();
        assertThat(body.path("data")).hasSize(12);
        assertThat(body.path("data").get(0).path("periodNo").asInt()).isEqualTo(1);
        assertThat(body.path("data").get(0).path("startClock").asText()).isEqualTo("08:00");
        assertThat(body.path("data").get(7).path("endClock").asText()).isEqualTo("17:40");
        assertThat(body.path("data").get(11).path("endClock").asText()).isEqualTo("21:45");
    }

    // ------------------------------------------------------------------ 周期创建

    @Test
    @DisplayName("周期预约创建成功：PENDING、周数正确、流水建档")
    void series_create_success() throws Exception {
        JsonNode body = post("/api/v1/booking/series",
                seriesJson(2, 3, 4, "2026-12-01", "2026-12-29", "key-ok-1"), teacherToken);
        assertThat(body.path("code").asInt()).isZero();
        assertThat(body.path("data").path("status").asText()).isEqualTo("PENDING");
        assertThat(body.path("data").path("statusName").asText()).isEqualTo("待审批");
        assertThat(body.path("data").path("weekCount").asInt()).isEqualTo(5);
        assertThat(body.path("data").path("weekdayName").asText()).isEqualTo("周二");
        assertThat(body.path("data").path("startPeriodName").asText()).isEqualTo("第3节");
        assertThat(body.path("data").path("endPeriodName").asText()).isEqualTo("第4节");
        assertThat(body.path("data").path("bookedCount").asInt()).isZero();
        assertThat(body.path("data").path("id").asText()).isNotBlank();
    }

    @Test
    @DisplayName("周期预约幂等：同申请人同幂等键重复提交 40900")
    void series_create_idempotent() throws Exception {
        JsonNode first = post("/api/v1/booking/series",
                seriesJson(3, 1, 2, "2026-10-21", "2026-11-11", "key-dupe-1"), teacherToken);
        assertThat(first.path("code").asInt()).isZero();

        JsonNode again = post("/api/v1/booking/series",
                seriesJson(3, 1, 2, "2026-10-21", "2026-11-11", "key-dupe-1"), teacherToken);
        assertThat(again.path("code").asInt()).isEqualTo(40900);
        assertThat(again.path("msg").asText()).contains("幂等键");
    }

    @Test
    @DisplayName("周期预约冲突预检：周期内含已被批准占用的周次 → 40900 并回显日期")
    void series_create_conflict_precheck() throws Exception {
        // 锚点：下一个周二 10:00-11:40（UTC 02:00-03:40）
        LocalDate anchor = nextWeekday(2);
        String anchorDate = anchor.toString();
        JsonNode booking = post("/api/v1/booking/labs", """
                {"spaceId": 1, "purpose": "冲突锚点", "participantCount": 30,
                 "startAt": "%sT02:00:00.000Z", "endAt": "%sT03:40:00.000Z"}
                """.formatted(anchorDate, anchorDate), teacherToken);
        assertThat(booking.path("code").asInt()).isZero();
        assertThat(post("/api/v1/booking/labs/" + booking.path("data").path("id").asText() + "/approve",
                null, adminToken).path("code").asInt()).isZero();

        // 周期覆盖锚点所在周，同样 3-4 节 → 冲突
        JsonNode conflict = post("/api/v1/booking/series",
                seriesJson(2, 3, 4, "2026-12-01", "2026-12-29", "key-conflict-1"), teacherToken);
        assertThat(conflict.path("code").asInt()).isEqualTo(40900);
        assertThat(conflict.path("msg").asText()).contains("已被其他预约占用").contains(anchorDate);
    }

    @Test
    @DisplayName("周期预约学生越权：学生调用发起/周期接口均 40300")
    void series_create_forbiddenForStudent() throws Exception {
        JsonNode series = post("/api/v1/booking/series",
                seriesJson(2, 3, 4, "2026-12-01", "2026-12-29", "key-student-1"), studentToken);
        assertThat(series.path("code").asInt()).isEqualTo(40300);

        JsonNode single = post("/api/v1/booking/labs", """
                {"spaceId": 1, "purpose": "学生越权", "participantCount": 10,
                 "startAt": "%sT02:00:00.000Z", "endAt": "%sT04:00:00.000Z"}
                """.formatted(nextWeekday(2), nextWeekday(2)), studentToken);
        assertThat(single.path("code").asInt()).isEqualTo(40300);
    }

    // ------------------------------------------------------------------ 周期批准

    @Test
    @DisplayName("周期批准：逐周生成 APPROVED 预约单与占用槽，availability 可见占用")
    void series_approve_generates_weeks_and_slots() throws Exception {
        JsonNode created = post("/api/v1/booking/series",
                seriesJson(5, 5, 6, "2026-11-06", "2026-11-27", "key-approve-1"), teacherToken);
        assertThat(created.path("code").asInt()).isZero();
        String id = created.path("data").path("id").asText();

        JsonNode approved = post("/api/v1/booking/series/" + id + "/approve", null, adminToken);
        assertThat(approved.path("code").asInt()).isZero();

        // 首周日期占用可见（cycleStart 由 seriesJson 推算为下一个周五）
        JsonNode availability = get("/api/v1/booking/labs/availability?spaceId=1&date=" + nextWeekday(5), teacherToken);
        assertThat(availability.path("data").path("occupied")).hasSize(1);
        assertThat(availability.path("data").path("occupied").get(0).path("startAt").asText())
                .isEqualTo(nextWeekday(5) + "T06:00:00.000Z");

        // 列表可见已生成 4 张预约单
        JsonNode list = get("/api/v1/booking/series/all?pageNum=1&pageSize=20&status=APPROVED", adminToken);
        JsonNode row = findSeries(list, id);
        assertThat(row.path("status").asText()).isEqualTo("APPROVED");
        assertThat(row.path("bookedCount").asInt()).isEqualTo(4);

        // 详情含生成明细：4 周全部 APPROVED
        JsonNode detail = get("/api/v1/booking/series/" + id, adminToken);
        assertThat(detail.path("data").path("generated")).hasSize(4);
        assertThat(detail.path("data").path("generated").get(0).path("status").asText()).isEqualTo("APPROVED");
    }

    @Test
    @DisplayName("周期批准自审拦截：申请人不审自己的单 → 40300")
    void series_approve_forbiddenForApplicant() throws Exception {
        JsonNode created = post("/api/v1/booking/series",
                seriesJson(4, 1, 2, "2026-10-22", "2026-11-12", "key-self-1"), teacherToken);
        assertThat(created.path("code").asInt()).isZero();
        String id = created.path("data").path("id").asText();

        JsonNode self = post("/api/v1/booking/series/" + id + "/approve", null, teacherToken);
        assertThat(self.path("code").asInt()).isEqualTo(40300);
        assertThat(self.path("msg").asText()).contains("申请人不审自己的单");
    }

    @Test
    @DisplayName("周期批准期重检冲突：提交后时段被他人抢占 → 40900 整单原子，不生成任何预约单")
    void series_approve_conflict_rechecks_atomic() throws Exception {
        // 周四 3-4 节，提交期无占用（可提交成功）；cycleStart 由 seriesJson 内部推算为下一个周四
        JsonNode created = post("/api/v1/booking/series",
                seriesJson(4, 3, 4, "2026-11-05", "2026-11-26", "key-race-1"), teacherToken);
        assertThat(created.path("code").asInt()).isZero();
        String id = created.path("data").path("id").asText();

        // 管理员在周期首周（下一个周四）用单次预约抢占同一时段
        LocalDate anchor = nextWeekday(4);
        String anchorDate = anchor.toString();
        JsonNode anchorBooking = post("/api/v1/booking/labs", """
                {"spaceId": 1, "purpose": "批准期冲突抢占锚点", "participantCount": 30,
                 "startAt": "%sT02:00:00.000Z", "endAt": "%sT03:40:00.000Z"}
                """.formatted(anchorDate, anchorDate), teacherToken);
        assertThat(anchorBooking.path("code").asInt()).isZero();
        assertThat(post("/api/v1/booking/labs/" + anchorBooking.path("data").path("id").asText() + "/approve",
                null, adminToken).path("code").asInt()).isZero();

        // 批准被拒绝：40900 且整单原子（不部分生成）
        JsonNode rejected = post("/api/v1/booking/series/" + id + "/approve", null, adminToken);
        assertThat(rejected.path("code").asInt()).isEqualTo(40900);
        assertThat(rejected.path("msg").asText()).contains("已被其他预约占用").contains(anchorDate);

        // 状态仍 PENDING、未生成任何预约单
        JsonNode detail = get("/api/v1/booking/series/" + id, adminToken);
        assertThat(detail.path("data").path("status").asText()).isEqualTo("PENDING");
        assertThat(detail.path("data").path("generated")).isEmpty();
    }

    // ------------------------------------------------------------------ 24h 近期

    @Test
    @DisplayName("场地近期预约：未来 24h 内预约可见，远端未来预约为空")
    void recent_booking_within_24h() throws Exception {
        // 近端：now+1h 起 1 小时；落出开放时段（上海 08:00-22:00，即 now 早于 07:00
        // 或晚于 20:00）时顺延到就近白天 10:00-11:00，保证任意时刻运行测试都合法
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'");
        ZoneId shanghai = ZoneId.of("Asia/Shanghai");
        ZonedDateTime nowSh = Instant.now().atZone(shanghai);
        Instant base;
        if (nowSh.getHour() < 7) {
            base = nowSh.toLocalDate().atTime(10, 0).atZone(shanghai).toInstant();
        } else if (nowSh.getHour() >= 20) {
            base = nowSh.toLocalDate().plusDays(1).atTime(10, 0).atZone(shanghai).toInstant();
        } else {
            base = Instant.now().plusSeconds(3600);
        }
        String start = base.atZone(ZoneOffset.UTC).format(fmt);
        String end = base.plusSeconds(3600).atZone(ZoneOffset.UTC).format(fmt);
        JsonNode body = post("/api/v1/booking/labs", """
                {"spaceId": 1, "purpose": "24h 近期测试", "participantCount": 30,
                 "startAt": "%s", "endAt": "%s"}
                """.formatted(start, end), teacherToken);
        assertThat(body.path("code").asInt()).isZero();

        JsonNode recent = get("/api/v1/booking/labs/recent?spaceId=1", teacherToken);
        assertThat(recent.path("code").asInt()).isZero();
        assertThat(recent.path("data")).hasSizeGreaterThanOrEqualTo(1);
        assertThat(recent.path("data").get(0).path("purpose").asText()).isEqualTo("24h 近期测试");
    }

    private JsonNode findSeries(JsonNode list, String id) {
        for (JsonNode row : list.path("data").path("records")) {
            if (row.path("id").asText().equals(id)) {
                return row;
            }
        }
        throw new AssertionError("周期预约未在列表中：id=" + id);
    }
}