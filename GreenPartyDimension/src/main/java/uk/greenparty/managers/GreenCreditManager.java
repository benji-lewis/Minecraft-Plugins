package uk.greenparty.managers;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import org.bukkit.entity.Player;
import uk.greenparty.GreenPartyPlugin;
import uk.greenparty.util.AtomicFileWriter;

import java.io.*;
import java.lang.reflect.Type;
import java.util.*;

/**
 * GreenCreditManager — the official currency of the Verdant Utopia.
 *
 * Green Credits (GC) cannot be spent on fossil fuels.
 * They cannot, in fact, be spent on anything yet.
 * But they accumulate, and that is what matters.
 * The council is working on a shop. It has been in committee since 2023.
 */
public class GreenCreditManager {

    private final GreenPartyPlugin plugin;
    private final Map<UUID, Integer> creditBalances = new HashMap<>();

    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private File dataFile;

    // Credit amounts for various actions (from config)
    private int creditsCouncilTask;
    private int creditsQuest;
    private int creditsVoting;

    public GreenCreditManager(GreenPartyPlugin plugin) {
        this.plugin = plugin;
        loadConfig();
        loadData();
    }

    // ─── Config ────────────────────────────────────────────────────────────────

    private void loadConfig() {
        creditsCouncilTask = plugin.getConfig().getInt("green-credits.rewards.council-task", 10);
        creditsQuest       = plugin.getConfig().getInt("green-credits.rewards.quest",        5);
        creditsVoting      = plugin.getConfig().getInt("green-credits.rewards.voting",        2);
    }

    // ─── Persistence (JSON) ───────────────────────────────────────────────────

    private void loadData() {
        dataFile = new File(plugin.getDataFolder(), "playerdata/green-credits.json");
        dataFile.getParentFile().mkdirs();

        if (!dataFile.exists()) {
            plugin.getLogger().info("[GreenCredits] No data file found — starting fresh. All players begin with 0 GC.");
            return;
        }

        try (Reader reader = new FileReader(dataFile)) {
            Type type = new TypeToken<Map<String, Integer>>() {}.getType();
            Map<String, Integer> raw = gson.fromJson(reader, type);
            if (raw != null) {
                for (Map.Entry<String, Integer> entry : raw.entrySet()) {
                    try {
                        creditBalances.put(UUID.fromString(entry.getKey()), entry.getValue());
                    } catch (IllegalArgumentException ignored) {}
                }
            }
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().severe("[GreenCredits] Failed to load data: " + e.getMessage());
        }

        plugin.getLogger().info("[GreenCredits] Loaded balances for " + creditBalances.size() + " players.");
    }

    public void saveAll() {
        Map<String, Integer> raw = new LinkedHashMap<>();
        for (Map.Entry<UUID, Integer> entry : creditBalances.entrySet()) {
            raw.put(entry.getKey().toString(), entry.getValue());
        }

        try (Writer writer = new AtomicFileWriter(dataFile)) {
            gson.toJson(raw, writer);
        } catch (IOException e) {
            plugin.getLogger().severe("[GreenCredits] Failed to save data: " + e.getMessage());
        }
    }

    public void savePlayer(Player player) {
        // For efficiency we save all on server stop; individual saves only on quit
        saveAll();
    }

    public void loadPlayer(Player player) {
        // Ensure player has an entry
        creditBalances.computeIfAbsent(player.getUniqueId(), k -> 0);
    }

    // ─── Balance API ──────────────────────────────────────────────────────────

    public int getBalance(Player player) {
        return creditBalances.getOrDefault(player.getUniqueId(), 0);
    }

    /**
     * Applies a seasonal multiplier to a credit award, rounding to the nearest credit and
     * never reducing a positive award below 1.
     *
     * @param amount     the base amount (expected to be positive)
     * @param multiplier the multiplier; values that are not finite or below 1 are ignored
     * @return the amount to award
     */
    public static int applyMultiplier(int amount, double multiplier) {
        if (amount <= 0) return amount;
        if (Double.isNaN(multiplier) || Double.isInfinite(multiplier) || multiplier <= 1.0) return amount;
        long boosted = Math.round(amount * multiplier);
        return (int) Math.max(1, Math.min(Integer.MAX_VALUE, boosted));
    }

    /**
     * Awards Green Credits to a player, applying any active seasonal bonus, and notifies them.
     *
     * @param player the recipient
     * @param amount the base amount; non-positive amounts are ignored
     * @param reason short description shown to the player
     */
    public void addCredits(Player player, int amount, String reason) {
        if (amount <= 0) return;
        // The seasonal bonus is announced server-wide by ProgressionManager; apply it here so
        // the announced "bonus day" actually changes what players earn.
        ProgressionManager progression = plugin.getProgressionManager();
        if (progression != null) {
            int boosted = applyMultiplier(amount, progression.getSeasonalMultiplier());
            if (boosted != amount) {
                reason = reason + ", seasonal bonus";
                amount = boosted;
            }
        }
        UUID uuid = player.getUniqueId();
        int newBalance = creditBalances.getOrDefault(uuid, 0) + amount;
        creditBalances.put(uuid, newBalance);

        player.sendMessage("§2[Green Credits] §a+" + amount + " GC §7(" + reason + ") §8→ Balance: §a" + newBalance + " GC");

        // Check achievement
        plugin.getAchievementManager().checkGreenCredits(player, newBalance);
    }

    public boolean deductCredits(Player player, int amount) {
        UUID uuid = player.getUniqueId();
        if (amount <= 0) return true; // nothing to deduct
        int current = creditBalances.getOrDefault(uuid, 0);
        if (current < amount) return false;
        creditBalances.put(uuid, current - amount);
        return true;
    }

    /**
     * Admin give credits. Returns false if player not found.
     */
    public void giveCreditsById(UUID uuid, int amount, String byName) {
        int newBalance = creditBalances.getOrDefault(uuid, 0) + amount;
        creditBalances.put(uuid, newBalance);
        plugin.getLogger().info("[GreenCredits] " + byName + " gave " + amount + " GC to " + uuid + ". New balance: " + newBalance);
    }

    // ─── Reward Shortcuts ─────────────────────────────────────────────────────

    public void rewardQuestCompletion(Player player) {
        addCredits(player, creditsQuest, "quest completed");
    }

    public void rewardCouncilTask(Player player) {
        addCredits(player, creditsCouncilTask, "council task");
    }

    public void rewardVoting(Player player) {
        addCredits(player, creditsVoting, "voted");
    }

    // ─── Formatting ──────────────────────────────────────────────────────────

    public String formatBalance(Player player) {
        int bal = getBalance(player);
        return "§a" + bal + " §2Green Credits§7";
    }
}
