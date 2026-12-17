package uk.greenparty.managers;

import org.bukkit.Bukkit;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import uk.greenparty.GreenPartyPlugin;
import uk.greenparty.routines.Routine;
import uk.greenparty.routines.RoutineManager;
import uk.greenparty.routines.RoutineStep;
import uk.greenparty.routines.steps.ActionStep;
import uk.greenparty.routines.steps.EmoteStep;
import uk.greenparty.routines.steps.HoldStep;
import uk.greenparty.routines.steps.MoveToStep;
import uk.greenparty.routines.steps.TurnFaceStep;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * DebateManager — the rules of the Green Council's player-voted debates.
 *
 * <p>Every half hour two councillors argue about an increasingly absurd policy proposal while
 * the rest of the council watches. Players vote for a side and win (or lose) Green Credits.
 * The debates are entirely non-binding.</p>
 *
 * <p>This class owns the <em>game</em>: the topics, the vote and the rewards. It does not move
 * or lock councillors and it has no timers of its own. The performance is a routine that this
 * class scripts and hands to the routine engine ({@link RoutineManager}): the councillors walk
 * to the podiums during the announced countdown, the lines are steps of the routine, and the
 * engine's single record of who is busy keeps every other routine away from them. The routine
 * director asks {@link #directorPoll} once a second whether a debate is due, so debates are
 * scheduled by the same scheduler as everything else the councillors do.</p>
 */
public class DebateManager {

    /** Where a debate stands. */
    private enum Phase {
        /** No debate. */
        NONE,
        /** Announced; the councillors are gathering and voting is not open yet. */
        COUNTDOWN,
        /** The councillors are arguing and players can vote. */
        ACTIVE
    }

    /** Name of the routine a debate is performed as (shown by {@code /routine status}). */
    public static final String ROUTINE_NAME = "council_debate";

    private static final int DEBATE_INTERVAL_TICKS = 20 * 60 * 30; // 30 minutes
    private static final int ANNOUNCEMENT_OFFSET_TICKS = 20 * 60 * 2; // 2 minutes
    private static final int LINE_PAUSE_TICKS = 80; // 4 seconds between lines
    private static final long RETRY_TICKS = 1200L;
    private static final int DEBATE_PRIORITY = 10;
    private static final int AUDIENCE_SPOTS = 4;

    private final GreenPartyPlugin plugin;
    private final Random random = new Random();

    private Phase phase = Phase.NONE;
    private String debatantA = null;
    private String debatantB = null;
    private String debateTitle = null;
    private final Map<UUID, String> playerVotes = new HashMap<>();

    /** Server tick at which the director should announce the next debate. */
    private long nextDebateTick;
    private boolean shuttingDown;

    // ─── Debate Definitions ───────────────────────────────────────────────────

    private record DebateTopic(String title, String[] dialogue) {}

    private static final DebateTopic[] DEBATE_TOPICS = {
        new DebateTopic(
            "MOTION 88c: Should All Blocks Be Renamed To Sound More Eco-Friendly?",
            new String[]{
                "§2[%A] §7I propose we rename cobblestone to 'Reclaimed Urban Grey' immediately!",
                "§a[%B] §7Absolutely NOT! Cobblestone is cobblestone. You can't just rename rocks, %A!",
                "§2[%A] §7I already have! I've submitted forms to the Block Naming Committee. They exist now.",
                "§a[%B] §7You invented a committee just to rename rocks??",
                "§2[%A] §7EVERYTHING has a committee! That's the whole point of governance, %B!",
                "§a[%B] §7...Fine. But 'Reclaimed Urban Grey' takes too long to say when building.",
            }
        ),
        new DebateTopic(
            "MOTION 91a: Should The Nether Be Banned On Environmental Grounds?",
            new String[]{
                "§c[%A] §7The Nether is a CLIMATE EMERGENCY waiting to happen. It must be banned!",
                "§6[%B] §7You can't BAN a dimension, %A. It doesn't work like that.",
                "§c[%A] §7I filed the paperwork. The Nether has been formally notified.",
                "§6[%B] §7You sent a letter... to the Nether.",
                "§c[%A] §7Via certified post. It returned slightly singed. I take this as acknowledgement.",
                "§6[%B] §7That's not how legal notices work!",
            }
        ),
        new DebateTopic(
            "MOTION 99b: Mandatory Tree Hugging — 3 Times Daily",
            new String[]{
                "§2[%A] §7Trees are sentient. The evidence is clear. The committee reviewed it for 11 hours.",
                "§a[%B] §7The 'evidence' was one player who said 'the oak looked at me funny', %A.",
                "§2[%A] §7That's anecdotal AND empirical! Both kinds of evidence!",
                "§a[%B] §7Those are the same thing—no, wait, they're OPPOSITE things!",
                "§2[%A] §7I've already scheduled Mandatory Tree Appreciation Mornings at 7, 10, and 2.",
                "§a[%B] §7...I actually don't hate this. Abstaining. But I'm not hugging the birch.",
            }
        ),
        new DebateTopic(
            "MOTION 103f: All Players Must Carry A Reusable Shopping Bag At All Times",
            new String[]{
                "§e[%A] §7I move that all players must carry a tote bag. For the environment.",
                "§d[%B] §7We've spent 47 emeralds on tote bags this quarter! We can't afford more!",
                "§e[%A] §7You can't put a price on sustainability, %B.",
                "§d[%B] §7I literally can. It's 47 emeralds. I have receipts. Many receipts.",
                "§e[%A] §7Those receipts should be in tote bags! For efficiency!",
                "§d[%B] §7I'm going to scream into a composter.",
            }
        ),
        new DebateTopic(
            "MOTION 107: Should Creepers Be Given Counselling Instead Of Being Fought?",
            new String[]{
                "§2[%A] §7Creepers are misunderstood creatures in crisis. They need §ahelp§7, not swords.",
                "§c[%B] §7They explode! They have exploded on me seven times, %A!",
                "§2[%A] §7That's a cry for help, %B. Have you considered that maybe YOU exploded at them first?",
                "§c[%B] §7I was STANDING THERE! They approached ME!",
                "§2[%A] §7Boundary violations can go both ways. The Creeper Welfare Sub-Committee will review.",
                "§c[%B] §7There is a Creeper Welfare Sub-Committee??",
            }
        ),
        new DebateTopic(
            "MOTION 112: Replacing All Cobblestone Roads With Compacted Compost Paths",
            new String[]{
                "§9[%A] §7Cobblestone roads are a scar on this dimension's natural beauty. Compost paths instead!",
                "§3[%B] §7Compost paths will... decompose, %A. That's the whole point of compost.",
                "§9[%A] §7They'll decompose sustainably! Into the earth! Full circle!",
                "§3[%B] §7So we'd be rebuilding roads constantly?",
                "§9[%A] §7That creates green jobs! It's a stimulus package AND environmental policy!",
                "§3[%B] §7I... actually that's not the worst idea you've had. I still vote no.",
            }
        ),
        new DebateTopic(
            "MOTION 117: All Torches Must Be Replaced With Bioluminescent Moss Lanterns",
            new String[]{
                "§2[%A] §7Coal-powered torches are contributing to the dimension's carbon load. Replace all with moss!",
                "§a[%B] §7Bioluminescent moss lanterns aren't a thing, %A.",
                "§2[%A] §7They will be once the Research Sub-Committee approves Willow's grant proposal.",
                "§a[%B] §7Willow's last proposal involved 'emotionally charging the emerald ore'.",
                "§2[%A] §7The science is EMERGING, %B! You can't put a timetable on innovation!",
                "§a[%B] §7You put a timetable on everything. It's on the notice board. Under 'mandatory schedules'.",
            }
        ),
    };

    /**
     * Returns the dialogue of every debate topic, for tests.
     *
     * @return one array of lines (with {@code %A} and {@code %B} placeholders) per topic
     */
    static List<String[]> dialogues() {
        List<String[]> all = new ArrayList<>();
        for (DebateTopic topic : DEBATE_TOPICS) {
            all.add(topic.dialogue().clone());
        }
        return all;
    }

    /**
     * Creates the manager. The first debate is due one interval after startup.
     *
     * @param plugin the plugin instance
     */
    public DebateManager(GreenPartyPlugin plugin) {
        this.plugin = plugin;
        this.nextDebateTick = plugin.getServer().getCurrentTick() + cycleTicks();
    }

    // ─── Config helpers ───────────────────────────────────────────────────────

    /** Returns the pre-debate announcement window in ticks (config: debates.announcement-offset-ticks, default 2400). */
    private int getAnnouncementOffsetTicks() {
        return Math.max(0, plugin.getConfig().getInt("debates.announcement-offset-ticks", ANNOUNCEMENT_OFFSET_TICKS));
    }

    private boolean isEnabled() {
        return plugin.getConfig().getBoolean("debates.enabled", true);
    }

    /** Ticks from the end of one debate to the announcement of the next. */
    private long cycleTicks() {
        int offset = getAnnouncementOffsetTicks();
        // Never produce a zero or negative delay if the config is odd
        int interval = Math.max(offset + 20, plugin.getConfig().getInt("debates.interval-ticks", DEBATE_INTERVAL_TICKS));
        return interval - offset;
    }

    // ─── Scheduling (driven by the routine director) ──────────────────────────

    /**
     * Called by the routine director once a second. Starts a debate when one is due, somebody
     * is in the dimension to watch it and no other performance is running.
     *
     * @param currentTick the current server tick
     * @param audience    whether at least one player is in the Verdant Utopia
     * @param stageFree   whether no other (non-duty) routine is running or queued
     * @return {@code true} if a debate was started by this call
     */
    public boolean directorPoll(long currentTick, boolean audience, boolean stageFree) {
        if (shuttingDown || phase != Phase.NONE || !isEnabled()) return false;
        if (currentTick < nextDebateTick) return false;
        if (!audience) {
            // Nobody is in the dimension: skip this debate entirely and try again next cycle.
            nextDebateTick = currentTick + cycleTicks();
            return false;
        }
        if (!stageFree) return false; // let the current performance finish first
        if (!begin(false)) {
            nextDebateTick = currentTick + RETRY_TICKS;
            return false;
        }
        return true;
    }

    /**
     * Manually triggers a debate — used by {@code /debate trigger} and {@code /debate start}.
     *
     * <p>Announces the debate with the configured countdown window (default 2 minutes), then
     * opens the vote. A running routine of lower priority is interrupted.</p>
     *
     * @return {@code false} if a debate or countdown is already in progress, debates are
     *         disabled, or fewer than two councillors are available
     */
    public boolean triggerNow() {
        if (phase != Phase.NONE || !isEnabled()) return false;
        return begin(true);
    }

    /**
     * Returns how long until the next automatic debate is announced.
     *
     * @return the wait in ticks; zero if one is due or running
     */
    public long getTicksUntilNextDebate() {
        if (phase != Phase.NONE) return 0;
        return Math.max(0, nextDebateTick - plugin.getServer().getCurrentTick());
    }

    // ─── The performance ──────────────────────────────────────────────────────

    /**
     * Picks a topic and two debaters, scripts the debate as a routine and hands it to the
     * routine engine.
     *
     * @param emergency {@code true} for the "EMERGENCY" announcement of a manual trigger
     * @return whether the routine started
     */
    private boolean begin(boolean emergency) {
        World world = plugin.getDimensionManager().getVerdantWorld();
        RoutineManager routines = plugin.getRoutineManager();
        if (world == null || routines == null) return false;

        List<String> names = new ArrayList<>();
        for (Entity councillor : plugin.getNpcManager().getLoadedCouncillors()) {
            names.add(routines.getNpcDisplayName(councillor));
        }
        if (names.size() < 2) {
            plugin.getLogger().info("[Debates] Fewer than two councillors are loaded — no debate this time.");
            return false;
        }
        Collections.shuffle(names, random);

        DebateTopic topic = DEBATE_TOPICS[random.nextInt(DEBATE_TOPICS.length)];
        String a = names.get(0);
        String b = names.get(1);
        List<String> audience = names.subList(2, names.size());
        int countdown = getAnnouncementOffsetTicks();
        long opensAt = plugin.getServer().getCurrentTick() + countdown;

        List<RoutineStep> steps = new ArrayList<>();
        steps.add(new ActionStep("announce the debate",
            driver -> broadcastDebateAnnouncement(driver.getWorld(), emergency), 0));

        // Everyone walks to the podiums during the countdown.
        steps.add(new MoveToStep(a, "debate_podium_a", MoveToStep.Speed.WALK));
        steps.add(new MoveToStep(b, "debate_podium_b", MoveToStep.Speed.WALK));
        for (int i = 0; i < audience.size(); i++) {
            steps.add(new MoveToStep(audience.get(i), "debate_audience_" + (i % AUDIENCE_SPOTS + 1),
                MoveToStep.Speed.WALK));
        }
        steps.add(new TurnFaceStep(a, b));
        steps.add(new TurnFaceStep(b, a));
        for (String watcher : audience) {
            steps.add(new TurnFaceStep(watcher, "spawn"));
        }

        steps.add(new HoldStep("the announced start of the debate",
            () -> plugin.getServer().getCurrentTick() >= opensAt));
        steps.add(new ActionStep("open the vote", driver -> openDebate(driver.getWorld()), 20));
        steps.add(new EmoteStep(a, EmoteStep.EmoteType.THINKING));

        String[] dialogue = topic.dialogue();
        for (int i = 0; i < dialogue.length; i++) {
            String line = dialogue[i];
            steps.add(new ActionStep("line " + (i + 1) + " of " + dialogue.length,
                driver -> speakLine(driver.getWorld(), line), LINE_PAUSE_TICKS));
            if (i == 1) {
                steps.add(new EmoteStep(b, EmoteStep.EmoteType.ANGRY));
            }
        }
        if (!audience.isEmpty()) {
            steps.add(new EmoteStep(audience.get(0), EmoteStep.EmoteType.GASP));
        }

        steps.add(new ActionStep("count the votes", driver -> conclude(driver.getWorld()), 40));
        for (int i = 0; i < Math.min(3, audience.size()); i++) {
            steps.add(new EmoteStep(audience.get(i), EmoteStep.EmoteType.APPLAUD));
        }

        int duration = countdown + 400 + dialogue.length * LINE_PAUSE_TICKS;
        Routine debate = Routine.scripted(ROUTINE_NAME, topic.title(), names, duration, DEBATE_PRIORITY,
            steps, false, completed -> onRoutineEnd());

        debatantA = a;
        debatantB = b;
        debateTitle = topic.title();
        playerVotes.clear();
        phase = Phase.COUNTDOWN;

        RoutineManager.StartResult result = routines.startScripted(debate);
        if (result != RoutineManager.StartResult.STARTED) {
            plugin.getLogger().info("[Debates] The debate could not start: " + result.reason() + ".");
            phase = Phase.NONE;
            debatantA = null;
            debatantB = null;
            debateTitle = null;
            return false;
        }
        return true;
    }

    /**
     * Broadcast the pre-debate announcement to all players in the world.
     * @param emergency true → "EMERGENCY" variant (used by /debate trigger)
     */
    private void broadcastDebateAnnouncement(World world, boolean emergency) {
        int waitMinutes = getAnnouncementOffsetTicks() / (20 * 60);

        String titleLine   = emergency ? "§c§lEMERGENCY COUNCIL DEBATE" : "§2§lCOUNCIL DEBATE";
        String headerLine  = emergency
            ? "§2§l║       EMERGENCY COUNCIL DEBATE SOON!       ║"
            : "§2§l║   COUNCIL DEBATE STARTING IN " + waitMinutes + " MINUTES!   ║";

        world.getPlayers().forEach(p -> {
            p.sendTitle(titleLine, "§e" + debateTitle.substring(0, Math.min(debateTitle.length(), 40)), 10, 60, 10);
            p.sendMessage("");
            p.sendMessage("§2§l╔═══════════════════════════════════════════╗");
            p.sendMessage(headerLine);
            p.sendMessage("§2§l╚═══════════════════════════════════════════╝");
            p.sendMessage("§e" + debateTitle);
            p.sendMessage("§a" + debatantA + " §7vs §c" + debatantB);
            p.sendMessage("§7The council is gathering at the spawn podiums. Voting opens when the debate begins:");
            p.sendMessage("§7use §a/debate vote <councillor_name>§7 to support a side!");
            p.sendMessage("§7Winner: §a+" + plugin.getConfig().getInt("debates.winner-reward", 20)
                + " Green Credits§7 | Loser: §c-" + plugin.getConfig().getInt("debates.loser-penalty", 5)
                + " Green Credits");
            p.sendMessage("");
        });
    }

    /** The countdown is over and everyone is in place: open the vote. */
    private void openDebate(World world) {
        if (phase != Phase.COUNTDOWN) return;
        phase = Phase.ACTIVE;
        playerVotes.clear();

        world.getPlayers().forEach(p -> {
            p.sendTitle("§2§lDEBATE BEGINS!", "§e" + debateTitle.substring(0, Math.min(debateTitle.length(), 40)), 10, 60, 10);
            p.sendMessage("§2§l===== THE DEBATE HAS BEGUN! =====");
            p.sendMessage("§a" + debatantA + " §7vs §c" + debatantB);
            p.sendMessage("§7Cast your vote now: §a/debate vote <councillor_name>");
            p.sendMessage("§2§l=================================");
        });
    }

    /** Speaks one line of the debate; the councillor whose line it is gestures. */
    private void speakLine(World world, String rawLine) {
        if (phase != Phase.ACTIVE) return;
        String line = rawLine.replace("%A", debatantA).replace("%B", debatantB);
        world.getPlayers().forEach(p -> p.sendMessage(line));

        RoutineManager routines = plugin.getRoutineManager();
        Entity speaker = routines.findNpc(isLineOfA(rawLine) ? debatantA : debatantB);
        if (speaker != null) routines.swingArm(speaker);
    }

    /**
     * Tells which debater speaks a line of dialogue: the one whose placeholder appears in the
     * square brackets at the start of the line.
     *
     * @param rawLine a dialogue line with {@code %A} and {@code %B} placeholders
     * @return {@code true} if it is the first debater's line
     */
    static boolean isLineOfA(String rawLine) {
        int a = rawLine.indexOf("[%A]");
        int b = rawLine.indexOf("[%B]");
        return a >= 0 && (b < 0 || a < b);
    }

    /** Counts the votes, announces the winner and pays out. */
    private void conclude(World world) {
        if (phase != Phase.ACTIVE) return;

        int votesA = 0;
        int votesB = 0;
        for (String vote : playerVotes.values()) {
            if (vote.equals("A")) votesA++;
            else if (vote.equals("B")) votesB++;
        }

        // Determine winner (random if tie)
        boolean aWins = votesA != votesB ? votesA > votesB : random.nextBoolean();
        final String winner = aWins ? debatantA : debatantB;
        final String loser = aWins ? debatantB : debatantA;
        final int winnerVotes = aWins ? votesA : votesB;
        final int loserVotes = aWins ? votesB : votesA;

        world.getPlayers().forEach(p -> {
            p.sendMessage("");
            p.sendMessage("§2§l===== DEBATE CONCLUDED! =====");
            p.sendMessage("§aWinner: §2§l" + winner + " §r§a(" + winnerVotes + " votes)");
            p.sendMessage("§cLoser: §7" + loser + " (" + loserVotes + " votes)");
            p.sendMessage("§7The council has noted the result. §8(It will be ignored in policy.)");
            p.sendMessage("§2§l=============================");
        });

        Entity winnerNpc = plugin.getRoutineManager().findNpc(winner);
        if (winnerNpc != null) {
            world.spawnParticle(Particle.HAPPY_VILLAGER, winnerNpc.getLocation().add(0, 1.5, 0), 30, 0.5, 0.6, 0.5, 0.02);
            world.spawnParticle(Particle.FIREWORK, winnerNpc.getLocation().add(0, 2.2, 0), 20, 0.3, 0.4, 0.3, 0.05);
        }

        // Reward/penalise voters
        int winnerReward = plugin.getConfig().getInt("debates.winner-reward", 20);
        int loserPenalty = plugin.getConfig().getInt("debates.loser-penalty", 5);
        for (Map.Entry<UUID, String> entry : playerVotes.entrySet()) {
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p == null) continue;
            boolean votedForWinner = entry.getValue().equals("A") == aWins;
            if (votedForWinner) {
                plugin.getGreenCreditManager().addCredits(p, winnerReward, "Debate: backed the winner");
                p.sendMessage("§a+" + winnerReward + " Green Credits! §7You backed the right councillor.");
            } else if (plugin.getGreenCreditManager().deductCredits(p, loserPenalty)) {
                p.sendMessage("§c-" + loserPenalty + " Green Credits. §7Backing the losing side has consequences.");
            } else {
                p.sendMessage("§7You backed the losing side, but you can't afford the fine. §8The council has noted your poverty.");
            }
        }

        finish();
    }

    /**
     * Called by the routine engine when the debate routine ends for any reason. If it ended
     * before the votes were counted (stopped by an admin, a councillor's chunk unloaded, a
     * reload), the debate is adjourned and nobody wins or loses anything.
     */
    private void onRoutineEnd() {
        if (phase == Phase.NONE) return; // concluded normally
        World world = plugin.getDimensionManager().getVerdantWorld();
        if (world != null && !shuttingDown) {
            world.getPlayers().forEach(p -> p.sendMessage(
                "§2[Council] §7The debate has been adjourned without a result. §8No credits change hands."));
        }
        finish();
    }

    private void finish() {
        phase = Phase.NONE;
        debatantA = null;
        debatantB = null;
        debateTitle = null;
        playerVotes.clear();
        nextDebateTick = plugin.getServer().getCurrentTick() + cycleTicks();
    }

    // ─── Player Vote Command ──────────────────────────────────────────────────

    /**
     * Handles {@code /debate vote <councillor>}.
     *
     * @param player the voter
     * @param args   the arguments as {@code ["debate", "vote", name...]}
     */
    public void handleVoteCommand(Player player, String[] args) {
        if (args.length < 3) {
            player.sendMessage("§cUsage: /debate vote <councillor_name>");
            return;
        }

        if (phase != Phase.ACTIVE) {
            if (phase == Phase.COUNTDOWN) {
                player.sendMessage("§7The debate hasn't started yet — voting opens when it begins. §8Stand by.");
            } else {
                player.sendMessage("§7There's no debate in progress. §8Check the announcement schedule.");
            }
            return;
        }

        String query = String.join(" ", Arrays.copyOfRange(args, 2, args.length)).toLowerCase();

        World world = plugin.getDimensionManager().getVerdantWorld();
        if (world == null || !world.equals(player.getWorld())) {
            player.sendMessage("§cYou must be in the Verdant Utopia to vote in debates!");
            return;
        }

        if (playerVotes.containsKey(player.getUniqueId())) {
            player.sendMessage("§7You've already voted in this debate. §8The council admires your decisiveness.");
            return;
        }

        String side;
        if (debatantA != null && debatantA.toLowerCase().contains(query)) {
            side = "A";
        } else if (debatantB != null && debatantB.toLowerCase().contains(query)) {
            side = "B";
        } else {
            player.sendMessage("§cCouncillor not found in current debate: §7" + query);
            player.sendMessage("§7Debating: §a" + debatantA + " §7vs §c" + debatantB);
            return;
        }

        playerVotes.put(player.getUniqueId(), side);
        String votedFor = side.equals("A") ? debatantA : debatantB;
        player.sendMessage("§aVote cast for §2" + votedFor + "§a!");
        player.sendMessage("§7The council notes your political alignment. §8For the record.");

        // Notify others
        world.getPlayers().stream()
            .filter(p -> !p.equals(player))
            .forEach(p -> p.sendMessage("§8[Debate] " + player.getName() + " has voted for " + votedFor + "!"));
    }

    // ─── State ────────────────────────────────────────────────────────────────

    /**
     * Returns whether a debate is being argued and votes can be cast.
     *
     * @return {@code true} while the vote is open
     */
    public boolean isDebateActive() { return phase == Phase.ACTIVE; }

    /**
     * Returns whether a debate has been announced and the councillors are gathering.
     *
     * @return {@code true} during the countdown before the vote opens
     */
    public boolean isPreDebateCountdown() { return phase == Phase.COUNTDOWN; }

    public String getDebatantA()   { return debatantA; }
    public String getDebatantB()   { return debatantB; }
    public String getDebateTitle() { return debateTitle; }

    /**
     * Stops debates for good; called on plugin disable. The routine engine ends the debate
     * routine itself when it shuts down.
     */
    public void cancelAll() {
        shuttingDown = true;
    }
}
