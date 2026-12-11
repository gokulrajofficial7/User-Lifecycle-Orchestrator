package com.ulo.connectors;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.events.guild.member.GuildMemberJoinEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.requests.GatewayIntent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/**
 * Spring-managed JDA Gateway lifecycle component for Discord GuildMemberJoin events.
 * Starts only when Discord credentials are configured and discordJdaEnabled is true;
 * otherwise reports NOT_CONFIGURED without blocking application startup.
 */
@Component
public class DiscordJdaLifecycleManager implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(DiscordJdaLifecycleManager.class);

    private final ConnectorProperties properties;
    private final DiscordConnector discordConnector;
    private final DiscordGuildMemberJoinService joinService;

    private volatile boolean running = false;
    private volatile String status = "NOT_CONFIGURED";
    private volatile JDA jda;

    public DiscordJdaLifecycleManager(ConnectorProperties properties,
                                      DiscordConnector discordConnector,
                                      DiscordGuildMemberJoinService joinService) {
        this.properties = properties;
        this.discordConnector = discordConnector;
        this.joinService = joinService;
    }

    @Override
    public void start() {
        if (!properties.isDiscordJdaEnabled() || !discordConnector.isConfigured()) {
            this.status = "NOT_CONFIGURED";
            this.running = false;
            log.info("Discord JDA listener NOT_CONFIGURED (missing DISCORD_BOT_TOKEN/DISCORD_GUILD_ID or disabled); skipping gateway startup.");
            return;
        }
        try {
            this.jda = JDABuilder.createDefault(properties.getDiscordBotToken(), GatewayIntent.GUILD_MEMBERS)
                    .addEventListeners(new ListenerAdapter() {
                        @Override
                        public void onGuildMemberJoin(GuildMemberJoinEvent event) {
                            joinService.handleMemberJoin(event.getGuild().getId(), event.getUser().getId());
                        }
                    })
                    .build();
            this.running = true;
            this.status = "CONNECTED";
            log.info("Discord JDA GuildMemberJoin listener started for configured guild.");
        } catch (Exception ex) {
            this.running = false;
            this.status = "FAILED";
            log.warn("Discord JDA listener failed to start ({}); continuing without gateway.", ex.getClass().getSimpleName());
        }
    }

    @Override
    public void stop() {
        if (this.jda != null) {
            this.jda.shutdown();
            this.jda = null;
        }
        this.running = false;
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    public String getStatus() {
        return status;
    }

    @Override
    public boolean isAutoStartup() {
        return true;
    }
}
