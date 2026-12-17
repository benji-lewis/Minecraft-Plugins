# CreeperConsent Plugin Instructions

- Keep Bukkit-free state in `ConsentTracker` so it stays unit testable; event handling belongs in `ConsentListener`.
- Track entities and players by `UUID`, never by instance.
- Identify the prompt by its `ConsentPrompt` holder, never by inventory size or title.
- Any change that freezes a creeper (`setAI(false)`) must tag it in its persistent data so it can be thawed after a restart.
- Keep tuning values and messages in `config.yml`; update `README.md` and `plugin.yml` when player-facing behaviour changes.
- Use Paper APIs only, with Adventure components for text.
- Run `mvn -f CreeperConsent/pom.xml clean verify` before finishing.
