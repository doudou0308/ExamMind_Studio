package com.exam;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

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
        String login = mvc.perform(post("/api/user/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"username":"demo_student","password":"demo-student-only"}
                    """))
            .andExpect(status().isOk()).andExpect(jsonPath("$.ok").value(true))
            .andReturn().getResponse().getContentAsString();
        String token = json.readTree(login).at("/user/token").asText();

        mvc.perform(get("/api/student/exam/questions/71003").header("Authorization", token))
            .andExpect(jsonPath("$.data.length()").value(2))
            .andExpect(jsonPath("$.data[0].answer").doesNotExist());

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
}
