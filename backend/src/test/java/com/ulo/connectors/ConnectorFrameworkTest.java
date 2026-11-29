package com.ulo.connectors;

import com.ulo.employees.Employee;
import com.ulo.integrations.IntegrationConfig;
import com.ulo.integrations.IntegrationHealthStatus;
import com.ulo.policies.PolicyActionType;
import com.ulo.policies.PolicyApp;
import com.ulo.provisioning.ConnectorOutcome;
import com.ulo.provisioning.ProvisioningTask;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ConnectorFrameworkTest {

    @Test
    void unconfiguredConnectorsFailClosedWithoutFakeSuccess() {
        ConnectorProperties emptyProps = new ConnectorProperties();
        RestClient.Builder builder = RestClient.builder();

        GitHubConnector gh = new GitHubConnector(emptyProps, builder);
        assertThat(gh.isConfigured()).isFalse();
        assertThat(gh.testConnection(null).status()).isEqualTo(IntegrationHealthStatus.UNCONFIGURED);

        DiscordConnector dc = new DiscordConnector(emptyProps, builder);
        assertThat(dc.isConfigured()).isFalse();
        assertThat(dc.testConnection(null).status()).isEqualTo(IntegrationHealthStatus.UNCONFIGURED);
    }

    @Test
    void githubConnectorExecutesTeamMembershipAndMapsRateLimitsAsTransient() {
        ConnectorProperties props = new ConnectorProperties();
        props.setGithubToken("test-gh-token");
        props.setGithubOrg("acme-org");

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo("https://api.github.com/orgs/acme-org/teams/eng/memberships/alice-gh"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(header("Authorization", "Bearer test-gh-token"))
                .andRespond(withSuccess());

        server.expect(requestTo("https://api.github.com/orgs/acme-org/teams/eng/memberships/alice-gh"))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        GitHubConnector connector = new GitHubConnector(props, builder);
        Employee emp = new Employee();
        emp.setGithubUsername("alice-gh");

        ProvisioningTask addTask = new ProvisioningTask();
        addTask.setTargetSystem(PolicyApp.GITHUB);
        addTask.setOperation(PolicyActionType.ADD_TO_TEAM);
        addTask.setEntitlementKey("eng");

        ConnectorOutcome ok = connector.execute(addTask, emp, new IntegrationConfig());
        assertThat(ok.success()).isTrue();
        assertThat(ok.externalAccountId()).isEqualTo("alice-gh");

        ProvisioningTask removeTask = new ProvisioningTask();
        removeTask.setTargetSystem(PolicyApp.GITHUB);
        removeTask.setOperation(PolicyActionType.REMOVE_FROM_TEAM);
        removeTask.setEntitlementKey("eng");

        ConnectorOutcome rateLimited = connector.execute(removeTask, emp, new IntegrationConfig());
        assertThat(rateLimited.success()).isFalse();
        assertThat(rateLimited.transientFailure()).isTrue();
        assertThat(rateLimited.errorCode()).isEqualTo("HTTP_429");

        server.verify();
    }
}
