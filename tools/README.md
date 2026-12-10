# Tools

Single-file Java programs that generate the mod's resources. Run them from the project root with JDK 25. Each one
overwrites its output, so change the program, not the files it writes.

| Program | Writes | Run |
|---|---|---|
| `DataGen.java` | Every JSON file in `common/src/generated/resources`: species, evolutions, recipes, loot, tags, world generation, advancements, models and `en_us.json` | `java tools/DataGen.java` |
| `TexGen.java` | Every texture in `common/src/generated/resources`: blocks, items, ant skins, armor, particles and GUI sprites | `java tools/TexGen.java` |
| `BrandGen.java` | The mod icon and logo, and the banner and social preview in `docs/images` | `java tools/BrandGen.java` |

All art is pixel art painted in code, so it can be changed, rescaled or recoloured and generated again at any time.

## Adding a fluid for Liquid Ants

One row in each of two places, with the same name. Then run `DataGen` and `TexGen`.

| Where | What the row holds | What it writes |
|---|---|---|
| `DataGen.java`, `LIQUIDS` | The ant's name, the mod and fluid id, the fluid's English name, what it evolves from and is fed, its colours, rate and Centrifuge recipe | The species, evolution, feed tag, recipes, item model and names, and the list of kinds the mod reads when it starts (`antcolonies.liquid_kinds.json`) |
| `TexGen.java`, `LIQUIDS` | The droplet's colour and finish (clear, glass, thick, oil, slime or molten) | `item/<name>_droplet.png` |

- **A liquid several mods add** is one row with `.or(mod, fluid, bucket)` for each further mod. The ants make the fluid
  of the first mod in the row that is installed. A mod named there needs a name in `MOD_NAMES`.
- The droplet item is registered, and its data files load, only when one of those mods is installed and its fluid
  exists.
- Another mod can offer a fluid from its own constructor with `LiquidKinds.offer(LiquidKind.of(name, modId, fluidId))`.

## Adding genetic research

A species is made in the Genetic Laboratory, and not by feeding, when it has a research entry. In `DataGen.java`:

1. `research()`: a row with the species, the material the scanner reads, the tier, the Evolution Catalysts a mutation
   takes, the research it waits for (or `null`) and its hint.
2. `LAB_AMOUNTS`: a row for each evolution into that species, with how many of its material one mutation takes.

A gene gets its research from its row in `mutations()`, and its tier and hint from `GENE_RESEARCH`. DataGen stops when
a catalyst mutation has no row there.

## Adding a hunter of another mod's mobs

One `moddedHunter(...)` call in `moddedHunters()`: the species, its targets, the mod, and what it is made from (the
hunter, the fed drop, the world or `null`). It writes the species, its evolution and research, and load conditions on
the mod, the fed drop and every target. DataGen stops when a target is not of that mod, when a built-in species hunts
another mod's mob, or, if `gametest/tools/runners/guard-fights/guard-mobs-atm11.tsv` is there, when a target is not a
mob of that list or is a boss. Add the id and mod to `ModdedHunterGameTests` and `species_data_loads`.

## The nest behind the glass

What is carved into a block of an upright colony is worked out in the game by
`client/src/main/java/com/antcolonies/client/nest/NestLayout.java`. Each chamber is drawn there by hand as rows of
text (`TEMPLATES`), and the tunnels are dug by rule. `TexGen` compiles that class to paint the blocks' nest pictures
(`block/<block>_front.png`), so the pictures always match the game. Run `TexGen` again after changing a template.

A new kind of colony block needs:

1. a row in `NestLayout.Kind` and in `TEMPLATES`;
2. the same row in TexGen's `NEST_BLOCKS`;
3. its features drawn in `NestRenderer.drawFeatures`;
4. a `colonyPart` call in `DataGen.java`, which writes its upright model.

## 1.20.1 branch

`DataGen.java` ends with `Legacy1201`, which turns what the generators write into Minecraft 1.20.1 / Forge 47 formats and folders (it moves or deletes the 26.x files). Run `TexGen` first, then `DataGen`: it moves the armor textures from `entity/equipment` to `models/armor`.
