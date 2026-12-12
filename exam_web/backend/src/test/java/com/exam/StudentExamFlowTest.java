package com.exam;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.util.Map;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:mysql://127.0.0.1:${EXAM_FLOW_PORT:3306}/exam_flow_test?allowPublicKeyRetrieval=true&useSSL=false",
    "spring.datasource.username=exam_test",
    "spring.datasource.password=${EXAM_FLOW_PASSWORD}",
    "app.bootstrap.admin-password=synthetic-admin-only",
    "deepseek.api-key="
})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "RUN_EXAM_FLOW", matches = "true")
class StudentExamFlowTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;

    @Test
    @Sql("/exam-flow.sql")
    void studentCanReadPersistedScoreAfterSubmitting() throws Exception {
        String token = login("demo_student", "demo-student-only");

        mvc.perform(get("/api/student/exam/list").header("Authorization", token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[?(@.id == 71003)].duration",
                    org.hamcrest.Matchers.contains(15)))
            .andExpect(jsonPath("$.data[?(@.id == 71004)].duration",
                    org.hamcrest.Matchers.contains(0)));

        mvc.perform(get("/api/student/exam/questions/71003").header("Authorization", token))
            .andExpect(jsonPath("$.data.length()").value(2))
            .andExpect(jsonPath("$.data[0].answer").doesNotExist());

        // A student may still have an older copy after a question was replaced.
        String earlierPaper = json.writeValueAsString(Map.of(
                "examId", 71003, "answers", Map.of("71001", "A", "70999", "B")));
        mvc.perform(post("/api/student/exam/submit").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(earlierPaper))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ok").value(false))
            .andExpect(jsonPath("$.score").doesNotExist());
        assertEquals(Integer.valueOf(0), db.queryForObject(
            "SELECT COUNT(*) FROM exam_record WHERE exam_id = 71003 AND student_id = 71000",
            Integer.class));

        String answers = """
            {"examId":71003,"answers":{"71001":"A","71002":"A"}}
            """;
        mvc.perform(post("/api/student/exam/submit").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(answers))
            .andExpect(jsonPath("$.ok").value(true))
            .andExpect(jsonPath("$.score").value(5)).andExpect(jsonPath("$.total").value(10));
        mvc.perform(post("/api/student/exam/submit").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(answers))
            .andExpect(jsonPath("$.ok").value(false));

        mvc.perform(get("/api/student/score-history").header("Authorization", token))
            .andExpect(jsonPath("$.data.length()").value(1))
            .andExpect(jsonPath("$.data[0].score").value(5));
        assertEquals(Integer.valueOf(5), db.queryForObject(
            "SELECT score FROM exam_record WHERE exam_id = 71003 AND student_id = 71000",
            Integer.class));
    }

    @Test
    @Transactional
    void adminCanDownloadExcelWithAuthorizationHeader() throws Exception {
        db.update("INSERT INTO exam (id, exam_name, admin_id) " +
                  "SELECT 73000, 'Export sample', id FROM user WHERE username = 'admin'");
        String admin = login("admin", "synthetic-admin-only");

        byte[] file = mvc.perform(get("/api/admin/exam/export/73000").header("Authorization", admin))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(header().string("Content-Disposition",
                org.hamcrest.Matchers.containsString("Export%20sample")))
            .andExpect(content().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
            .andReturn().getResponse().getContentAsByteArray();

        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(file))) {
            assertEquals("成绩表", workbook.getSheetAt(0).getSheetName());
            assertEquals("得分", workbook.getSheetAt(0).getRow(0).getCell(2).getStringCellValue());
        }
        mvc.perform(get("/api/admin/exam/export/73000").param("token", admin))
            .andExpect(status().isOk());
        mvc.perform(get("/api/admin/exam/export/73000")).andExpect(status().isUnauthorized());
    }

    @Test
    @Transactional
    void recentScoresIncludeOnlyTheLatestFiveForThisStudentInChartOrder() throws Exception {
        db.update("INSERT INTO user (id, username, password, role) VALUES " +
                  "(72000, 'history_student', MD5('fixture-only'), 'student'), " +
                  "(72001, 'other_student', MD5('fixture-only'), 'student')");
        String token = login("history_student", "fixture-only");
        // Insert an older exam late. Two submissions share a timestamp.
        int[] days = {1, 3, 4, 5, 6, 2, 6};
        for (int i = 0; i < days.length; i++) {
            int exam = 72100 + i;
            db.update("INSERT INTO exam (id, exam_name, admin_id) " +
                      "SELECT ?, ?, id FROM user WHERE username = 'admin'", exam, "Paper " + i);
            db.update("INSERT INTO exam_record (exam_id, student_id, score, submit_time) " +
                      "VALUES (?, 72000, ?, ?)", exam, i, "2026-01-0" + days[i] + " 12:00:00");
        }
        db.update("INSERT INTO exam_record (exam_id, student_id, score, submit_time) " +
                  "VALUES (72100, 72001, 99, '2026-01-07 12:00:00')");

        mvc.perform(get("/api/student/score-history").header("Authorization", token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(5))
            .andExpect(jsonPath("$.data[*].score",
                org.hamcrest.Matchers.contains(1, 2, 3, 4, 6)))
            .andExpect(jsonPath("$.data[4].examName").value("Paper 6"))
            .andExpect(jsonPath("$.data[4].submitTime").isString());
    }

    private String login(String username, String password) throws Exception {
        String response = mvc.perform(post("/api/user/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("username", username, "password", password))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.ok").value(true))
            .andReturn().getResponse().getContentAsString();
        return json.readTree(response).at("/user/token").asText();
    }
}
