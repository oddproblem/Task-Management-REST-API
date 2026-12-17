package com.argha.taskapi.api;

import com.argha.taskapi.model.Priority;
import com.argha.taskapi.model.Role;
import com.argha.taskapi.model.Task;
import com.argha.taskapi.model.User;
import com.argha.taskapi.repository.TaskRepository;
import com.argha.taskapi.repository.UserRepository;
import com.argha.taskapi.security.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end tests through the real security filter chain, controllers, services and database
 * (H2 locally, PostgreSQL 16 in CI). Each test runs in a transaction that is rolled back.
 */
@SpringBootTest
@Transactional
class ApiSecurityAndPaginationTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private TaskRepository taskRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtUtil jwtUtil;

    private MockMvc mvc;
    private User alice;
    private User bob;
    private User admin;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        alice = saveUser("alice", "alice@test.com", Role.USER);
        bob = saveUser("bob", "bob@test.com", Role.USER);
        admin = saveUser("admin", "admin@test.com", Role.ADMIN);
    }

    // ---------- authentication: 401 ----------

    @Test
    void noToken_isUnauthorized() throws Exception {
        mvc.perform(get("/tasks")).andExpect(status().isUnauthorized());
    }

    @Test
    void tamperedToken_isUnauthorized() throws Exception {
        // Change a character in the middle of the signature. Appending one is not enough:
        // the Base64 decoder drops leftover trailing bits, so the signature would still match.
        String token = token(alice);
        int i = token.lastIndexOf('.') + 10;
        char flipped = token.charAt(i) == 'A' ? 'B' : 'A';
        String tampered = token.substring(0, i) + flipped + token.substring(i + 1);

        mvc.perform(get("/tasks").header("Authorization", "Bearer " + tampered))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenForDeletedUser_isUnauthorized() throws Exception {
        User ghost = saveUser("ghost", "ghost@test.com", Role.USER);
        String ghostToken = token(ghost);
        userRepository.delete(ghost);
        userRepository.flush();

        mvc.perform(get("/tasks").header("Authorization", "Bearer " + ghostToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void login_wrongPassword_isUnauthorized() throws Exception {
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alice@test.com\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void register_thenLogin_returnsToken() throws Exception {
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"carol\",\"email\":\"carol@test.com\",\"password\":\"secret123\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty());

        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"carol@test.com\",\"password\":\"secret123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("carol@test.com"));
    }

    @Test
    void register_cannotSelfAssignAdmin() throws Exception {
        // An extra "role" field must never reach the entity (mass-assignment protection).
        // Depending on the JSON mapper's unknown-property setting the request is either accepted
        // with the field ignored, or rejected; both are safe, an ADMIN account is not.
        int status = mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"eve\",\"email\":\"eve@test.com\",\"password\":\"secret123\",\"role\":\"ADMIN\"}"))
                .andReturn().getResponse().getStatus();

        org.junit.jupiter.api.Assertions.assertTrue(status == 201 || status == 400, "unexpected status " + status);
        userRepository.findByEmail("eve@test.com")
                .ifPresent(eve -> org.junit.jupiter.api.Assertions.assertEquals(Role.USER, eve.getRole()));
    }

    // ---------- RBAC: 403 vs 200 ----------

    @Test
    void user_cannotUseAdminEndpoints() throws Exception {
        mvc.perform(get("/admin/users").header("Authorization", bearer(alice)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/admin/tasks").header("Authorization", bearer(alice)))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/admin/users/" + bob.getId() + "/role").header("Authorization", bearer(alice))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void user_cannotListAllUsers() throws Exception {
        mvc.perform(get("/users").header("Authorization", bearer(alice)))
                .andExpect(status().isForbidden());
    }

    @Test
    void user_canReadSelf_butNotOthers() throws Exception {
        mvc.perform(get("/users/" + alice.getId()).header("Authorization", bearer(alice)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("alice@test.com"));
        mvc.perform(get("/users/" + bob.getId()).header("Authorization", bearer(alice)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/users/me").header("Authorization", bearer(alice)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    void admin_canListUsers_paginated() throws Exception {
        mvc.perform(get("/admin/users?size=2&page=0").header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void admin_promotion_takesEffectOnNextRequest() throws Exception {
        String bobToken = bearer(bob);
        mvc.perform(get("/admin/users").header("Authorization", bobToken))
                .andExpect(status().isForbidden());

        mvc.perform(patch("/admin/users/" + bob.getId() + "/role").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));

        // Same token as before: authorities are loaded from the database, not from the token.
        mvc.perform(get("/admin/users").header("Authorization", bobToken))
                .andExpect(status().isOk());
    }

    @Test
    void admin_invalidRole_isBadRequest() throws Exception {
        mvc.perform(patch("/admin/users/" + bob.getId() + "/role").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ROOT\"}"))
                .andExpect(status().isBadRequest());
    }

    // ---------- ownership ----------

    @Test
    void user_cannotSeeOrTouchAnotherUsersTask() throws Exception {
        Task bobsTask = saveTask(bob, "bob's task", Priority.LOW, false, null);

        mvc.perform(get("/tasks/" + bobsTask.getId()).header("Authorization", bearer(alice)))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/tasks/" + bobsTask.getId()).header("Authorization", bearer(alice)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/tasks").header("Authorization", bearer(alice)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    // ---------- create, validation, auditing ----------

    @Test
    void createTask_fillsAuditFields_andDefaultsPriority() throws Exception {
        mvc.perform(post("/tasks").header("Authorization", bearer(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Write report\",\"dueDate\":\"2027-01-15\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.priority").value("MEDIUM"))
                .andExpect(jsonPath("$.dueDate").value("2027-01-15"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andExpect(jsonPath("$.createdBy").value("alice@test.com"));
    }

    @Test
    void createTask_blankTitle_isBadRequest() throws Exception {
        mvc.perform(post("/tasks").header("Authorization", bearer(alice))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"  \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createTask_acceptsDescriptionUpToTheLimit_andRejectsLonger() throws Exception {
        mvc.perform(post("/tasks").header("Authorization", bearer(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"long\",\"description\":\"" + "d".repeat(2000) + "\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/tasks").header("Authorization", bearer(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"too long\",\"description\":\"" + "d".repeat(2001) + "\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void toggle_setsCompletedAt_andClearsItWhenReopened() throws Exception {
        Task task = saveTask(alice, "finish me", Priority.MEDIUM, false, null);

        mvc.perform(patch("/tasks/" + task.getId() + "/toggle").header("Authorization", bearer(alice)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true))
                .andExpect(jsonPath("$.completedAt").isNotEmpty());
        mvc.perform(patch("/tasks/" + task.getId() + "/toggle").header("Authorization", bearer(alice)))
                .andExpect(jsonPath("$.completed").value(false))
                .andExpect(jsonPath("$.completedAt").isEmpty());
    }

    @Test
    void frontendFiles_areServedWithoutLogin() throws Exception {
        for (String path : new String[]{"/index.html", "/style.css", "/script.js", "/fonts/schibsted-grotesk.woff2"}) {
            mvc.perform(get(path)).andExpect(status().isOk());
        }
    }

    // ---------- error responses ----------

    @Test
    void register_duplicateEmail_isBadRequest() throws Exception {
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alice2\",\"email\":\"alice@test.com\",\"password\":\"secret123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Email already registered"));
    }

    @Test
    void malformedJson_isBadRequest() throws Exception {
        mvc.perform(post("/tasks").header("Authorization", bearer(alice))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed request body"));
    }

    @Test
    void unsupportedMediaType_is415() throws Exception {
        mvc.perform(post("/tasks").header("Authorization", bearer(alice))
                        .contentType(MediaType.TEXT_PLAIN).content("hello"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void unknownSortField_isBadRequest_withoutInternals() throws Exception {
        mvc.perform(get("/tasks?sort=nope,asc").header("Authorization", bearer(alice)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid sort or filter parameter"));
    }

    @Test
    void openApiDocs_areServed() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/tasks']").exists());
    }

    // ---------- pagination and filtering ----------

    @Test
    void listTasks_isPaginated() throws Exception {
        for (int i = 0; i < 25; i++) {
            saveTask(alice, "task " + i, Priority.MEDIUM, false, null);
        }

        mvc.perform(get("/tasks?page=1&size=10").header("Authorization", bearer(alice)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(10)))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.totalElements").value(25))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.last").value(false));

        mvc.perform(get("/tasks?page=2&size=10").header("Authorization", bearer(alice)))
                .andExpect(jsonPath("$.content", hasSize(5)))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void listTasks_pageSizeIsCapped() throws Exception {
        mvc.perform(get("/tasks?size=5000").header("Authorization", bearer(alice)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
    }

    @Test
    void listTasks_filtersByCompletedPriorityAndDueDate() throws Exception {
        LocalDate today = LocalDate.of(2027, 1, 10);
        saveTask(alice, "high open soon", Priority.HIGH, false, today.plusDays(2));
        saveTask(alice, "high open later", Priority.HIGH, false, today.plusDays(30));
        saveTask(alice, "high done", Priority.HIGH, true, today.plusDays(1));
        saveTask(alice, "low open", Priority.LOW, false, today.plusDays(1));

        mvc.perform(get("/tasks?priority=HIGH&completed=false").header("Authorization", bearer(alice)))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].priority", everyItem(is("HIGH"))))
                .andExpect(jsonPath("$.content[*].completed", everyItem(is(false))));

        mvc.perform(get("/tasks?priority=HIGH&completed=false&dueTo=" + today.plusDays(7))
                        .header("Authorization", bearer(alice)))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("high open soon"));

        mvc.perform(get("/tasks?dueFrom=" + today.plusDays(10)).header("Authorization", bearer(alice)))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("high open later"));
    }

    @Test
    void listTasks_sortsByDueDate() throws Exception {
        saveTask(alice, "third", Priority.LOW, false, LocalDate.of(2027, 3, 1));
        saveTask(alice, "first", Priority.LOW, false, LocalDate.of(2027, 1, 1));
        saveTask(alice, "second", Priority.LOW, false, LocalDate.of(2027, 2, 1));

        mvc.perform(get("/tasks?sort=dueDate,asc").header("Authorization", bearer(alice)))
                .andExpect(jsonPath("$.content[0].title").value("first"))
                .andExpect(jsonPath("$.content[2].title").value("third"));
    }

    @Test
    void listTasks_invalidPriority_isBadRequest() throws Exception {
        mvc.perform(get("/tasks?priority=URGENT").header("Authorization", bearer(alice)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void admin_seesEveryUsersTasks_andCanFilterByUser() throws Exception {
        saveTask(alice, "a1", Priority.LOW, false, null);
        saveTask(alice, "a2", Priority.HIGH, false, null);
        saveTask(bob, "b1", Priority.HIGH, false, null);

        mvc.perform(get("/admin/tasks").header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));

        mvc.perform(get("/admin/tasks?userId=" + bob.getId()).header("Authorization", bearer(admin)))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("b1"));

        mvc.perform(get("/admin/tasks?priority=HIGH").header("Authorization", bearer(admin)))
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    // ---------- helpers ----------

    private User saveUser(String username, String email, String role) {
        User u = new User();
        u.setUsername(username);
        u.setEmail(email);
        u.setPassword(passwordEncoder.encode("secret123"));
        u.setRole(role);
        return userRepository.saveAndFlush(u);
    }

    private Task saveTask(User owner, String title, Priority priority, boolean completed, LocalDate due) {
        Task t = new Task();
        t.setTitle(title);
        t.setPriority(priority);
        t.setCompleted(completed);
        t.setDueDate(due);
        t.setUser(owner);
        return taskRepository.saveAndFlush(t);
    }

    private String token(User u) {
        return jwtUtil.generateToken(u.getEmail(), u.getRole());
    }

    private String bearer(User u) {
        return "Bearer " + token(u);
    }
}
