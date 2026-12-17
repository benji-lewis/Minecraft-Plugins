# 🌿 Green Party Dimension — The Verdant Utopia

> *"A plugin so green it makes the Amazon jealous. Probably."*
> 
> *Certified 100% renewable (it's not, it runs on Java)*

A Paper 1.21.1 plugin that adds **The Verdant Utopia** — a custom dimension themed around the UK Green Party in an absurdly over-the-top fashion. Coal is banned. Composters are sacred. Thirteen councillors will talk at you relentlessly. You will love it.

Compatible with **Geyser** for cross-platform (Java + Bedrock) play. Because the environment belongs to everyone.

---

## 📦 Installation

1. **Requirements:**
   - Paper 1.21.1 server (get it from [papermc.io](https://papermc.io))
   - Java 21+
   - Geyser (optional, for Bedrock players) — [geysermc.org](https://geysermc.org)

2. **Install the plugin:**
   ```
   cp GreenPartyDimension-<version>.jar plugins/GreenPartyDimension.jar
   ```

   Keep exactly one GreenPartyDimension jar in `plugins/` (CI deploys to the fixed name
   `GreenPartyDimension.jar`, staging updates in `plugins/update/` for the next restart; remove any older, differently named copy). On start the plugin merges new options into your existing `config.yml` and `routines.yml`, keeping your values and saving the previous file as `.bak`.

3. **Start/restart your server.**

4. **The Verdant Utopia** world will be auto-created. It takes about 5 seconds. The planning committee approved this.

5. **Geyser players** will be teleported using the same commands — no special config needed.

---

## 🎮 Commands

| Command | Description |
|---|---|
| `/greenparty` or `/gp` or `/greens` | Main command — shows help |
| `/greenparty teleport` | Teleport to The Verdant Utopia |
| `/greenparty leave` | Return to the overworld |
| `/greenparty info` | Dimension info |
| `/greenparty quest` | View your quests |
| `/greenparty quest assign` | Get up to 3 quests |
| `/greenparty quest list` | See all 7 available quests |
| `/greenparty manifesto` | Read the 15-point manifesto (required reading) |
| `/greenparty council` | Meet the Green Council NPCs |
| `/greenportal` | *(Admin)* Direct teleport |
| `/greenreset [player]` | *(Admin)* Reset quest progress |

---

## 🌍 The Verdant Utopia

A flat, overwhelmingly green dimension with:

- **Permanent midday sun** ☀️ (maximum solar energy)
- **Peaceful mode** — hostile mobs were politely asked to leave (Motion 47b)
- **No fall damage** — Health & Safety regulation 4.7b
- **No hunger** — Universal Basic Sustenance, policy 12
- **No fire spreading** — banned by council decree, Motion 22
- **Emerald ore** scattered throughout — symbolic prosperity
- **Zero coal** — banned, see §4 of the manifesto
- **Flowers, trees, and grass** everywhere — obviously

### 🏛️ The Green Council

Thirteen NPC councillors spawn around the world spawn (a few close by, the rest spread across the dimension). Right-click them to receive wisdom:

| Councillor | Role | Specialty |
|---|---|---|
| Councillor Wheatgrass | Chair | Composting rota, petitions |
| Recycling Evangelist Bramble | Material Reuse | Recycling everything |
| Elder Composting Sage Fern | Ancient Wisdom | Very old, knows about compost |
| Protest Coordinator Meadow | Direct Action | Placards, mostly |
| Policy Officer Sedge | Bureaucracy | 247-page policy documents |
| Fundraising Captain Sorrel | Finance | Tote bags, exclusively |

---

## 📋 Quests

Seven quests approved after **14 committee meetings**:

| Quest | Task | Reward |
|---|---|---|
| The Great Compost Crisis of Chunk 17 | Collect 64 dirt | 500 XP + compost gear |
| One Tree for Every Slogan | Plant 10 saplings | 750 XP + 64 saplings |
| Down With Fossil Fuels (The Coal Blocks) | Mine 16 coal ore | 600 XP + green wool |
| Wind Power or Bust | Place 5 note blocks | 400 XP + note blocks |
| Emergency Biodiversity Survey | Right-click 10 mobs | 1000 XP + emeralds |
| Phase 1 of the Green Infrastructure Plan | Place 9 green concrete | 800 XP + more green concrete |
| The Petition (We Need More Signatures) | Collect 32 paper | 300 XP + books |

Quests auto-assign when you enter the dimension. The council is very pleased by this system. They held 3 meetings about it.

---

## 🚪 The Green Portal

You can also build a portal to enter the dimension without commands:

1. **Build a frame** out of any leaf blocks, log blocks, moss blocks, or green wool (minimum 2×3 opening)
2. **Right-click the frame** with a **Composter** (or a water bucket, or bone meal)
3. Step through!

Right-click again to return.

> *"The portal design was approved after 8 meetings. The first 4 were about whether it should be made of oak or birch leaves."*

---

## 🔑 Permissions

| Permission | Default | Grants |
|---|---|---|
| `greenparty.use` | everyone | General features, `/routine` |
| `greenparty.teleport` | everyone | `/greenparty teleport`; also portals when `portal.require-permission: true` |
| `greenparty.leaderboard` | everyone | `/leaderboard` |
| `greenparty.cosmetics` | everyone | `/cosmetics` |
| `greenparty.structure` | everyone | `/structure list` and `info` |
| `greenparty.progress` | everyone | `/progress` |
| `greenparty.council` | nobody | Raising motions with `/motion start` |
| `greenparty.credits.give` | op | `/greencredit give` |
| `greenparty.violations.check` | op | `/violations <player>` |
| `greenparty.structure.rebuild` | op | `/structure rebuild`, `rebuild-all` |
| `greenparty.admin` | op | Everything above plus all admin sub-commands |

Conscripted players (`kidnap-targets`) cannot leave through `/greenparty leave` or through a Green Portal until an admin runs `/greenparty release <player>`.

---

## ⚙️ Configuration

Edit `plugins/GreenPartyDimension/config.yml` to customise:
- NPC councillor names and dialogue
- Quest objectives and rewards
- Messages (all appropriately preachy by default)
- Dimension settings
- `portal.enabled` / `portal.require-permission` — switch Green Portals off or restrict them to `greenparty.teleport`
- `debates.enabled`, `debates.interval-ticks`, `debates.announcement-offset-ticks`, `debates.winner-reward`, `debates.loser-penalty`
- `npc-schedule.enabled`, `npc-schedule.movement-speed` — the daily roster (see below)
- `leaderboard.top-count`, `leaderboard.sync-interval-ticks`, `quest-chains.chain-completion-bonus`, `heckler.cooldown-ms`

- `routines.auto-schedule.enabled`, `first-delay-ticks`, `min-gap-ticks`, `max-gap-ticks` — the routine director (see below); `routines.walk-speed`; `routines.keep-chunks-loaded`
- `structures.enabled`, `structures.auto-generate`, `structures.offsets.*` — whether and where the four structures are built; `structures.paths`, `structures.ambience`

`routines.yml` (scripted councillor routines) is copied to the plugin folder on first start and is never overwritten; NPC names in it must match the councillor names exactly (without colour codes). Delete the file (or copy the new routines across by hand) to pick up routines added in a newer version, then run `/routine reload`.

### What the councillors do: one engine

Everything a councillor does is decided by one system, the routine engine. At any moment a councillor is in exactly one of three things, and the engine's director switches between them:

| | What it is | Priority | Who starts it |
|---|---|---|---|
| **Duty** | Their ordinary day: stroll to the building their daily roster assigns (a new slot every 2000 ticks), stay there and greet or heckle players who come close | 0, never blocks anything | The director, for every councillor who is doing nothing else |
| **Performance** | A scripted routine from `routines.yml` | as written (bundled: 5 and 10) | The director at random, or `/routine trigger` |
| **Debate** | The player-voted debate: the council walks to the spawn podiums during the announced countdown, two councillors argue, players vote with `/debate vote` | 10 | The director every `debates.interval-ticks`, or `/debate start` |

A performance or debate takes the councillors it needs off duty; when it ends they are idle and the director puts them back on duty within a second. A debate that is due waits for a running performance to finish; `/debate start` interrupts a performance of lower priority. If a debate is stopped before the votes are counted (`/routine stop`, a reload), it is adjourned and no credits change hands. A debate needs at least two councillors in loaded chunks.

### Routines and the director

A routine is a scripted performance by a group of councillors: they walk somewhere, talk, gesture and walk back. The bundled ones are a council session, a tree farm inspection, a choreographed debate, a compost plant inspection and a recycling centre audit.

- **They start by themselves.** While at least one player is in the dimension, the director waits a random pause (`min-gap-ticks` to `max-gap-ticks`) and then picks one of the routines that can run: `weight` above zero, off its `cooldown_ticks`, its `conditions` met, every councillor present and not performing, and no player-voted debate announced or in progress. Higher `weight` means picked more often; the routine that just ran is less likely to be picked again straight away. `/routine auto off` (or `routines.auto-schedule.enabled: false`) switches this off.
- **Councillors walk properly.** MOVE_TO steps use a pathfinder: round walls, through doorways, up and down single steps, never through blocks. Several MOVE_TO steps in a row set everyone off at once and the script waits until they have arrived. If there is no walkable route (or the walk takes far too long) the councillor is placed at the destination so the performance still happens. Duty uses the same walking, and the roster's four zones are the four structures.
- **A stuck routine is stopped.** A routine that runs for three times its `duration_ticks` (at least five minutes) is ended and the councillors go back on duty.

| Command | Who | What it does |
|---------|-----|--------------|
| `/routine list` | everyone | All routines, whether each is ready, running or cooling down |
| `/routine info <name>` | everyone | A routine's settings and steps |
| `/routine status` | everyone | What is being performed, how many councillors are on duty, when the director picks next and when the next debate is due |
| `/routine trigger <name> [force]` | admin | Start a routine now; `force` ignores cooldown and conditions |
| `/routine stop <npc name\|all>` | admin | Stop a performance or debate (`all` also restarts everyone's duty) |
| `/routine auto <on\|off>` | admin | Switch the director until the next restart or reload |
| `/routine reload` | admin | Re-read `routines.yml` and the `routines` settings |
| `/npc info <npc name>` | everyone | Where a councillor is, what they are doing right now and their daily roster |
| `/location list`, `/location info <name>` | admin | The named spots routines can walk to |

### Structures

The four buildings are a council chamber (portico, benches, dais and public galleries), a compost processing plant (composter lines, fermentation tanks, a catwalk), a glasshouse tree farm (groves, nursery, potting bench) and a recycling centre (sorting bays, conveyor, baler, loading dock). Each entrance faces the spawn, a lamp-lit path leads to it from a signpost at the spawn (`structures.paths`), and each building has light ambient particles and sounds while a player is within 48 blocks (`structures.ambience`). A path only resurfaces free ground, so it can have gaps where a tree or something built stands in the way.

Every building is drawn from a blueprint that also declares the spots routines can walk to. Unit tests build each blueprint in memory and prove that every spot can be stood on and walked to from the entrance and back without doors, ladders or drops. Besides the established spots there are extra ones for your own routines, for example `chamber_gallery`, `compost_catwalk`, `tree_farm_potting_bench` and `recycling_loading_dock` (the header of `routines.yml` lists them all).

The four structures are built on the ground: the ground level is measured on the terrain around the footprint, ignoring trees, plants and any earlier copy of the building. Their floors are level with the outside (or one step up) and every spot a routine uses is checked on startup; the log says for each structure whether councillors can walk from its entrance to its spots.

A structure built by an older version keeps working with its old spots, but does not get the new design, the extra spots, its path or its ambience until it is rebuilt. If a structure is floating, sunk or still has a previous design, the log names it and the fix: `/structure rebuild <name>` (or `/structure rebuild-all`). A rebuild happens immediately, removes the old copy and anything players stored in it, and updates the routine locations.

---

## 🤝 Geyser Compatibility

This plugin works with Geyser out of the box:

- All commands work identically for Bedrock players
- NPC interaction (right-click) works on both platforms
- Portal activation works on both platforms
- No Floodgate dependency required

Bedrock players can use `/greenparty teleport` from day one.

---

## 📜 The Manifesto (abbreviated)

1. Everything shall be green
2. Coal is banned
3. Emeralds are the currency of environmental virtue  
4. All meat blocks are "legacy protein"
5. Dirt is sacred — handle with reverence
6. TNT requires a 14-week environmental impact assessment
7. The Nether is banned on environmental grounds (too hot)
8. Say "reduce, reuse, recycle" before logging off

*Full 15-point manifesto available via `/greenparty manifesto`*

---

## 🐛 Known Issues / Notes

- The world uses a **flat custom generator** — terrain is intentionally flat and green (this is a feature, not a bug; the council voted on it)
- Quest-board progress is saved to `playerdata/quests.json`; quest chains, credits, achievements, violations, cosmetics and leaderboards have their own JSON files under the plugin folder. All of them are written atomically (temp file + rename), and a damaged file is reported in the log instead of stopping the plugin.
- Councillors and recycling bins are tagged persistently. Councillors left over from a previous server session are removed as their chunks load and a fresh set is spawned, so they no longer pile up across restarts; existing recycling bins are re-used and stacked duplicates are removed.
- Routines are performed once per routine (one councillor "drives" the script, the others take part).
- `npc-schedule.update-interval-ticks` is no longer used: the director looks at the roster once a second. The key can be deleted from an existing `config.yml`.
- Councillors have their villager AI switched off, so walking is done by the plugin: a pathfinder plans the route and the councillor is moved along it a little every tick. They do not open doors; the structures have open doorways.
- Existing servers keep their saved `routines.yml`, which lacks the two newer routines and still has a harmless no-op CONDITIONAL in `heated_debate` (reported in the log on load).
- The daily roster follows elapsed world time (a new slot every 2000 ticks), because the dimension's time of day is frozen at noon.
- Cosmetic armour only occupies empty armour slots and is removed again by `/cosmetics unequip`; your own armour is never replaced. Equipped chat titles are shown as a prefix in chat.
- Seasonal bonus days multiply all Green Credit awards.
- The periodic Green Council broadcast fires every 5 minutes in the dimension. This is also intentional.
- Coal drops are automatically replaced with green dye. The council considers this justice.

---

## 🛠️ Building & Testing

Requires JDK 21+ and Maven.

```
mvn -f GreenPartyDimension/pom.xml clean verify
```

This runs the JUnit 5 unit tests and produces `target/GreenPartyDimension-<version>.jar`. CI (`.github/workflows/greenpartydimension.yml`) runs the tests on every pull request and on pushes to `main`/`develop`, stamps a unique version (`1.4.<run number>`), publishes the jar as an artifact and deploys it over SFTP (`main` only, to `production`; there is no testing server).

---

## 📁 File Structure

```
plugins/
  GreenPartyDimension/
    config.yml          ← Configuration
the_verdant_utopia/     ← The world folder (auto-created)
```

---

*This plugin was created in the spirit of absurdist political comedy. It is not affiliated with the actual UK Green Party, though we imagine they'd approve of the composting mechanics.*

*"Please remember to reduce, reuse, recycle before your next server session."*  
*— The Green Council*
