package com.ulo.connectors;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "ulo.connectors")
public class ConnectorProperties {

    private String githubToken = "";
    private String githubOrg = "";
    private String githubApiBase = "https://api.github.com";

    private String discordBotToken = "";
    private String discordGuildId = "";
    private String discordInviteChannelId = "";
    private boolean discordJdaEnabled = true;
    private String discordApiBase = "https://discord.com/api/v10";

    private String slackBotToken = "";
    private String slackApiBase = "https://slack.com/api";

    private String emailApiKey = "";
    private String emailFrom = "";
    private String emailApiBase = "https://api.resend.com";
    private boolean simulatedMode = false;

    public boolean isSimulatedMode() { return simulatedMode; }
    public void setSimulatedMode(boolean simulatedMode) { this.simulatedMode = simulatedMode; }

    public String getGithubToken() { return githubToken; }
    public void setGithubToken(String githubToken) { this.githubToken = githubToken; }

    public String getGithubOrg() { return githubOrg; }
    public void setGithubOrg(String githubOrg) { this.githubOrg = githubOrg; }

    public String getGithubApiBase() { return githubApiBase; }
    public void setGithubApiBase(String githubApiBase) { this.githubApiBase = githubApiBase; }

    public String getDiscordBotToken() { return discordBotToken; }
    public void setDiscordBotToken(String discordBotToken) { this.discordBotToken = discordBotToken; }

    public String getDiscordGuildId() { return discordGuildId; }
    public void setDiscordGuildId(String discordGuildId) { this.discordGuildId = discordGuildId; }

    public String getDiscordInviteChannelId() { return discordInviteChannelId; }
    public void setDiscordInviteChannelId(String discordInviteChannelId) { this.discordInviteChannelId = discordInviteChannelId; }

    public boolean isDiscordJdaEnabled() { return discordJdaEnabled; }
    public void setDiscordJdaEnabled(boolean discordJdaEnabled) { this.discordJdaEnabled = discordJdaEnabled; }

    public String getDiscordApiBase() { return discordApiBase; }
    public void setDiscordApiBase(String discordApiBase) { this.discordApiBase = discordApiBase; }

    public String getSlackBotToken() { return slackBotToken; }
    public void setSlackBotToken(String slackBotToken) { this.slackBotToken = slackBotToken; }

    public String getSlackApiBase() { return slackApiBase; }
    public void setSlackApiBase(String slackApiBase) { this.slackApiBase = slackApiBase; }

    public String getEmailApiKey() { return emailApiKey; }
    public void setEmailApiKey(String emailApiKey) { this.emailApiKey = emailApiKey; }

    public String getEmailFrom() { return emailFrom; }
    public void setEmailFrom(String emailFrom) { this.emailFrom = emailFrom; }

    public String getEmailApiBase() { return emailApiBase; }
    public void setEmailApiBase(String emailApiBase) { this.emailApiBase = emailApiBase; }
}
