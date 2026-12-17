# Minecraft Plugins

A collection of high-quality Minecraft plugins for Paper 1.21.1 and other server implementations.

## 🌿 Green Party Dimension

**Description**: A Paper plugin that adds *The Verdant Utopia* — a custom dimension themed around the UK Green Party in an absurdly over-the-top fashion. Coal is banned. Composters are sacred. Six councillors will talk at you relentlessly.

**Features**:
- Custom dimension (flat, permanently green)
- 13 NPC councillors with dynamic AI schedules
- **Scripted routine system** — council sessions, debates, site inspections with full choreography
- Quest chains + eco-score tracking
- Environmental violations, recycling, motions, announcements
- Monthly leaderboards & cosmetics
- Custom structures (council chamber, tree farm, compost plant, recycling centre)
- **LocationRegistry** — 21+ named locations for routine placement

**Version**: 1.4.5  
**Compatibility**: Paper 1.21.1  
**Status**: Active development (Phase 5: Routine system complete)

[See plugin README](./GreenPartyDimension/README.md)

---

## Other Plugins

- **[CreeperConsent](./CreeperConsent/README.md)** — Creepers ask for permission before they explode
- **[Furniture](./Furniture/README.md)** — Custom furniture system
- **[Protestors](./Protestors/README.md)** — Protest-themed gameplay modules
- **[SpaceTravel](./SpaceTravel/README.md)** — Dimension travel system
- **[Transport](./Transport/README.md)** — Advanced transport mechanics
- **[Worldcraft](./Worldcraft/README.md)** — World building tools
- **Legacy** — Legacy plugin archive

---

## Building

### Build Individual Plugin

```bash
cd GreenPartyDimension
mvn clean package
```

Output: `target/GreenPartyDimension-*.jar`

### Build All Plugins

```bash
for dir in */; do
  if [ -f "$dir/pom.xml" ]; then
    mvn -f "$dir/pom.xml" clean verify
  fi
done
```

Builds need a Java 21 (or newer) JDK.

---

## GitHub Actions CI/CD

Every plugin has its own workflow in `.github/workflows/`, triggered by changes to that plugin's folder. Each one:
- Runs the unit tests and builds the JAR with a unique per-build version
- Uploads the JAR as a build artifact
- Deploys to production on pushes to `main` (pull requests build and test only; there is no testing server): old jars are removed and the new one is staged in `plugins/update/`, so it replaces the running plugin on the next server restart
- Plugins merge new config options into existing configs on start (your values are kept; the previous file is saved as `<file>.bak`)

---

## Installation

1. Download JAR from [Releases](https://github.com/XFourJeeves/Minecraft-Plugins/releases)
2. Copy to Paper server's `plugins/` directory
3. Restart server
4. Config files auto-generate on first run

---

## License

Each plugin is independently licensed. See individual plugin directories.

---

**"Please remember to reduce, reuse, recycle before your next server session."**  
— The Green Council
