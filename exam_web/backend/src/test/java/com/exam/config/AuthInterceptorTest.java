package com.exam.config;

import com.exam.model.User;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthInterceptorTest {
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new TestRoutes())
            .addInterceptors(new AuthInterceptor())
            .build();

    @Test
    void adminNamespaceRequiresAdminEvenWithAnApplicationContextPath() throws Exception {
        String student = token("student");
        String admin = token("admin");

        mvc.perform(get("/school/api/admin/sample").contextPath("/school"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/school/api/admin/sample").contextPath("/school")
                        .header("Authorization", student))
                .andExpect(status().isForbidden());
        assertNull(AuthContext.getCurrentUser());

        mvc.perform(get("/school/api/admin/sample").contextPath("/school")
                        .header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(content().string("admin"));
        assertNull(AuthContext.getCurrentUser());
    }

    @Test
    void studentNamespaceRemainsAccessibleToStudents() throws Exception {
        mvc.perform(get("/api/student/sample").header("Authorization", token("student")))
                .andExpect(status().isOk())
                .andExpect(content().string("student"));
        assertNull(AuthContext.getCurrentUser());
    }

    private static String token(String role) {
        User user = new User();
        user.setRole(role);
        return AuthContext.createToken(user);
    }

    @RestController
    static class TestRoutes {
        @GetMapping({"/api/admin/sample", "/api/student/sample"})
        String currentRole() {
            return AuthContext.getCurrentUser().getRole();
        }
    }
}
