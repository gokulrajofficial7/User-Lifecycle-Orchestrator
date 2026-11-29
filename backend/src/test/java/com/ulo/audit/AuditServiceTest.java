package com.ulo.audit;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AuditServiceTest {

    @Autowired
    private AuditService auditService;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private CanonicalJsonSerializer canonicalJsonSerializer;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void genesisRowHashIsReproducibleAndValid() {
        AuditLog genesis = auditLogRepository.findById(1L).orElseThrow();
        String recomputed = AuditHashUtil.computeHash(
                genesis.getPrevHash(),
                genesis.getPayloadJson(),
                genesis.getCreatedAt()
        );

        assertThat(recomputed).isEqualTo(genesis.getHash());
        assertThat(recomputed).isEqualTo("e2dda1cb626ea531659260d19449058e0b67d24ff0cca4d11b3642795842dc0c");
    }

    @Test
    void canonicalJsonSortsKeysAndRedactsSecrets() {
        Map<String, Object> nested = new LinkedHashMap<>();
        nested.put("zKey", "last");
        nested.put("accessToken", "super-secret-jwt");
        nested.put("aKey", "first");

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("password", "hunter2");
        payload.put("zebra", 1);
        payload.put("alpha", nested);
        payload.put("clientSecret", "shhh");

        String json = canonicalJsonSerializer.serialize(payload);
        assertThat(json).isEqualTo(
                "{\"alpha\":{\"aKey\":\"first\",\"accessToken\":\"[REDACTED]\",\"zKey\":\"last\"}," +
                        "\"clientSecret\":\"[REDACTED]\",\"password\":\"[REDACTED]\",\"zebra\":1}"
        );
    }

    @Test
    @Transactional
    void recordingEntriesExtendsHashChainAndVerifiesCleanly() {
        AuditLog first = auditService.record("admin@ulo.local", "USER_CREATED", "USER", "10",
                Map.of("email", "mgr@ulo.local", "password", "raw"));
        AuditLog second = auditService.record("admin@ulo.local", "POLICY_UPDATED", "POLICY", "5",
                Map.of("targetSystem", "GITHUB"));

        assertThat(second.getPrevHash()).isEqualTo(first.getHash());
        assertThat(first.getPayloadJson()).contains("\"[REDACTED]\"");
        assertThat(first.getPayloadJson()).doesNotContain("raw");

        AuditVerificationResponse verification = auditService.verifyChain();
        assertThat(verification.valid()).isTrue();
        assertThat(verification.firstBrokenSeq()).isNull();
        assertThat(verification.totalEntries()).isGreaterThanOrEqualTo(3);
    }

    @Test
    @Transactional
    void tamperingWithPayloadIsDetectedByVerifyChain() {
        AuditLog recorded = auditService.record("admin@ulo.local", "TEST_EVENT", "SYSTEM", "99",
                Map.of("status", "OK"));

        entityManager.flush();
        jdbcTemplate.update("UPDATE audit_logs SET payload_json = ? WHERE seq = ?",
                "{\"status\":\"TAMPERED\"}", recorded.getSeq());
        entityManager.clear();

        AuditVerificationResponse verification = auditService.verifyChain();
        assertThat(verification.valid()).isFalse();
        assertThat(verification.firstBrokenSeq()).isEqualTo(recorded.getSeq());
    }

    @Test
    void verifyEndpointRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/audit/verify"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "MANAGER")
    void verifyEndpointForbidsManager() throws Exception {
        mockMvc.perform(get("/api/v1/audit/verify"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "HR_ADMIN")
    void verifyEndpointAllowsHrAdmin() throws Exception {
        mockMvc.perform(get("/api/v1/audit/verify"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.totalEntries").isNumber());
    }
}
