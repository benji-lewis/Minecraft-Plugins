# Protestors

`Protestors` is a single PaperMC monoplugin that combines the protest-themed modules from this repository.

## Modules

Each module can be turned on or off in `config.yml` under `modules.<name>.enabled`. Restart the server after editing the config.

| Module | What it does | Settings |
|--------|--------------|----------|
| `just-stop-oil` | Pouring a lava bucket may summon a protester beside you who chants at nearby players. Attack one and it runs away, then despawns. Protesters nobody attacks leave on their own. | `spawn-chance`, `despawn-ticks`, `max-lifetime-ticks`, `radius`, `prefix`, `messages` |
| `peta-volunteers` | Killing an animal may summon a volunteer who scolds nearby players. Right-clicking one earns another telling-off instead of a trade. Volunteers leave after a while. | `spawn-chance`, `despawn-ticks`, `radius` |
| `debt-collector` | Survival and adventure players below an experience level are chased by a named zombie until they level up, die or log out. | `mock-balance-threshold` |
| `asbestos-hazard` | Mining stone-like rock at or below a height may drop asbestos. Carrying it poisons you; the more you carry, the stronger the poison. | `max-y`, `drop-chance` |
| `kim-jong-un` | Sneak and right-click with a fire charge to blow up the block you are looking at. Uses up the fire charge and has a cooldown. | `fire-charge-launch-enabled`, `cooldown-seconds`, `power`, `range` |

Protesters, volunteers and debt collectors are never saved to disk, so none are left behind after a restart.

## Permissions

| Permission | Default | Description |
|------------|---------|-------------|
| `protestors.kimjongun.launch` | everyone | Launch a fire charge strike. Negate it for players who should not be able to blow things up. |

## Build

```bash
mvn -f Protestors/pom.xml clean package
```

## Test

```bash
mvn -f Protestors/pom.xml test
```
