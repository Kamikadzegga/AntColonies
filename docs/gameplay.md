# Gameplay guide

How to start a colony, and what every part of it does. Two more pages cover the rest of the mod:

- [Species and genetics](species-and-genetics.md): the 60 species, research, the Genetic Laboratory, hybrids and traits.
- [World and gear](world-and-gear.md): giant anthills, home nests, Chitin gear, Guard Ants and building blocks.

The numbers on these pages are the defaults. A server can change most of them in the [config](#configuration).

## Contents

- [Getting started](#getting-started)
- [How a colony works](#how-a-colony-works)
- [Food](#food)
- [Climate](#climate)
- [Chambers and machines](#chambers-and-machines)
- [Upgrades](#upgrades)
- [The Formicarium screen](#the-formicarium-screen)
- [Job site settings](#job-site-settings)
- [Upright nests](#upright-nests)
- [Moving a colony](#moving-a-colony)
- [Starting from a Queen alone](#starting-from-a-queen-alone)
- [Redstone and comparators](#redstone-and-comparators)
- [Nether and End Foraging Sites](#nether-and-end-foraging-sites)
- [Colony Connectors](#colony-connectors)
- [Liquid Ants and the Droplet Centrifuge](#liquid-ants-and-the-droplet-centrifuge)
- [Configuration](#configuration)

## Getting started

1. Craft **Tweezers** and a few **Test Tubes**.
2. Find a wild **Ant Nest** or wild ants, and right-click the nest or an ant with the Tweezers. They live in plains,
   forests, taigas, mountains, snowy biomes, deserts and jungles.
   - **Look for the nest's ant.** A nest is easy to miss, but one worker walks around every wild nest while you are
     near.
   - **Your first catch from each kind of nest is always a Queen**: one from the first Stone Ant nest you try, one
     from the first Wood Ant nest, and so on. After that a nest of that kind gives a Queen only now and then (5%).
   - **A nest you took ants from needs ten minutes** until its ants are back. Tweezers on it show the time left, and
     so does Jade.
   - **Tubes.** Workers go into a tube of the same ants if you carry one with room, anything else into an empty tube
     from your inventory.
3. Place a **Formicarium**. Put the **Queen Test Tube** in (right-click, or the Queen slot) and add **Ant Food**. A Queen
   alone lays her first eggs once the food bar is full (10 Ant Food).
4. Open the **Info** tab. If the climate is wrong, put the block it shows under the Formicarium.
5. Add chambers as the colony grows: a **Nest Chamber** for more ants, a **Foraging Site** to put workers to work and a
   **Storage** for what they find.

The **Ant Identification Book** has how-to-play pages (with a species tree) and a page for every species, with a search
box. Every species found in the wild is known from the start, and its page says where to find it: its biomes and its
nest. Species made in the laboratory or crossed in a Queen Chamber show once you meet them. JEI and EMI show every
recipe.

## How a colony works

A **Formicarium** is a colony, and it works on its own: with a Queen and food she lays eggs and raises ants.
**Chambers** add to it. Put one against the Formicarium, or against a chamber that already belongs to the colony, on
any side (above and below too), and it joins. No shape is required. A colony takes up to 32 chambers.

- **One closed case.** Where the colony's blocks touch, the glass between them goes, so the whole build is one case
  with one frame around it.
- **Coloured glass.** Use any dye on the Formicarium, a chamber or a decorative block to colour its glass; each block
  keeps its own colour, also in another colony. A Water Bucket washes it clear. A broken block's item keeps the colour,
  and a block item crafted with a dye takes it.
  A click always colours: dyes for a Dye Ant evolution or a Queen Chamber go into the feed or material slot of its screen.
- **Wooden frames.** Use any vanilla planks except pale oak (1.20.1 has none) on the same blocks to give their frame that wood; oak planks bring back
  the plain oak frame. The item keeps the wood, and a block item crafted with a plank takes it.
- **Soil.** The earth inside the blocks follows the colony's species.
- **Two colonies side by side.** A chamber stays in the colony it joined first, while that Formicarium stands and the
  chamber still touches its build (also while the Formicarium's chunk is unloaded). A free chamber that touches both goes
  to the Formicarium it is fewer steps from; one exactly as far from both joins neither, and its screen says so. To move
  a chamber to the other colony, break it and place it again.
- **Ants are numbers.** A colony is counted on the server: eggs, larvae, workers, food and health. The ants you see
  behind the glass are a picture of those numbers. No ant mobs are spawned for a colony, so big colonies are cheap to
  run.
- **Unloaded colonies stand still.** When the Formicarium loads again, the colony catches up on at most 5 minutes (more
  with Simulation Upgrades).

### Stages

A colony grows through four stages. Each one unlocks more finds and changes the Formicarium's look.

| Stage | Needs |
|---|---|
| 2 | 100 adults |
| 3 | 1,000 adults |
| 4 | 5,000 adults, and either a species above the basic tier (such as a mineral species) or a Queen whose traits average level 5 |

A colony that can't grow any bigger (too few Nest Chambers, or a Queen who lays too slowly) still earns its next stage
while it stays at its limit. The closer it is, the sooner: 5% short takes about 10 minutes, a fifth short about three
hours, half short most of a day. A basic species earns stage 4 the same way, sooner with a better Queen. A stage earned
like this stays while the colony keeps its size and its Queen: taken out to the Genetic Laboratory and put back, she
keeps it, but any other Queen starts without it. Point at the stage bar to see how long is left.

A Breeding Upgrade in the Formicarium makes its Queen grow into a bigger stage, and the colony earn a stage, faster:
25% at tier I up to twice as fast at tier IV. Taken out, both go back to normal speed and keep what they had made.

### Work

Every second, the colony keeps 5% of its adults at home and hands the rest out to its job sites. Each site takes what
it asks for, up to its capacity.

```
finds = base x species x (ants on that job)^0.85 x bonus^0.6 x health
```

- **More ants find more, but each one a little less.** The ants are counted over all sites of a kind, so many small
  sites find no more than one big one.
- **Bonuses are softened.** `bonus` is genetics x mutations x upgrades, so stacked bonuses help less and less.
- **Rare finds come one at a time.** Diamonds, netherite scrap, shells and the like are not multiplied by the Gathering
  trait.
- **Finds go to the colony's Storage.** While it is full, a site keeps up to 9 stacks itself and sends them on when
  there is room.
- **Biomes play no part.** Where a colony stands never changes what it finds.

## Food

Food keeps a colony working. The Formicarium's screen shows how much is left.

| Food left | What happens |
|---|---|
| 10 minutes or more | Work, egg laying and growth at full speed |
| Less than 10 minutes | The colony slows down evenly, to 60% when the food is almost gone, and says "Food running low" |
| None | Starving: everything drops to 20%, and after 3 minutes ants die, the brood first |

The jobs that bring food in never slow below 80%, so a colony that can feed itself always recovers.

**What ants eat.** Ant Food and Royal Jelly feed best (200 and 400). Beyond those a colony eats most things that grow
or are cooked:

| Food | Worth |
|---|---|
| Seeds | 4 |
| Crops: wheat 15, beetroot 20, carrots and potatoes 25, pumpkin 60, a whole melon 225; sugar cane, cactus 10; cocoa beans, nether wart 15 | as listed |
| Mushrooms, fungi, melon slices | 25 |
| Berries 30 to 40, apples 50, chorus fruit 30 | as listed |
| Sugar 20, cookies 40, honey bottles 150 | as listed |
| Raw fish and eggs 30, raw meat 40, rotten flesh 30, spider eyes 25 | as listed |
| Cooked fish 50, baked potatoes 50, cooked meat 65 | as listed |
| Stews and soups 70, bread 80, pumpkin pie 90 | as listed |

**Other mods' food works too.** Anything a mod puts in the common tags for crops, seeds, fruit, vegetables, berries,
meat, fish, bread, soup, pie, cookies or candy is eaten at its kind's worth: another mod's tomato or cabbage is a
crop (20), its cooked meat is worth 65. Golden carrots, golden apples and cake are not food: a Queen is fed those
for other things.

Where food comes from:

- **The food slot** of the Formicarium: by hand, by right-clicking the Formicarium with food, or by hopper or pipe.
  Food waits in the slot while the food bar is full.
- **The colony's Storage.** Food items there are eaten when there is room for them. Royal Jelly is kept.
- **Farmer Ants** at Harvesting Sites and **hunters** at Hunting Grounds.
- **Another colony**, through a [Colony Connector](#colony-connectors).

More workers find more but also eat more, so a big colony needs a big food supply.

## Climate

Each species likes one climate. In the wrong one a colony loses health (less with a good Environmental Resistance
trait). A block under the Formicarium gives it a climate, whatever the biome. The Info tab shows which blocks work.

| Climate | Blocks under the Formicarium |
|---|---|
| Cold | Snow block, powder snow, any ice |
| Hot | Any sand, sandstone or terracotta |
| Temperate | Grass block, podzol, mycelium, any dirt, mud or moss block |
| Underground | Stone, granite, diorite, andesite, tuff, deepslate, cobblestone, calcite, dripstone |
| Nether | Netherrack, magma, soul sand and soil, nylium, blackstone, basalt |
| End | End stone, end stone bricks |

A Formicarium standing in the Nether always has the nether climate, and one in the End the end climate.

## Chambers and machines

Chambers join a colony. Job sites that only some species use are left alone by the others.

| Chamber | What it does |
|---|---|
| Formicarium | The colony itself: the Queen, the food and the colony screen. On its own it houses 60 adults and lays eggs at half speed. |
| Nest Chamber | Eggs at full speed, faster larvae, and room for 3,000 adults and 1,500 larvae. More chambers lay faster, each a little less. |
| Foraging Site | Workers find the species' items. Takes species upgrades. |
| Harvesting Site | Farmer species grow food and harvest mushrooms, seeds and berries. Its nine slots hold the harvest while the Storage is full. |
| Hunting Ground | Hunter species hunt mobs. Each catch gives the mob's own drops and 10 food; the food still comes when the Storage is full. Behind the glass the hunters fight a small mob of the kind they hunt; no real mob is spawned. Its nine slots hold the loot while the Storage is full. From stage 3 Bullet Ants also bring phantom membranes and Rabbit Ants, rarely, a rabbit's foot. Inferno Ants hunting blazes bring blaze rods, the only way ants find them. |
| Liquid Chamber | [Liquid Ants](#liquid-ants-and-the-droplet-centrifuge) give droplets of their fluid. |
| Storage | Holds the finds in 18 slots and adds 25,000 food room. Hoppers can empty it. A Storage holding more than 128 items can't be broken: take them out first. |
| Queen Chamber | Raises daughter Queens. With a Genetic Sample it can raise [hybrids](species-and-genetics.md#hybrids). |
| Nether Foraging Site, End Foraging Site | Send ants on [expeditions](#nether-and-end-foraging-sites) to the other dimension. |
| Colony Connector | [Links](#colony-connectors) nearby colonies so they share food and items. |

**Decorative blocks** join a colony as chambers do and pass the join on to the blocks beyond them, flat or upright,
and the colony's ants walk through them. They do nothing else: no slots, no screen, no numbers. A colony takes up to 64
of them on top of its 32 chambers.

| Decorative block | What is in it |
|---|---|
| Tunnel Gallery | Plain tunnels |
| Fungus Garden | Moss and small mushrooms |
| Seed Larder | Heaps of seeds |
| Crystal Grotto | Amethyst crystals |

Machines stand on their own and need no colony.

| Machine | What it does |
|---|---|
| Genetic Laboratory | Research, species mutation and all work on a Queen's genes. Runs on FE (stores 1,000,000) from any side. See [Species and genetics](species-and-genetics.md#the-genetic-laboratory). |
| Generator | Burns furnace fuel into 40 FE a tick (stores 100,000) and gives it to the blocks next to it. Any mod's FE cables work too. |
| Droplet Centrifuge | Turns [droplets](#liquid-ants-and-the-droplet-centrifuge) into fluid, for FE. |
| Colony Upgrade Station | Makes species upgrades from an Upgrade Base and the species' signature material. |

Hoppers and any mod's pipes and cables work with these blocks from any side: see
[Compatibility](compatibility.md#pipes-cables-and-tanks). A slot takes only what its block uses.

## Upgrades

There are eleven colony upgrades, each in tiers I to IV. Every upgrade's tooltip says in numbers what it does and where
it goes, and JEI and EMI list them all. Upgrades of one kind in the same block add up their tiers.

| Upgrade | Effect |
|---|---|
| Speed | Faster work in chambers, the laboratory and the Droplet Centrifuge, faster larvae |
| Food Efficiency | Less food eaten |
| Population | More ants housed, or more working in one chamber. In the Formicarium each tier houses 1,000 more adults. |
| Breeding | Faster egg laying and Queen rearing. In the Formicarium also faster Queen growth and earned stages, up to twice as fast at tier IV. |
| Storage | Each tier adds 18 slots, one more stack per slot and 25,000 food room to a Storage |
| Automation | A Storage pushes its finds into the containers around it, the one below first. A redstone signal pauses it. |
| Simulation | More offline catch-up (Formicarium) |
| Evolution | Better evolution chances (Formicarium); in the Genetic Laboratory, each tier takes 15% off a species mutation's FE and time (at most 60%) |
| Genetic | Cheaper laboratory work, more mutations in Queen Chambers |
| Hunting | Stronger hunters at a Hunting Ground |
| Range | A Colony Connector reaches 50%, 100% or 200% further at tiers I to III; tier IV reaches any distance in its dimension |

Tier II takes Hardened Chitin, tier III Infernal Chitin, and tier IV a tier III upgrade with four Void Chitin and two
netherite ingots (a pack can change these through the `antcolonies:upgrade_materials/tier_4` tag). See [where chitin comes from](world-and-gear.md#chitin). A Storage Upgrade can't be taken out while
the Storage holds more than would fit without it.

**Species upgrades** are made in the Colony Upgrade Station and go into a Foraging Site. Processing upgrades, for
example, turn raw finds into their processed form.

## The Formicarium screen

| Tab | What it shows |
|---|---|
| Overview | The Queen, the colony's stage and how far it is to the next (point at the bar for what the next stage needs), health, food, the special food its eggs need, and any problems. "Laying limit" means more eggs, not more room, would grow the colony. |
| Colony | Cards for the Queen, eggs, larvae, workers and the ants at work. Click one for details. |
| Jobs | Every job site: its ants, priority, on or off, mode, and how fast it works |
| Production | What the ants brought in over the last 30 minutes, as items per minute, and what the Storage holds |
| Genetics | The Queen's traits and mutations, each with what it does |
| Network | The colonies linked by Colony Connectors and the food moving between them |
| Statistics | Charts of the last half hour: adults, brood, food, eggs and finds |
| Info | The species: its climate, diet, finds and evolutions |

A Formicarium renamed in an anvil keeps its name: it is the screen's title, and it stays on the item when broken.

The button at the top left switches between **Visual Mode** (eggs, larvae and adults with their rates a minute, room
bars and short status labels) and **Detailed Mode** (a scrolling list of every number, with every problem written out in
full). The choice is remembered.

## Job site settings

Foraging Sites, Harvesting Sites, Hunting Grounds and the Nether and End Foraging Sites each have three settings, in
their own screen and on the Formicarium's Jobs tab:

- **Priority** (Low, Normal, High). Higher priority sites get their workers first. Within one priority, food jobs come
  before foraging.
- **On / Off.** A site turned off takes no ants; they work elsewhere.
- **Mode** (ordinary Foraging Sites only):

| Mode | Effect |
|---|---|
| Balanced | Every find at its usual share |
| Mineral Gathering | Ores, raw metals, ingots, nuggets, gems, dusts and stone are picked three times as often, everything else a quarter as often |
| Organic Gathering | The other way round: seeds, plants, mushrooms, bones, shells and the like |

The species decides what can be found at all; the mode only shifts the shares. When a species has nothing of the kind
a site looks for, the site says "Nothing to focus" and gathers as if Balanced.

## Upright nests

A colony built upward becomes one tall nest behind glass.

A colony is flat or upright as a whole. A block is *stacked* when another block of the colony (a decorative one too) is
right above or below it. With more stacked blocks than flat ones, the colony stands upright. With more flat ones, it is glass cases. With as
many of each, it stays as it was.

In an upright colony:

- Every block is a slab of nest between two glasses: one at the front (the side that faced you when you placed it) and
  one at the back.
- Each block shows its own chamber: the Queen's chamber, shelves with the Storage's items, a Harvesting Site's fungus
  garden, a portal, Liquid Ants hanging over their pool.
- Tunnels join the blocks beside, above and below, and the ants walk through them. Blocks in a wall must face the same
  way or the opposite way for their tunnels to meet.
- The nest is drawn in the earth of the species' climate, and the Formicarium's nest grows with the colony's stage.

## Moving a colony

Take the colony out in Test Tubes, break the Formicarium, and put the tubes into a new one.

- An empty tube in the **Queen slot** takes the Queen out.
- Empty tubes in the **feed slot** fill with workers, up to 1,000 a tube.
- The Colony tab's **Take out** buttons do the same with the tubes in your inventory.

**Ants still inside a Formicarium when it is broken are lost**, and so are its eggs, larvae and food.

## Starting from a Queen alone

A Queen put into a **completely empty** Formicarium, with no workers, eggs or larvae, founds her colony the way real
ant Queens do:

1. She waits for food. Feed the Formicarium until its food bar is full (2,000 food, which is ten Ant Food). Until
   then she lays nothing and eats nothing.
2. She lays her first eggs, and the brood grows as usual.
3. When her first 10 workers are grown, the colony is founded and runs like any other.

Adding workers, eggs or larvae at any point ends the founding, and the colony runs normally at once. So a Queen put in
together with a tube of workers never needs the full food bar. The Overview tab shows the founding steps.

## Redstone and comparators

- A redstone signal **pauses** a Foraging Site, a Harvesting Site, a Colony Connector, a Droplet Centrifuge or a
  Generator. A paused site's ants go to the colony's other sites, and a paused Generator keeps its fuel.
- Comparators read:

| Block | Signal |
|---|---|
| Formicarium | How full its food is |
| Foraging Site, Harvesting Site | Its workers, out of the most it takes |
| Storage, Queen Chamber | How full the slots are, like a chest |
| Generator, Genetic Laboratory | Stored FE |
| Droplet Centrifuge | How full its tank is |

## Nether and End Foraging Sites

Two chambers with a little portal each. The colony's ants go through on expeditions and bring back that dimension's
finds.

| | Nether Foraging Site | End Foraging Site |
|---|---|---|
| Ants that go | Warped, Fire, Inferno, Soul, Netherite, Wither and Crimson Ants | Chorus, Ender and Dragon Ants |
| Common finds | Quartz, glowstone dust, nether wart, blackstone, soul sand and soil, basalt, magma cream, fungi | End stone, chorus fruit, obsidian |
| From stage 2 | Blaze powder, shroomlights, gold | Purpur, ender pearls, rarely chorus flowers |
| From stage 3 | Rarely gilded blackstone, ghast tears, the three froglights and Infernal Chitin | End rods; rarely shulker shells and Void Chitin |
| Only some species | Ancient debris (Netherite, Wither), wither roses (Wither, Soul) | Dragon's breath (Dragon) |
| Made from | A Foraging Site, 4 obsidian, 2 Infernal Chitin, 2 Nether Trail Pheromones | A Foraging Site, 4 end stone bricks, 2 Void Chitin, an eye of ender, an End Trail Pheromone |

- Nothing really travels and the other dimension is never loaded, and the site uses no power.
- **The pace follows the species' tier:** basic ants bring three tenths of what a tier 4 species brings. A species'
  own find (ancient debris, dragon's breath) comes as often as it does at home. Blaze rods are not found here: only
  Inferno Ants hunting blazes bring them.
- The portal glows while ants are out. Other species leave the site alone, and its screen names the ants it needs.
- **Trail pheromones** are found by a colony **living in** the Nether or the End: its ordinary Foraging Sites turn
  one up now and then (2% of their finds). So take a colony there, let it forage for a while, and bring the pheromones
  home.
- **Without moving a colony:** the ants that go on an expedition also find its pheromone at home, very rarely: about
  one in an hour or two from a full Foraging Site. So a colony of Fire Ants in the Overworld finds its own way to the
  Nether in time.

## Colony Connectors

A Colony Connector is a chamber that links its colony to other colonies nearby. It is made from 4 Infernal Chitin, a
Nether Trail Pheromone, 2 blaze rods, a magma block and a Test Tube.

Connectors trade only with connectors of the **same owner or the same team**, and only they can change its settings
(anyone can open and read it). A connector belongs to whoever places it. One placed by a machine or a command has no
owner and trades with none until a player presses Claim on its screen. One from an older world trades with any connector
within the plain 30 blocks (Range Upgrades don't count) until a player claims it.

Two connectors link when they are on the same **channel** (one of 16 colours, picked in the screen), in the same
dimension, at most 30 blocks apart on x and on z (height doesn't matter), and both loaded. A link works when either
connector reaches the other, and the screen shows a connector's reach. Its two upgrade slots take **Range Upgrades**,
which add up, and one of tier IV makes it reach any distance. Nothing is force-loaded: a
colony in an unloaded chunk shows as offline. Connectors use no power.

Every connector has its own settings. Changing one changes nothing on another.

| Setting | What it does |
|---|---|
| Name | What its colony is called on the network |
| Food: Send | Gives away the food its colony has above what it **keeps** |
| Food: Receive | Takes food until its colony's food bar reaches its own **Fill to** level |
| Items: Send | Moves items out of its colony's Storage: only those named in its 9 filter slots, or all but those |
| Items: Receive | Takes the items sent on the channel into its colony's Storage |
| Package | How much food, and how many items, leave at a time |
| Speed | How often a package leaves: every second, or as seldom as once a minute |
| Order | Who gets a package: every receiver its own, one receiver at a time in turns, or the hungriest first |

- **Each receiver fills to its own level.** Three receivers on one channel set to 30%, 55% and 90% each stop at theirs.
- **Food items go to the food slot.** Food sent as items lands in the food slot of colonies that receive food, only as
  much as fills them to their level, and never in their Storage.
- **The filter only names items.** Click a slot with an item to name it: the item stays in your hand. Scroll over a
  named item to keep a stock of it in the Storage.
- **The screen says why nothing moves:** no receiver on the channel, nothing to spare, receivers full, no Storage.
- **Hold a connector** to see sparks run from each sender to the colonies it sends to.

Food and items are moved, never made, and nothing is taken that the other side has no room for. A redstone signal
pauses a connector.

The **Visual / Detail** button switches the screen between bars and exact numbers. The Formicarium's Network tab
draws the network by the colonies' names, with an arrow to whoever receives.

## Liquid Ants and the Droplet Centrifuge

Liquid Ants carry a crop full of fluid, like honeypot ants. They do one job: at a **Liquid Chamber** they give
**droplets** of their fluid. They work at no other site. Of the other species only
[Cow Ants](species-and-genetics.md#ants-for-fun) work at a Liquid Chamber, where they give milk.

| Species | Comes from | Fed | One droplet in a Centrifuge |
|---|---|---|---|
| Water Ant | Honeypot Ant | Water Bucket | 100 mB of water, 400 FE, 2 seconds |
| Lava Ant | Honeypot Ant, in the Nether | Lava Bucket | 50 mB of lava, 2,000 FE, 5 seconds |

- **Getting them.** Honeypot Ants are the hybrid of Blossom and Farmer Ants. Feed their Formicarium the bucket at
  stage 2 with 300 adults. Each bucket is one attempt, the 24th always works, and the empty bucket comes back.
- **Droplets come like any other work**: more ants make more, and Speed and Population Upgrades help. A full Liquid
  Chamber of 256 Water Ants with no upgrades gives about 35 droplets a minute (3.5 buckets of water); of Lava Ants
  about 3.5.
- **They must be fed.** Liquid Ants eat more than Common Ants (Water 1.3 times, Lava 1.8 times) and bring in almost no
  food.

The **Droplet Centrifuge** spins droplets into fluid. Its two upgrade slots take Speed Upgrades: each tier adds one
step a tick, so Speed II makes it three times as fast, and a droplet still takes the same FE. Put droplets in by hand, hopper or pipe and give it FE on any
side; a Generator next to it will do. It holds 50,000 FE and 8,000 mB.

- **Getting the fluid out:** use a bucket on it, put a tank next to it, or connect a fluid pipe on any side. It also
  pushes up to a bucket a tick into whatever next to it takes fluid.
- **Nothing is lost.** Without FE, or with no room in the tank, it waits and says so.

Other mods add more Liquid Ants for their own fluids: see [Compatibility](compatibility.md#liquid-ants).

## Configuration

In game: **Mods → Ant Colonies → Config**. Every option explains itself when you point at it.

- **Client Settings** (`config/antcolonies/client.toml`): how ants are drawn (3D or 2D, how many, how far), particles,
  sounds, and the Formicarium screen's mode. Drawing surface ants in 2D is far cheaper with many colonies in view.
- **Synced Settings** (`config/antcolonies/server.toml`): the rules of the game. They can be changed in single-player
  and are sent to the players of a server.

The [modpack guide](modpack-guide.md#server-config) lists the server options.
