package uk.co.xfour.creeperconsent;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Paper plugin that makes creepers ask a player for permission before they explode.
 */
public class CreeperConsent extends JavaPlugin {
    private static final long WAITING_TICK_PERIOD = 10L;

    private ConsentListener listener;
    private boolean freezeWhileWaiting;
    private String titleMessage;
    private String acceptMessage;
    private String denyMessage;

    @Override
    public void onEnable() {
        ResourceUpdater.update(this, "config.yml");
        FileConfiguration config = getConfig();
        freezeWhileWaiting = config.getBoolean("freeze-while-waiting", true);
        titleMessage = config.getString("messages.title", "A creeper has asked for permission to explode");
        acceptMessage = config.getString("messages.accept", "Sure, let's go");
        denyMessage = config.getString("messages.deny", "Nah, not today");

        ConsentListener consentListener = new ConsentListener(this, new ConsentTracker());
        // Always thaw leftovers, even when disabled, so turning the plugin off cannot strand a creeper.
        consentListener.thawLoadedCreepers();

        if (!config.getBoolean("enabled", true)) {
            getLogger().info("CreeperConsent is disabled in config. Plugin loaded but inactive.");
            return;
        }

        listener = consentListener;
        getServer().getPluginManager().registerEvents(listener, this);
        getServer().getScheduler().runTaskTimer(this, listener::tickWaitingCreepers, WAITING_TICK_PERIOD,
            WAITING_TICK_PERIOD);
        getLogger().info("CreeperConsent enabled! Creepers will now ask for permission.");
    }

    @Override
    public void onDisable() {
        if (listener != null) {
            listener.releaseAll();
            listener = null;
        }
        getServer().getScheduler().cancelTasks(this);
    }

    /**
     * Returns whether creepers stand still while they wait for an answer.
     *
     * @return {@code true} when waiting creepers are frozen in place
     */
    public boolean freezeWhileWaiting() {
        return freezeWhileWaiting;
    }

    /**
     * Returns the prompt title.
     *
     * @return the configured title, which may contain {@code &} colour codes
     */
    public String titleMessage() {
        return titleMessage;
    }

    /**
     * Returns the accept button label.
     *
     * @return the configured label, which may contain {@code &} colour codes
     */
    public String acceptMessage() {
        return acceptMessage;
    }

    /**
     * Returns the deny button label.
     *
     * @return the configured label, which may contain {@code &} colour codes
     */
    public String denyMessage() {
        return denyMessage;
    }
}
