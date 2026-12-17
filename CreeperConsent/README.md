# CreeperConsent

A Paper plugin that makes creepers ask for permission before they explode.

## How it works

1. A creeper is about to explode.
2. The plugin holds the explosion back and opens a prompt for the responsible player: the player the
   creeper is targeting, or failing that the nearby player who last attacked it.
3. The player chooses:
   - **Sure, let's go** (lime wool): the creeper explodes straight away.
   - **Nah, not today** (red wool): the creeper vanishes in a puff of smoke.
   - **Close the prompt**: the creeper waits, frozen in place, for as long as it takes. Right-click it
     to bring the prompt back.

Creepers that nobody is responsible for (for example one set off by another mob) explode as normal.
If several creepers want the same player's attention, the prompts are shown one after another.

A waiting creeper is released, without exploding, when its player logs out or the plugin is disabled.

## Requirements

- Paper 1.21.1 or newer
- Java 21+

## Configuration

`plugins/CreeperConsent/config.yml`:

```yaml
# Enable or disable the plugin
enabled: true

# Hold creepers still while they wait for an answer.
# When false a waiting creeper keeps following its target but still cannot explode.
freeze-while-waiting: true

# Messages shown to the player. Colour codes use '&' (for example '&6Gold text').
messages:
  title: "A creeper has asked for permission to explode"
  accept: "Sure, let's go"
  deny: "Nah, not today"
```

Restart the server after changing the config.

## Permissions

| Permission | Default | Description |
|------------|---------|-------------|
| `creeperconsent.prompt` | everyone | Creepers ask this player before exploding. Negate it and creepers explode on that player as in vanilla. |

## Build and test

```bash
mvn -f CreeperConsent/pom.xml clean verify
```

The plugin JAR is written to `CreeperConsent/target/CreeperConsent-<version>.jar`.

## Code layout

```
src/main/java/uk/co/xfour/creeperconsent/
├── CreeperConsent.java    Plugin entry point and configuration
├── ConsentListener.java   Event handling: holding explosions, prompt clicks, cleanup
├── ConsentPrompt.java     The prompt inventory (also its own InventoryHolder)
├── ConsentTracker.java    Pure state: who is waiting on whom, approvals, last attackers
└── PromptAction.java      Button slots and the actions they map to
```

## Manual test checklist

Run these on a Paper test server in survival mode:

1. **Accept**: let a creeper walk up to you; the prompt opens instead of an explosion. Click the lime
   wool and the creeper explodes.
2. **Deny**: repeat and click the red wool; the creeper disappears and nothing explodes.
3. **Wait**: repeat and press Esc; the creeper stays frozen and never explodes. Right-click it and the
   prompt returns.
4. **Other players**: a second player standing nearby never sees the prompt.
5. **Log out while waiting**: the creeper thaws and behaves normally again.
6. **Disabled**: set `enabled: false`, restart, and creepers explode as in vanilla.

> The other Markdown files in this folder (`ARCHITECTURE.md`, `TESTING.md`, and so on) describe the
> original 1.0.0 implementation and have not been updated for 1.1.0.
