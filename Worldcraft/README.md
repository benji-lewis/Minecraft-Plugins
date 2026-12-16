# Worldcraft

Worldcraft is a PaperMC plugin that brings every country flag into Minecraft. Players can generate handheld map flags and place flag poles that display the same textures, with all images generated at runtime so no PNG files are committed to the repo.

## Features

- `/worldcraft flag <country>` gives a map item rendered with the selected country flag.
- `/worldcraft flagpole <country>` places a flag pole where you stand and mounts the flag as a map item above it, facing you. Placement fires the normal block/hanging place events, so region protection plugins can deny it.
- `/worldcraft reload` reloads configuration and refreshes the country list.
- Countries can be given by name or two-letter ISO code; names ignore case, accents and punctuation.
- Each country uses a single shared map. The country-to-map mapping is stored in `plugins/Worldcraft/flag-maps.yml` so flags are redrawn after a server restart (flag maps handed out by versions without this file cannot be restored).
- Flag textures are generated at runtime using either downloaded assets, procedural generation, or a hybrid of both; no PNG assets are stored in the repository.

## Configuration

See `src/main/resources/config.yml` for defaults. Key options include:

- `modules.countries.countries-source-url`: URL for the country code list.
- `modules.countries.texture-mode`: `download`, `procedural`, or `hybrid` flag texture generation.
- `modules.countries.flag-texture-url-template`: URL template for flag PNGs (runtime download and cache).
- `modules.countries.cache-ttl-hours`: Cache duration for country list and flag images.
- `modules.countries.pole-*`: Materials and height for the flag pole structure. `pole-height` is clamped to 1-16, `pole-material` must be a block and `pole-mount-material` must be a solid block; invalid values fall back to the defaults with a console warning.

## Permissions

- `worldcraft.use` (default: true) - use `/worldcraft` and receive flag maps with `/worldcraft flag`.
- `worldcraft.flagpole` (default: op) - place flag poles with `/worldcraft flagpole` (this creates blocks for free).
- `worldcraft.reload` (default: op) - reload the configuration with `/worldcraft reload`.

## Player Documentation

Player documentation lives in `docs/MC-Docs/docs/plugins/worldcraft.md`.

## Building

```bash
mvn -f Worldcraft/pom.xml test
mvn -f Worldcraft/pom.xml package
```
