package com.ulo.features;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ulo.auth.MailProperties;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmploymentType;
import com.ulo.notifications.NotificationService;
import com.ulo.policies.Policy;
import com.ulo.policies.PolicyRepository;
import com.ulo.policies.PolicyTrigger;
import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class MasterFeaturesIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private PolicyRepository policyRepository;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private MailProperties mailProperties;

    private User ensureUser(String email, String name, Role role, String rawPassword) {
        return userRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            User u = new User();
            u.setEmail(email);
            u.setName(name);
            u.setRole(role);
            u.setPasswordHash(passwordEncoder.encode(rawPassword));
            return userRepository.save(u);
        });
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                java.util.Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }

    @Test
    void globalSearchEnforcesRbacAcrossPeoplePoliciesAndTasks() throws Exception {
        User admin = ensureUser("search.admin@ulo.test", "Search Admin", Role.HR_ADMIN, "AdminPass123!");
        User mgr1 = ensureUser("search.mgr1@ulo.test", "Manager One", Role.MANAGER, "MgrPass123!");
        User mgr2 = ensureUser("search.mgr2@ulo.test", "Manager Two", Role.MANAGER, "MgrPass123!");

        Employee emp1 = new Employee();
        emp1.setEmployeeCode("SRCH-001");
        emp1.setName("Riya ManagedByOne");
        emp1.setEmail("riya.one@ulo.test");
        emp1.setDepartment("Engineering");
        emp1.setJobRole("Software Engineer");
        emp1.setEmploymentType(EmploymentType.FULL_TIME);
        emp1.setStatus(EmployeeStatus.PROVISIONED);
        emp1.setManager(mgr1);
        employeeRepository.save(emp1);

        Employee emp2 = new Employee();
        emp2.setEmployeeCode("SRCH-002");
        emp2.setName("Arjun ManagedByTwo");
        emp2.setEmail("arjun.two@ulo.test");
        emp2.setDepartment("Engineering");
        emp2.setJobRole("Software Engineer");
        emp2.setEmploymentType(EmploymentType.FULL_TIME);
        emp2.setStatus(EmployeeStatus.PROVISIONED);
        emp2.setManager(mgr2);
        employeeRepository.save(emp2);

        if (policyRepository.findAll().stream().noneMatch(p -> "Searchable GitHub Policy".equals(p.getName()))) {
            Policy policy = new Policy();
            policy.setName("Searchable GitHub Policy");
            policy.setTrigger(PolicyTrigger.JOINER);
            policy.setTargetSystem("GITHUB");
            policy.setEntitlementKey("eng-core");
            policy.setEnabled(true);
            policyRepository.save(policy);
        }

        String adminToken = loginAndGetToken(admin.getEmail(), "AdminPass123!");
        String mgr1Token = loginAndGetToken(mgr1.getEmail(), "MgrPass123!");

        mockMvc.perform(get("/api/v1/search").param("q", "ManagedBy"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/search").param("q", "ManagedBy")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.people.length()").value(2));

        mockMvc.perform(get("/api/v1/search").param("q", "ManagedBy")
                        .header("Authorization", "Bearer " + mgr1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.people.length()").value(1))
                .andExpect(jsonPath("$.people[0].email").value("riya.one@ulo.test"));

        mockMvc.perform(get("/api/v1/search").param("q", "Searchable")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.policies[0].name").value("Searchable GitHub Policy"));

        mockMvc.perform(get("/api/v1/search").param("q", "Searchable")
                        .header("Authorization", "Bearer " + mgr1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.policies.length()").value(0));
    }

    @Test
    void forgotPasswordFailsWith503WhenMailModeUnconfigured() throws Exception {
        String previousMode = mailProperties.getMode();
        try {
            mailProperties.setMode("unconfigured");
            mockMvc.perform(post("/api/v1/auth/forgot-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"nobody@ulo.test\"}"))
                    .andExpect(status().isServiceUnavailable());
        } finally {
            mailProperties.setMode(previousMode);
        }
    }

    @Test
    void notificationsIsolateRecipientsDeduplicateAndSupportReadState() throws Exception {
        User userA = ensureUser("notif.a@ulo.test", "Notif User A", Role.HR_ADMIN, "PassA123!");
        User userB = ensureUser("notif.b@ulo.test", "Notif User B", Role.MANAGER, "PassB123!");

        notificationService.notifyUser(
                userA.getId(), "APPROVAL_APPROVED", "Approved A", "Msg A", "APPROVAL", 101L, "dedupe-a-1");
        notificationService.notifyUser(
                userA.getId(), "APPROVAL_APPROVED", "Approved A", "Msg A", "APPROVAL", 101L, "dedupe-a-1");
        notificationService.notifyUser(
                userB.getId(), "APPROVAL_PENDING", "Pending B", "Msg B", "APPROVAL", 102L, "dedupe-b-1");

        String tokenA = loginAndGetToken(userA.getEmail(), "PassA123!");
        String tokenB = loginAndGetToken(userB.getEmail(), "PassB123!");

        MvcResult listA = mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andReturn();
        long notifAId = objectMapper.readTree(listA.getResponse().getContentAsString()).get(0).get("id").asLong();

        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1));

        // User B cannot mark User A's notification as read
        mockMvc.perform(patch("/api/v1/notifications/" + notifAId + "/read")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/v1/notifications/" + notifAId + "/read")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));

        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));

        mockMvc.perform(patch("/api/v1/notifications/read-all")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updated").value(1));
    }

    @Test
    void logoutRevokesJwtTokenServerSide() throws Exception {
        User u = ensureUser("logout.user@ulo.test", "Logout User", Role.HR_ADMIN, "LogoutPass123!");
        String token = loginAndGetToken(u.getEmail(), "LogoutPass123!");

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void forgotPasswordDeliversRealSmtpEmailAndCompletesOtpReset() throws Exception {
        User user = ensureUser("reset.user@ulo.test", "Reset User", Role.HR_ADMIN, "OldPass123!");

        try (ServerSocket smtpServer = new ServerSocket(0)) {
            int port = smtpServer.getLocalPort();
            mailProperties.setMode("mailpit");
            mailProperties.setHost("127.0.0.1");
            mailProperties.setPort(port);
            mailProperties.setUsername("");
            mailProperties.setPassword("");
            mailProperties.setFrom("no-reply@orchestrator.test");
            mailProperties.setSmtpAuth(false);
            mailProperties.setStarttls(false);

            CompletableFuture<String> capturedEmail = CompletableFuture.supplyAsync(() -> {
                try (Socket client = smtpServer.accept();
                     BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
                     PrintWriter out = new PrintWriter(client.getOutputStream(), true, StandardCharsets.UTF_8)) {
                    out.println("220 localhost SimpleSMTP");
                    StringBuilder data = new StringBuilder();
                    boolean inData = false;
                    String line;
                    while ((line = in.readLine()) != null) {
                        if (!inData) {
                            String upper = line.toUpperCase();
                            if (upper.startsWith("EHLO") || upper.startsWith("HELO")) {
                                out.println("250-localhost");
                                out.println("250 OK");
                            } else if (upper.startsWith("MAIL FROM") || upper.startsWith("RCPT TO")) {
                                out.println("250 OK");
                            } else if (upper.equals("DATA")) {
                                out.println("354 Start mail input; end with <CRLF>.<CRLF>");
                                inData = true;
                            } else if (upper.equals("QUIT")) {
                                out.println("221 Bye");
                                break;
                            } else {
                                out.println("250 OK");
                            }
                        } else {
                            if (line.equals(".")) {
                                out.println("250 OK");
                                inData = false;
                            } else {
                                data.append(line).append('\n');
                            }
                        }
                    }
                    return data.toString();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            // Request for nonexistent email gives identical generic response
            mockMvc.perform(post("/api/v1/auth/forgot-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"nobody@ulo.test\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.message").value("If an account exists for this email address, a recovery code will be sent shortly."));

            // Request for real registered email triggers SMTP email
            mockMvc.perform(post("/api/v1/auth/forgot-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"reset.user@ulo.test\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.message").value("If an account exists for this email address, a recovery code will be sent shortly."));

            String rawMail = capturedEmail.get(10, TimeUnit.SECONDS);
            Matcher matcher = Pattern.compile("recovery code is:\\s*(\\d{6})").matcher(rawMail);
            assertThat(matcher.find()).isTrue();
            String otp = matcher.group(1);

            // Immediate resend blocked by 60s cooldown
            mockMvc.perform(post("/api/v1/auth/resend-reset-otp")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"reset.user@ulo.test\"}"))
                    .andExpect(status().isBadRequest());

            // Wrong OTP fails
            mockMvc.perform(post("/api/v1/auth/verify-reset-otp")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"reset.user@ulo.test\",\"otp\":\"000000\"}"))
                    .andExpect(status().isBadRequest());

            // Valid OTP issues single-use resetToken
            MvcResult verifyRes = mockMvc.perform(post("/api/v1/auth/verify-reset-otp")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(
                                    java.util.Map.of("email", "reset.user@ulo.test", "otp", otp))))
                    .andExpect(status().isOk())
                    .andReturn();
            String resetToken = objectMapper.readTree(verifyRes.getResponse().getContentAsString())
                    .get("resetToken").asText();
            assertThat(resetToken).isNotBlank();

            // Mismatched confirmation fails
            mockMvc.perform(post("/api/v1/auth/reset-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(java.util.Map.of(
                                    "resetToken", resetToken,
                                    "newPassword", "NewSecurePass123!",
                                    "confirmPassword", "DifferentPass123!"))))
                    .andExpect(status().isBadRequest());

            // Valid reset succeeds
            mockMvc.perform(post("/api/v1/auth/reset-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(java.util.Map.of(
                                    "resetToken", resetToken,
                                    "newPassword", "NewSecurePass123!",
                                    "confirmPassword", "NewSecurePass123!"))))
                    .andExpect(status().isOk());

            // Replay of resetToken rejected
            mockMvc.perform(post("/api/v1/auth/reset-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(java.util.Map.of(
                                    "resetToken", resetToken,
                                    "newPassword", "AnotherPass123!",
                                    "confirmPassword", "AnotherPass123!"))))
                    .andExpect(status().isBadRequest());

            // Old password rejected, new password succeeds
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"reset.user@ulo.test\",\"password\":\"OldPass123!\"}"))
                    .andExpect(status().isUnauthorized());

            String newJwt = loginAndGetToken("reset.user@ulo.test", "NewSecurePass123!");
            assertThat(newJwt).isNotBlank();
        }
    }
}
