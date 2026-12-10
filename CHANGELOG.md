# Changelog

All notable changes to Ant Colonies are listed here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow [Semantic Versioning](https://semver.org).
Jars are named `antcolonies-<minecraft version>.<mod version>.jar`.

## [1.0.0] - 2026-12-10

Players need this version too: the screens and the server send each other new things.

### Added

- **Minecraft 1.20.1.** Ant Colonies now also runs on Minecraft 1.20.1 with Forge 47, from its own branch.
- **Wooden frames.** Use vanilla planks on a Formicarium, a chamber or a decorative block to give its frame that wood.
- **Dye Ant.** It brings all sixteen dyes and nothing else; feed a Blossom colony any dye.
- **Range Upgrades.** A Colony Connector takes two: tiers I to III reach 50%, 100% and 200% further, tier IV any distance in its dimension.
- **An equipment slot for Guard Ants.** The cart's slot takes one piece at a time: an Ant Cart, Ant Wings, an Ant Laser or Diamond Jaws.
- **Ant Wings.** A Guard Ant with wings fights from the air, flies beside you while you fly, and walks the rest of the time.
- **Ant Laser.** It fires a slow beam at any enemy and bites only one right beside it.
- **Diamond Jaws.** They make a Guard Ant's bite half as strong again.
- **Ten new hats for Guard Ants.** From a Wizard Hat to a Halo, all only for looks.
- **Wild species are known from the start.** The book and the Genetic Laboratory name every species found in the wild.
- **Where to find a species.** Its book page lists its biomes and its nest.
- **Search in the book.** Species are listed A to Z under a search box.
- **New book pages.** Species Tree, Liquid Ants and Home Nests.
- **What the next stage needs.** Point at the stage bar to see it.
- **Special food on the Overview.** It shows the items that give it and how much is stored.
- **Laying limit.** The Overview says when more eggs, not more room, would grow the colony.
- **Named Formicariums.** A Formicarium renamed in an anvil keeps its name.
- **Evolution Upgrades in the Genetic Laboratory.** Each tier makes species mutations 15% cheaper and faster.
- **Evolution Catalysts speed up species mutations.** One put in with the material halves the power and time.
- **Colonies earn their next stage over time.** A colony that can't grow any bigger still gets there, sooner the closer it is. Basic species reach stage 4 this way too.
- **Hunters of other mods' mobs.** Five new hunters, for the Twilight Forest, Aether II, the Undergarden, Ice and Fire and Living Things, bring those mods' mob drops.
- **Decorative blocks for the Formicarium.** Four themed blocks join a colony, flat or upright, and its ants walk through them; they do nothing else.
- **Dyed glass.** A dye colours the glass of a Formicarium, chamber or decorative block, and a Water Bucket washes it clear; a Water Bucket or dye never feeds by a click, only through the feed slot.

### Changed

- **Rare finds are five times as common.** Every species' rare finds at its Foraging Sites, from netherite scrap and echo shards to modded metals; twice as common for the early species (tiers 0 and 1). Wither Ants now find a Nether Star at weight 0.25, twenty-five times as often as before.
- **Less filler.** Cobblestone, cobbled deepslate, netherrack, end stone, dirt, sand, gravel, calcite, tuff, basalt, blackstone, soul sand, soul soil and sticks come a third as often among a species' finds. Harvests are unchanged; on expeditions a species' own treasure rises the same way.
- **Colony soil suits its ants.** The earth inside colony blocks matches where the colony's species lives, now in nine looks from badlands red to deep-dark slate.
- **A new main screen for the Formicarium.** Visual shows eggs, larvae and adults with their rates a minute and the problems as short labels; Detailed lists every number and every problem in full, and scrolls.
- **Colonies bring home far less chitin.** About a fifth of what they did, on expeditions too.
- **Richer anthill loot.** Chests hold a little more, and more of what ants gather: bones, seeds, hides, fungi and fruit.
- **Hunting gives less food.** A catch gives 10 food, so farming stays the main food job.
- **Colony Connectors trade only with their owner's and team's connectors.** One from an older world keeps trading with any until a player claims it on its screen.
- **A chamber stays in the colony it joined.** A nearer Formicarium never takes it; break it and place it again to move it.
- **Expeditions follow the species' tier.** Basic ants bring back less, and a species' own find comes as often as at home.
- **Blaze rods come only from Inferno Ants hunting blazes.**
- **Allthemodium, Vibranium and Unobtainium Ants bring about 9, 7 and 5 nuggets an hour from one site.**
- **Iron Ants find more, Gold Ants less.**
- **Ender, Abyssal and Mechanical Miner Ants each have their own finds.** Ender Ants bring shulker shells, Abyssal Ants are the prismarine ants, and Mechanical Miners no longer find osmium.
- **Osmium Ants come at stage 3.**
- **Phantom membranes and Bottles o' Enchanting are a little rarer.**
- **Processing upgrades add less when stacked.** Their tooltip gives what they really add.
- **Inferno and Trap-Jaw Ants take magma cream and kelp for their upgrades.**
- **Tier IV upgrades take a tier IV material.** Netherite ingots unless a pack changes the tag.
- **The Void Reinforcement takes a netherite upgrade template.**
- **Guard Ants bite back at whoever hurts them, as wolves do.** Your other Guard Ants nearby join in.
- **Staying Guard Ants fight back.** They take on whatever hurts them within 14 blocks of their place.
- **Feeding a Guard Ant has a one-second cooldown.**
- **Guard Ants need twice the experience to level up.**
- **At most 8 Guard Ants out at once.**
- **Guard Ants fight the creeper you hit.** Other creepers they still leave alone, and the same goes for ghasts.
- **Guard Ants survive explosions.** A blast does them a quarter of its damage and never kills a healthy one.
- **Tridents and spells send Guard Ants too.** They fight whom your trident hits, and hostile mobs your spells hit.
- **Guard Ants let go of enemies they can't reach.** After ten seconds without a bite they leave one be for a minute.
- **The Guard Ant's second slot is the Hat slot.** Hats and backpacks from older worlds carry over.
- **Breeding Upgrades in the Formicarium speed up its Queen's growth and earned stages.** Up to twice as fast at tier IV.
- **Wild Queens despawn like other wild ants.**
- **Spawners never make wild Queens.** Workers and soldiers from a spawner are as before.
- **Anthill brood takes about an hour to hatch.**
- **Clearer words on the screens.** Laying, work speed, special food, priorities and modes say what they mean.
- **The Genetic Laboratory's empty slots show what goes in.**
- **A Colony Connector shows its owner.**
- **Formicarium Population Upgrades house more.** Each tier houses 1,000 adults instead of 60.
- **A full Storage can't be broken.** Take its items out first when it holds more than 128.
- **Storage Automation pushes to every side.** The one below comes first, and a redstone signal pauses it.
- **Queens grow the traits their species uses.**
- **Site tiles have marks.** A site with a problem shows "!", a site turned off a dash.
- **The Network map is one picture.** Zoom it with the mouse wheel and drag it around; Fit shows it whole. The list scrolls.
- **Less lag with many colonies.** Finds are stored faster, flat colonies draw faster, and Storages send less to players.
- **Colony updates are spread out.** Formicariums take turns to update players, and a screen's pages go only to whoever has it open.
- **Colonies catching up after a long absence take turns.** Many loading at once no longer slow the server, and each still makes up all its time.
- **Lighter Colony Connector links.** Their sparks no longer crowd out the game's other particles in a big network.
- **Less memory churn near big colonies.** Colony blocks, Guard Ants and the colony screens do less work each frame.
- **Big flat colonies draw faster.** Their soil, tunnels, trails and surface are made once and kept; from 32 blocks away the trails have fewer bends.
- **Royal Jelly takes any honey bottle.** Other mods' honey bottles work too.
- **Status labels explain themselves.** Point at one to read the whole status.
- **More on the Overview hovers.** Health, food, eggs, larvae and workers show their exact numbers.
- **The Network list is easier to read.** Each colony takes two lines with its name in full.
- **Machines spin up and down smoothly.** The Genetic Laboratory and the Droplet Centrifuge no longer jump.
- **Ants move more naturally.** Legs ease into a walk, ants in flat Formicariums come and go by the tunnels, and site ants walk round what lies on the floor.
- **Ant patterns show on the whole body.** Stripes and bands used to show only on the edges.
- **New item and block icons.** Every item is redrawn in one style, and each colony block has its own 3D icon.
- **Older versions cannot join.** A player on an earlier version now gets a clear version mismatch message.
- **Site capacity options renamed.** They are named for sites, not chambers, and keep the values you set.
- **For modpacks.** New and renamed options are in the [modpack guide](docs/modpack-guide.md).

### Fixed

- **A new chamber shows its colony at once.** Its ants and the colony's soil appeared only after something else changed in it.
- **The book covers the new Guard Ant, connector and chamber features.** Equipment, Range Upgrades and the decorative blocks have their lines.
- **Hitting a wild ant calls its soldiers.** Only soldiers of its own species come.
- **Only the owner can free a Guard Ant's tube.**
- **Home nests work in the Nether and the End.**
- **Home nest ants stay in only when it rains on their nest.**
- **Home nest ants follow the mobGriefing rule.** Claim mods can stop them too.
- **Job site stores take nothing by hand.**
- **Hunters still feed the colony when the Storage is full.**
- **Food Efficiency saves at most 75%.**
- **The Production tab reads right after you have been away.**
- **The Queen Chamber says when its colony is too small.** It used to say "No workers".
- **"No workers" only shows when a site gets no ants.** Sites turned off or of no use to the species no longer raise it.
- **Ants still of the old species keep their work.** After a species change they farm and hunt as their own species.
- **Ants of the old species keep their own lifespan after a species change.**
- **Liquid Ants still of the old species keep making their liquid.**
- **Hunters lost in hunts show on the Died chart.**
- **Jade shows the worst problems first.**
- **Problems show while a Queen is founding.**
- **Cut text ends in "..." with the whole text on hover.** On the Guard Ant list, in the book, on site screens and in JEI and EMI.
- **The book says when a lone Queen starts laying.** Once her food bar is full.
- **The book keeps its page when you learn something new.**
- **The book gives the right End Foraging Site recipe.**
- **The food bar of a species from a removed mod reads right.**
- **Wither and Dragon advancements.** They say these ants are made in the Genetic Laboratory.
- **Tiny Catch counts a Queen too.**
- **Evolution and Hybrid Vigor come after the Genetic Laboratory in the advancements.**
- **Mutate makes the mutation the lab shows.** Without a click on its row it tried the Queen's first one, which may not be researched.
- **No gap at the sides of upright blocks.** You could see through the side of a stacked Formicarium or chamber.
- **No stray block on top of the Nether and End portals.**
- **A Guard Ant from an older version no longer starts a fight when it loads.** It used to go after whatever bit it before the save.
- **A Guard Ant waiting for its owner only defends itself.**
- **A called Guard Ant is never dropped in the air.** It comes once there is ground beside you, or the pheromone comes back.
- **A called Guard Ant lands beside you, not on the ground below a ledge.**
- **Guard Ants keep up after a long teleport.**
- **Guard Ants leave piglins, the Warden and bosses alone unless attacked.** Named, leashed and riding mobs too.
- **Guard Ants no longer attack something you hit long ago.**
- **Guard Ants heal by resting only in real peace.**
- **One death message for a Guard Ant.** It follows the death messages game rule.
- **A Guard Ant tube doesn't burn.**
- **A Guard Ant is as big as it looks.**
- **A Guard Ant stands still while its screen is open.**
- **Swapping the Queen no longer multiplies finds.** Ants of the old species work at their own species' pace.
- **A raided nest keeps its recovery time when moved.**
- **Alarmed anthill ants go back to their rooms.**
- **Machines don't set off anthills or wild nests.**
- **Turning wild ant spawning off works in new chunks too.**
- **A mob with a broken loot table can't crash the server through a hunt.**
- **Colonies at the edge of loaded ground no longer load chunks.**
- **Pipes follow the slot rules from every side.** A pipe no longer stops the Genetic Laboratory's work.
- **The Genetic Laboratory says when it lacks power.**
- **Pipes can take the empty bottles out of the Genetic Laboratory.**
- **A trait with no upgrade data can't be raised for free.**
- **Old Crystal Wood and Frost Emerald items fit their new species.**
- **Infernal and Void armor keep Fire Resistance up when a potion runs out.**
- **The Production tab keeps every item after a reload.**
- **Items in locked Storage slots count towards a full Storage.** Hoppers and pipes can still take them out.
- **A Queen with many mutations no longer disconnects players.**
- **Opening a screen in spectator mode no longer disconnects you.**
- **Nether anthills generate in dimensions whose floor is below zero.**
- **Jobs page buttons always change the site you click.** Another player loading the chunk could shift them.
- **The Foraging mode button shows on the Detailed Jobs page.**
- **The Genetic Laboratory and Colony Connector fit small windows.**
- **No overlapping text on the Production tab.**
- **The Stability page lists every mutation.**
- **The book's search shows the first match.**
- **The Larvae room line shows its number.**
- **The evolution texts name the attempt that always works.**
- **The JEI catalyst note names the Genetic Laboratory.**
- **The Nether and End portal panes are no longer squashed.**
- **No jump in the End portal's loop.**
- **Costumes and the Leafcutter's leaf are no longer cut off in tunnels.**
- **A dying Queen no longer sinks into the ground.**
- **Crystals no longer poke through Ant Plates.**
- **The sparkle shrinks away instead of popping.**
- **A Hunting Ground mob that can't be drawn no longer crashes the game.** It is left out instead.
- **Soldier ants take their fight stance.** They rear and work their jaws while they fight.
- **Flat Formicariums no longer gather extra ants while you are away.**
- **A long list of biomes no longer slows the species page.**
- **The Visual Jobs page shows every site.** It stopped at 64.
- **The Genetic Laboratory's helix no longer vanishes when you look up at it.**
- **JEI makes room for every input.** A pack's long cost lists no longer cover the text.
- **Visual distances above 64 blocks work.** Colony blocks used to stop drawing at 64.
- **Calling a Guard Ant no longer reopens the list you closed.**
- **Someone else's Colony Connector shows its buttons greyed out.** You can still read its settings.
- **A Droplet Centrifuge short of power no longer flickers.** It spins slowly and says so only when it stops.
- **Hoppers no longer empty the Upgrade Station.** It is closed to hoppers, as it always was to pipes.
- **Taking part of a Storage stack out updates its heap.**
- **A Storage holds one sword or other unstackable item per slot.**
- **A Storage removed by a machine drops whole stacks.** Far fewer item entities, nothing lost.
- **A Storage read by an AE2 storage bus or a drawer puller no longer loses items from an over-full slot.** Old saves with several unstackable items in a slot spread them into free slots.
- **Magma cubes give hunters magma cream.** Hunted sheep come in their biome's colours.
- **A huge food room setting no longer turns negative.**
- **A Queen back from the Genetic Laboratory keeps her colony's earned stage.** Any other Queen still starts without it.
- **Anthills leave other structures' protected blocks alone.**
- **No floating plant tops beside anthills.**
- **Wild nests stand on the ground under huge mushrooms.**
- **Just Dire Things' Paradox Machine can't copy ants.**
- **Ender IO's Soul Vial can't catch ants.** Not by hand and not from a dispenser.
- **A laser ant shoots an enemy just above it.** It used to neither shoot nor bite one hovering or on a ledge.
- **Winged Guard Ants swim at the surface after their first flight.**
- **A copy of a Guard Ant can't stand in for the real one.** One alive in another dimension at the same time is no companion.
- **Old Guard Ants learn their owner's name.** Even when the owner was away as they loaded.
- **Ants leave their anthill behind in another dimension.** A Guard Ant on Stay or Guard stays where it came out.
- **Other players can't take your Guard Ant with a thrown catcher.** Anything thrown by someone else passes it by; arrows still hit.
- **Catching and letting out Guard Ants can't pass the limit.** One over it goes into its tube in your pack.
- **Other mods see Guard Ants as pets.**
- **Guard Ant kills count as yours, as a tamed wolf's.** They drop experience and player-only loot while you are in the same dimension.
- **A home nest ant caught by another mod's item no longer doubles its crops.** It keeps them for when it is let out.
- **A Colony Connector placed by a machine or a command trades with none until a player claims it.**
- **An unclaimed connector from an older world reaches only the plain range.** Range Upgrades no longer stretch it.
- **Only a Colony Connector's owner and their team can change it.** Anyone can still open and read it.
- **Colony Connector names drop formatting codes.**
- **Other mods can't pull filter marks out of a Colony Connector.**
- **A connector sending to a full receiver no longer lags the server.**
- **Unloaded connectors follow a changed range setting.**
- **A chamber never counts for two colonies.** Not when its Formicarium's chunk is unloaded, and not in big decorative builds.

## [0.8.0] - 2026-11-26

Players need this version too: the Colony Connector has a new screen.

### Added

- **A fill level for every receiver.** Colonies that receive on the same channel each fill to their own level.
- **Package size and speed.** A sender sets how much it sends at a time and how often.
- **Order of receivers.** A sender serves every receiver at once, one at a time in turns, or the hungriest first.
- **Keep a stock of an item.** A sender can hold back an amount of each item it sends.
- **Send everything but a few items.** The filter can also name the items that stay.
- **Colony names.** Type a name in a connector and the Network tab shows it.
- **A reason when nothing is sent.** The connector's screen says why, such as a full receiver or an empty Storage.
- **Links you can see.** While you hold a Colony Connector, sparks run from each sender to its receivers.

### Changed

- **New Colony Connector screen.** Food and items side by side, with Visual and Detail views as in the Formicarium.
- **The filter no longer holds items.** Click a slot with an item to name it, and the item stays in your hand.
- **Filters from older worlds.** The items in them drop out once, and their slots stay set.
- **Food sent as items feeds the colony.** It goes to the receiver's food slot and never into its Storage.
- **Arrows on the Network tab.** They point from each sending colony to the colonies it sends to.
- **Harvesting Site has nine slots.** Its harvest waits there while the Storage is full, as on the other job sites.
- **For modpacks.** Largest package sizes replace the connector's limits per minute. See the [modpack
  guide](docs/modpack-guide.md).

### Fixed

- **Crash on an empty page.** Scrolling an empty Formicarium or Genetic Laboratory page crashed the game.
- **Guard Ant plates and costumes could be duplicated.**
- **Storage slots with more than a stack.** A click with a different item no longer picks up the whole pile.
- **Locked Storage slots take no items.**
- **Swapping in a Queen of another species.** The colony's older ants keep their species when you take them out.
- **Catch-up after time far away.** A colony that stayed loaded while you were far off catches up as well.
- **Several Simulation Upgrades.** Each one adds its own minutes of catch-up; a few small ones gave far too many.
- **Home nests replace lost ants.** An ant that left through a portal no longer leaves its nest short.
- **Home nest ants and plants.** They walk past a plant they cannot grow and no longer wait at it.
- **Raided wild nests recover on time.** Also while no player is near.
- **Calling a Guard Ant.** It leaves its boat or minecart, and no longer walks back through a portal you stand in.
- **A Guard Ant's name is kept.** Also when you press Escape after typing it.
- **Dome and cairn anthills have an open entrance.** In newly generated ones.
- **The great Queen guards her whole chamber.**
- **Queen Chamber gives back empty bottles.** Honey bottles used there leave them.
- **Identification Book in large packs.** It no longer slows the game.

## [0.7.0] - 2026-11-25

Players need this version too: it adds items.

### Added

- **Any ant can be your companion.** A Rally Pheromone wins over a wild ant of any species, and any colony gives one.
- **Orders.** Follow, stay or guard, and they go with you through portals and teleports.
- **Levels.** A Guard Ant learns from its kills, grows a little stronger and wears marks.
- **Ant Plates.** Armor for your ant in four tiers of chitin.
- **Costumes.** Eight hats and packs, only for looks.
- **Cart Ants.** An Ant Cart gives your ant nine slots.
- **A screen for every Guard Ant.** Its name, stats, gear and orders.
- **A list of your Guard Ants.** A Rally Pheromone used in the air shows where each one is and calls it to you.
- **Two secrets.**
- **Carpenter, Leafcutter and Weaver Ants.**
- **A timer for a new Queen.** The Formicarium shows how long she takes to grow into her colony's stage.
- **For modpacks.** Server settings for Guard Ants: how many a player may have out, levels and healing. See the
  [modpack guide](docs/modpack-guide.md).

### Changed

- **Guard Ants from older versions carry over.** Each one, in the world or in a tube, keeps its species and strength.
- **Right-click opens its screen.** Sneak and right-click gives the next order.
- **Only its owner can let a Guard Ant out of its tube.** Craft the tube with a name tag to pass it on.
- **Upgrade slots say what goes in.** Every empty upgrade slot lists its upgrades and what each does there.

## [0.6.0] - 2026-11-25

Players need this version too: it adds items, so a server cannot take it alone as it could 0.5.1.

### Added

- **Ten ants for fun.** Cow, Chicken, Sheep, Pig, Rabbit, Fisher, Baker, Bookworm, Party and Pirate Ants, each in a
  costume of its own.
- **Hunters fight mobs.** On a Hunting Ground the hunters fight a small mob of the kind they hunt, and the site keeps
  its loot in a store of its own.
- **Milk.** Cow Ants give Milk Droplets, which spin into milk in the Droplet Centrifuge.
- **Speed Upgrades in the Droplet Centrifuge.**
- **More food.** Colonies eat cooked food, seeds and most crops, those of other mods too.
- **More finds.** Phantom membranes and rabbit's feet from hunting, froglights from the Nether, birch and dark oak
  saplings, and now and then a trail pheromone far from its dimension.
- **More giant anthills.** Nine new looks in the Overworld, and Nether and End anthills by biome.
- **Anthills are furnished inside.** Pillars, stores, lamps and decoration in every room.
- **Anthill soil takes the colour of its ground.**
- **Trail pheromones in JEI and EMI.**
- **Support for All The Ores.** Nine alloy ants, from Bronze to Enderium.
- **Support for All the Mods 11.** 34 new species for the pack's gems and metals, a Silicon Ant, and 33 new Liquid
  Ants, fuels among them. One ant serves every mod that adds the same liquid.
- **Support for the mods of All the Mods 10.** 20 species for mods that have no build for this version of the game
  yet, so they have not been run.
- **Support for the Twilight Forest, Aether II, the Undergarden and Allthemodium.** Giant anthills stand in those
  worlds too.
- **For modpacks.** Costumes, hunting trophies and lists of fluids in species files, and `preferredItems` in the
  server config. `nestCooldownSeconds` is now `nestRecoverySeconds`. See the [modpack guide](docs/modpack-guide.md).

### Changed

- **Chitin blocks, Nest Door and Nest Trapdoor redrawn.**
- **Wild nests are a tenth rarer.**
- **A raided nest needs ten minutes.** It was one. Tweezers and Jade show the time left.
- **A first Queen from every kind of nest.** Your first catch from each kind of wild nest is always a Queen.
- **Ants suit their home.** An anthill holds the ants of its look, and crimson forests have Crimson Ants.
- **Rates by how hard a material is.** Ants for other mods' materials work at the pace of the material: rare ones
  slower than before, common ones faster.

### Fixed

- **Ants generated inside blocks in anthills.**
- **The Queen stays in her chamber.** In an upright Formicarium she no longer walks into a wall or over a shaft.
- **Loose pixels behind Queens and soldiers.**

### Removed

- **Crystal Wood and Frost Emerald Ants.** Those in older worlds become Wood and Snow Ants.

## [0.5.1] - 2026-11-22

A server can take this version alone: players still on 0.5.0 can join it.

### Added

- **A nest's own ant.** One worker walks around every wild nest, so nests are easier to find.
- **Support for All the Mods 11.** Wild nests and ants in the biomes of Terralith and Regions Unexplored and in the
  Twilight Forest, Aether II, the Undergarden and The Other, whose nests hold Allthemodium or Vibranium Ants.
- **Ants for the pack's ores.** 25 new species for the ores and gems of the pack's mods.
- **For modpacks.** `preferredItemMods` in the server config picks whose item ants bring.

### Changed

- **The first catch from a wild nest is always a Queen.**
- **Nests under trees and in caves.**
- **More allthemodium, vibranium and unobtainium.**

### Fixed

- **Expeditions on servers.** Players on a dedicated server saw the wrong ants as Nether- or End-adapted.
- **Climate blocks in big packs.** Blocks under a Formicarium keep their climate with world generation mods.
- **Tweezers and a tube you carry.** Caught workers go into a tube of the same ants without an empty Test Tube.

## [0.5.0] - 2026-11-22

### Added

- **End climate.** A new `end` climate: at home in the End, or anywhere on end stone.
- **For modpacks.** `breeding.lifespan` in a species file sets how long its adults live.
- **Support for All The Ores.** Ants for every ore it adds, seven of them new species.
- **Support for Allthemodium.** Allthemodium, Vibranium and Unobtainium Ants, made after the Netherite Ant.
- **Support for KubeGroovy.** The modpack guide's script examples, in Groovy too.

### Changed

- **Better ant animations.** In a colony built flat, the ants at a job site and on top of the Formicarium do that
  place's work at one walking pace, where they used to walk in circles.

### Fixed

- **Production page.** The Formicarium's Production page shows every item now: it scrolls with the mouse wheel and a
  scroll bar, as cards and as a table.

## [0.4.0] - 2026-11-20

### Added

- **A scanner in the Genetic Laboratory.** Put a material in the scanner slot of its Research page and press Scan. The
  right material reveals a species mutation or a gene for good; nothing is used up.
- **Genetic research.** 15 species mutations (12 more with other mods' metals) and 20 genes to discover, in three
  tiers. Research is saved per player and survives death and restarts.
- **Species Mutation in the Genetic Laboratory.** A researched mutation turns a Queen in her Test Tube into the new
  species: it always works and keeps her traits, mutations and lineage. Her colony keeps its ants when she moves back in.
- **Laboratory pages.** Research, Analysis, Mutation, Editing, Hybrids and Stability, named on tabs, each with its own
  slots. The laboratory lists only what you have discovered, and every tab explains its page step by step.
- **Mutation effects.** The laboratory, the Formicarium's Genetics page and a Queen's tooltip now say what each mutation
  does, such as "+25% hunting" for Iron Jaws. A flaw is listed in red with a minus.
- **Scroll bars.** The laboratory's lists, the Ant Identification Book and the Formicarium's Info page, Genetics page
  and Working Sites list have a scroll bar you can drag.
- **Stabilization.** Optional: lock a trait or protect a mutation with Royal Jelly, and it passes to daughters unchanged.
- **Ant Identification Book sections.** Species, Genetic Research, Ant Compatibility and Production fill in as you
  discover things; unknown entries show as question marks with a hint.
- **FTB Teams.** Optional: the players of a party share their research. Tested with FTB Teams 26.1.2.5.
- **FTB Library face icons.** Wild Ants and Guard Ants have a face icon (the ant head) where FTB mods show a mob's face.
- **For modpacks.** A `research` data registry, `lab_amount` on evolutions and a Species Mutation page in JEI and EMI.

### Changed

- **Mineral and endgame species are made in the laboratory.** Feeding a Formicarium no longer evolves a colony into
  them; it keeps the material and says so. `feedingMakesLabSpecies` in the server config brings feeding back.
- **Natural evolutions are unchanged.** Farmer, Fire, the hunters and the Liquid Ants still evolve by feeding, and Fire
  Ants still live in Nether anthills.
- **Existing worlds.** Colonies keep their species. The book fills in when you open a Formicarium or catch an ant.
- **The Queen Chamber explains its Genetic Sample.** Under its slots it names the hybrid and its chance, says when the
  Queens' traits are low for the cross, or says that the two species make no hybrid.
- **A hybrid's chance follows the two Queens' traits.** No trait level is required any more: weak Queens can cross, but
  with every trait at level 1 only a tenth of the listed chance is left. Each level the two Queens average above the
  cross's level adds 15% of it. `hybridWeakChance` and `hybridQualityBonus` in the server config set both numbers.
- **Both Queens' Mutation trait counts for a hybrid.** The chance was multiplied by the colony Queen's Mutation trait
  alone. It now takes the average of hers and the sample Queen's, so a strong Queen helps as much on either side.
- **Four Genetic Sample slots in the Queen Chamber.** It had one. Each new Queen uses up one sample, the left-most
  first, and hoppers can fill all four.

### Removed

- **The Genetic Analyzer.** A Queen's tooltip already showed what its report did, and now shows her lineage too.
  The Genetic Laboratory recipe takes a third Genetic Circuit in its place. Analyzers already in a world disappear.

### Fixed

- **Shift-click in the Queen Chamber.** A Genetic Sample or a Test Tube went into the material slots, where it did
  nothing. They now go to their own slots, and the material slots take only what the colony's species is raised with.
- **Shift-click in the Genetic Laboratory.** Reroll Serum landed among the materials, where Reroll could not find it,
  and any item at all went into the material, mutation and stabilizer slots. Each slot now takes only what its page uses.
- **Shift-click in the Formicarium.** Any item that is not food went into the feed slot and sat there. The slot now
  takes only ants, brood, empty Test Tubes, Evolution Catalysts and the colony's own materials.
- **Shift-click in the Upgrade Station.** A species upgrade could not be shift-clicked in to raise its tier, and any
  item went into the material slot. Both slots now take only what the station works with.
- **Shift-click in job sites and Storages.** Items no longer go into a job site's store, which is for its ants' finds.
  A Storage now also stores upgrades it has no slot for.
- **A log warning for every generated nest.** Each wild nest the world generated left a "Tried to load a block entity"
  warning in the server log. Nests now generate without it; nests already in a world are unchanged.

## [0.3.3] - 2026-11-20

### Fixed

- **Home nest ants searched the land one by one.** Every ant out of a home nest looked at each block around the nest
  every few seconds. The nest now looks once every five seconds for all its ants and skips ground with no crops.

## [0.3.2] - 2026-11-17

### Changed

- **Fewer code comments, no gameplay change.** Comments that only repeated a name were removed from the source.

## [0.3.1] - 2026-11-17

### Fixed

- **Config options with no name.** Twelve of the newer options had no name or description in the config screen; they have
  both now.

### Changed

- **A hunt target that can't be made is logged.** When a datapack names a mob that can't be created for its loot, the
  server log says so once, where before those hunts quietly gave nothing.
- **Code clean-up, no gameplay change.** Imports, named balance numbers, the colony step in named phases, and unused code
  removed.

## [0.3.0] - 2026-11-15

### Added

- **Upright nests.** A colony built upward becomes a vertical formicarium: once more of its blocks are stacked (one
  right over another) than stand flat, every block of it is a slab of nest between two glasses, front and back. With
  more flat blocks it is the glass cases it always was, and with as many of each it stays as it was.
- **Each block of an upright colony shows its own chamber**, carved into the earth of the species' climate: the Queen's chamber,
  shelves with the Storage's real items, a fungus garden, a portal, full Liquid Ants hanging over their pool.
- **Tunnels join the blocks.** Tunnels are dug to the colony's blocks beside, above and below, so a tower or a wall is one
  nest in one frame, the same from both sides. Ants walk from block to block: out to the sites and back with their finds.
- **An upright Formicarium's nest grows with the colony:** a brood chamber at first, a food store from stage 2, a bigger
  chamber for the Queen and a midden from stage 3, crystals at stage 4.

### Changed

- **More in the server config.** Generator and Genetic Laboratory energy storage, the Laboratory's input rate, Royal
  Guard reach and leash, how far a Larva Cluster counts ants, brood per cluster, ants per Tweezers pinch, Queen growth
  cap and traits per stage, and home nest ants and refill time. Every default is the old value.
- **The Terrarium is now called the Formicarium** (and Terrarium Glass is Formicarium Glass), the proper name for an ant
  nest behind glass. Searching "terrarium" still finds it in the creative tab, JEI and EMI. Worlds, configs and pack
  scripts are untouched: the ids (`antcolonies:terrarium`) and config keys stay as they were.
- **Colonies on the ground are one bed of soil.** The Formicarium and every chamber now share one ground height, with no
  step or trench where blocks join. Tunnels behind the outer glass are cut on the pixel grid and run on from block to
  block with ants walking them; worn trails on top lead from chamber to chamber. Storage items are drawn smaller.
- **Clearer Statistics page.** The chart buttons have a colour chip instead of a line under their names, and each chart
  shows its value now, how much it changed and its low and high, on a scale that fits the values. In/Out and the new
  Births chart (ants born and died a minute) show both lines and the net.
- **Working Sites at a glance.** In Visual mode every site is a tile with its own icon and a light: green working, red
  a problem, grey off. Hover a tile for everything about it, click it to open it in Detailed mode. Detailed rows are
  separate panels that say where each site is from the Formicarium ("1 W, 1 N") and number sites of one kind.
- **Droplets match their fluids.** Each droplet keeps the same shape but now has its fluid's own colour, so lava and
  liquid blaze, brine and hootch, and the dark oils are easy to tell apart. Hootch is see-through, like the fluid.

### Fixed

- **Every 3D ant moves on its own.** Ants drawn as models all took the pose of the last ant drawn, so their legs and
  jaws moved in step; now each walks, grooms and bites in its own time.
- **Taking ants out of a changing colony.** Taking workers out of a colony that was turning into a new species counted
  them all as the new species, which could leave the colony finding only its old species' items for hours.
- **A founding Queen fed with small foods starts her colony.** Food that comes 30 at a time stopped short of a full bar,
  so she waited for ever; the last item now tops the bar up.
- **Food is kept when a Storage is unloaded.** A Storage in an unloaded chunk shrank the colony's food room and the food
  over it was deleted; now it is kept and eaten down.
- **Coming back to a colony.** The catch-up after loading now knows the floor's climate, and runs over a few ticks
  instead of all at once, so a big colony with Simulation Upgrades no longer freezes the server.
- **Brood is safe from other species.** Ants of another species put into a Formicarium that holds only eggs or larvae
  used to wipe them; now they wait until the brood is gone.
- **Upgrade Station.** It could give a species upgrade without using anything up when an input was taken out while the
  screen was open (by another player or a hopper).
- **Ants caught from a home nest.** Catching them with Tweezers left the nest empty for good; now it raises new ones,
  and what the ant carried drops.
- **Shift-clicking.** Empty Test Tubes no longer go into the Queen slot (which took the Queen out), tubes go to the
  Genetic Laboratory's catalyst slot, and Upgrade Bases to the Upgrade Station's base slot.
- **Automation.** Hoppers and Storage Automation only put things the Formicarium's feed slot can use into it, so junk
  can't block it, and a full Storage gives a full comparator signal.
- **Jobs page buttons always act on the site in their row**, even if priorities just changed the order.
- **JEI and EMI show species with many finds.** Outputs past the last row used to spill over the text; JEI now cycles
  them in the last slot and EMI makes the entry taller.
- **Smaller fixes.** Production page tooltips for Liquid Ant colonies, the book and Info page no longer scroll past
  the end, the Network page forgets channels a colony left, and the contested-chamber mark goes as soon as it is over.
  Animations stay smooth on old worlds, the Formicarium's surface decor stays the same between sessions, a world's
  memory is freed after leaving it, and ants hatched from Larva Clusters chase intruders as far as other anthill ants.
- **The Queen walks in her Formicarium.** She used to slide to and fro with her legs still; now she walks a few steps
  with her legs stepping, rests (laying), and walks on, in flat and upright Formicariums alike.

## [0.2.0] - 2026-11-14

The Liquid Ants update, with the same content as 0.3.0 for Minecraft 26.3.

### Added

- **Liquid Ants:** a new kind of species that works only at the new **Liquid Chamber**, where its workers give droplets
  of a fluid. Water Ants and Lava Ants come from Honeypot Ants fed a bucket of water or lava (lava in the Nether); the
  bucket comes back.
- **Droplet Centrifuge:** a machine that spins droplets into the real fluid for FE (a Water Droplet gives 100 mB for
  400 FE, a Lava Droplet 50 mB for 2,000 FE). Take the fluid with a bucket, or put a tank, pipe or cauldron next to it.
  A droplet is never lost: without FE or with a full tank the run waits.
- **Liquid Ants for other mods' fluids**, each only while that mod and its fluid are in the game: 15 ants for
  MachinaOpus, Mekanism, Create, Industrial Foregoing, Ender IO, Thermal and Immersive Engineering, listed in
  docs/compatibility.md. Only MachinaOpus's two were run in the game, on the 26.3 version.
- Droplets and Liquid Ants show on the Terrarium's Production page, in two new JEI and EMI categories and in Jade.
- **For modpacks:** Centrifuge recipes are data (recipe type `antcolonies:centrifuging`), and a pack can add Liquid Ants
  for its own fluids. The modpack guide has examples with KubeJS scripts, tested with KubeJS 8.0.8.
- Config: `dropletRolls`, `liquidFoodChance`, `centrifugeEnergy`, `centrifugeTank`, `centrifugePushRate`,
  `centrifugeEnergyMultiplier`, `centrifugeTimeMultiplier`.

### Changed

- **The Terrarium's Production page remembers the last 30 minutes:** it counts what the ants really brought in and
  shows it as items per minute. An item stays listed for 30 minutes after it came in, even when hoppers or pipes empty
  the Storage.
- **The Generator is redrawn** in the white enamel look of the Genetic Laboratory, which the Droplet Centrifuge shares.
  It has a dark burn chamber with a plasma core, and power cells and conduits that light up while it runs. It works as
  before.
- **Colony Connectors are a mid-game (Nether) chamber:** the recipe now takes 4 Infernal Chitin, a Nether Trail
  Pheromone, 2 Blaze Rods, a Magma Block and a Test Tube. The Trail Network advancement now follows Scent of Sulphur.
- **Royal Guard Ants:** the soldiers guarding the great Queen in giant anthills have this name now and stand at their
  posts instead of roaming. They attack only a player who comes within 4 blocks of a post, strikes them or has raised
  the alarm, and follow no further than 10 blocks.
- **Living brood in anthills:** Ant Egg Clusters hatch into Larva Clusters, and those into 1 to 3 workers of the anthill
  (about 10 minutes a stage, config `broodClusterMinutes`). Clusters are no longer craftable: Silk Touch takes a live
  one, for a Terrarium of that species or as a decoration. Clusters in anthills generated before this version are
  decorations.

### Fixed

- A chamber's screen and the ants drawn on it forgot which colony the chamber belongs to about 20 seconds after it last
  changed.
- A special food (Mineral, Crystal or Nether Ant Food) in the Terrarium's food slot was eaten as a whole stack at once.
  It is now eaten only while the colony's special food store has room.
- Text cut short with "..." in the mod's screens now shows whole when you hover over it, everywhere. Some long lines
  wrap onto a second line instead.

## [0.1.0] - 2026-11-13

The first release for Minecraft 26.1.2, with the same content as 0.2.0 for Minecraft 26.3: the anthill update below,
and the colony update and everything before it (the 26.3 versions further down).

### Added

- **Grown anthills:** every new anthill's nest grows room by room: small, medium or large (6 to 17 rooms), with winding
  tunnels, loops, dead ends and side entrances beside the mound. Soldiers watch some of the tunnels.
- **Anthills by biome:** termite spires in savannas and banded ones in the badlands, a pebble crater in the desert, a
  thatched dome of needles in the taiga, a snow-capped mound in the cold, a mossy mound in the jungle, a mud mound in
  swamps, mycelium in mushroom fields and petals in cherry groves. Ant trails lead away from the mound, and each look
  carries on underground (packed ice, sandstone, termite clay, moss and glow lichen, mud bricks...).
- **The great Queen:** every anthill's Queen is now twice the size of any other, in a great chamber behind an
  antechamber of her royal guard, bigger and stronger soldiers.
- **New rooms:** the royal guard's antechamber, middens with suspicious gravel (or sand) to brush, and aphid farms.
- **Anthill alarm:** in a full Chitin set the ants still let you pass, but opening or breaking one of the anthill's
  chests, stepping into the Queen's chamber or striking one of its ants raises the alarm: for five minutes every ant of
  that anthill attacks you, workers too. Config `anthillAlarmSeconds`.
- A build for Minecraft 26.1.2 (NeoForge 26.1.2.122), with the same content as 0.2.0 for 26.3. Data packs for it use
  data pack format 101 and 26.1.2's loot table, advancement and world generation formats.
- The modpack guide's KubeJS examples are tested with KubeJS 8.0.8, with more examples (new recipes, changed ingredients,
  item tags) and a note that JEI must be on the server to show KubeJS-changed recipes.

### Changed

- Anthills are more common: about one per 20 x 20 chunks (was 32 x 32), the Nether's one per 18 x 18 (was 24) and the
  End's one per 20 x 20 (was 28). They now also appear in swamps, mushroom fields, cherry groves, snowy plains and groves.
- Anthills hold more ants: busier rooms, soldiers out on the mound, guards in treasure and chitin rooms.
- Anthills already in a world keep their old look and layout; only new ones grow.
- Terrariums draw faster: only the glass sides facing you are drawn, and their vertices are written in one go. With 100
  colonies in view the frame rate went from about 95 to about 140 in testing.

### Fixed

- The modpack guide's KubeJS example for removing biomes from a spawn tag did nothing on KubeJS 8; it now uses a tag file.
- Anthill ants no longer wander round their tunnels while no player is within 32 blocks, as on 26.3. On 26.1.2 they
  never stopped, which tripled the network traffic near anthills and cost the server time for nothing.

## 0.1.0 for Minecraft 26.3 - 2026-11-12

The colony update.

### Added

- **Founding:** a lone Queen in an empty Terrarium starts a colony on her own once you fill her food bar.
- **Queens grow:** after some time at each new colony stage, a Queen gains two trait levels (up to level 7).
- **Food matters:** colonies low on food slow down. The Terrarium has its own food slot.
- **Site modes and priorities:** focus a Foraging Site on mineral or organic finds; give sites a priority or turn them
  off.
- **Expeditions:** Nether and End Foraging Sites let Nether and End ants bring back that dimension's finds from home.
- **Colony Connectors:** link colonies up to 30 blocks apart to share food and items.
- **Anthills:** seven new layouts, an End anthill, and a Queen to catch in every one.
- **Building blocks:** 26 new blocks in five families (anthill, chitin, amber, fungal, royal) with stairs, slabs and
  walls.
- **Chitin gear tiers:** Hardened, Infernal and Void tools and armor, upgraded at a smithing table. The armor has jaws,
  spines and wings.
- **New colony screen:** eight tabs, with a Visual and a Detailed mode, including production, network and statistics.
- JEI and EMI expeditions category, Jade info for the new blocks, and 8 new advancements.

### Changed

- **Chitin comes only from ants:** wild ants drop it (Infernal Chitin in the Nether, Void Chitin in the End) and
  foraging colonies find it. It can no longer be crafted.
- New look for the Generator (a steel coal generator) and the Genetic Laboratory (white).
- Chitin Bricks redrawn.
- The colony screen is easier to read: no numbers over coloured bars, no text outside the window.

### Fixed

- Some anthills were missing the chest in their chitin storage room.

## 0.0.2 for Minecraft 26.3 - 2026-11-09

### Added

- Climate blocks take their variants: every terracotta colour (glazed too), every sand and sandstone, every ice, dirt,
  grass, mud and moss block, polished stones and cobblestone, polished and smooth basalt and polished blackstone. The
  Info page shows one icon per family that cycles through its variants, with how many there are in its tooltip.
- More Storage: a Storage starts with 18 slots and each Storage Upgrade tier adds 18 (Storage IV: 90, two Storage IV:
  162). The screen shows six rows and scrolls, and shift-clicking fills the whole Storage, rows off screen too.

### Changed

- Colony upgrade tooltips read like vanilla's: a heading per block ("In Storage:") with short values under it
  ("90 slots (+72)", "5 stacks per slot", "+100,000 food room"), no line long enough to wrap.
- A Storage Upgrade can't be taken out while the Storage holds more than would fit without it (stacks bigger than a
  slot would take, or items in rows that would close); its tooltip says why.
- The config option `storageSlotsPerUpgrade` is now `storageSlotsPerTier` (default 18).

### Fixed

- Genetic Laboratory: the cost card and the Upgrade tooltip showed the first trait's materials whatever trait was
  selected, so other traits seemed impossible to upgrade. They now show the selected trait's cost.

## 0.0.1 for Minecraft 26.3 - 2026-11-09

The first release, for Minecraft 26.3 and NeoForge 26.3.0.101 (Java 25).

### Added

**Colonies**

- Colonies simulated as numbers on the server: a Queen, eggs, larvae, workers, food and health, with limits on offline
  catch-up and diminishing returns per colony. The ants you see in a Terrarium are pictures of those numbers, so even a
  colony of thousands costs almost nothing.
- The Terrarium works on its own. Chambers join the colony when they touch the Terrarium or another of its chambers, on
  any side and in any shape (up to 32), and the whole build becomes one glass case: Nest Chambers (room and eggs),
  Foraging Sites (workers bring finds), Harvesting Sites (farmer species grow food), Hunting Grounds (hunter species kill
  mobs for their drops; no mob is ever spawned), Storage and Queen Chambers (raising and crossing Queens).
- Climate: each species likes temperate, cold, hot, underground or nether conditions, and a block under the Terrarium
  sets its climate (block tags `antcolonies:climate/*`).
- Colony stages 1 to 4: bigger colonies find rarer things.
- Colonies move in Test Tubes: an empty tube takes the Queen out, others fill with up to 1,000 ants each.
- Colonies feed themselves from their stores: food items in Storage and Foraging Sites are eaten whenever there is
  room for them (feeding comes first), worth what the feed slot gives. Royal Jelly is kept for raising Queens (item tag
  `antcolonies:kept_in_storage`); the `storageFeeding` option turns it off. The Colony page shows the food from Storage.
- Storage compacts: each Storage Upgrade tier adds slots, a stack per slot (tier II: three stacks in each slot) and
  25,000 food room. Hoppers, pipes and the ants use the bigger slots; the screen hands out a normal stack at a time.

**Species and progression**

- 46 species: 16 wild species with nests in their biomes (among them the Army Ant, a hunter, the Nether's Warped Ant and
  the End's Chorus Ant), mineral species that evolve from them, 11 hybrids from crossing Queens, and the boss-gated
  Wither Ant (Soul Ants fed a Nether Star) and Dragon Ant (Ender Ants fed the dragon's breath).
- 13 more species that load when MachinaOpus, Mekanism, Create, Thermal, Immersive Engineering or AE2 add their
  materials; the Molybdenum, Sulfur and Rubber Ants load only with MachinaOpus.
- Evolutions bound to a dimension (`"dimension"` in the evolution JSON): the Nether's line (Fire, Inferno, Soul,
  Netherite, Wither) evolves only in a Terrarium in the Nether, the End's (Ender, Dragon) only in the End.
- The Chitin ladder: Hardened Chitin (Blast Furnace), Infernal Chitin (ghast tear, blaze powder, nether wart) and Void
  Chitin (shulker shells, popped chorus, eye of ender).
- Ten colony upgrades (speed, food efficiency, simulation, storage, breeding, genetic, hunting, automation, population,
  evolution) in tiers I to IV: tier II takes Hardened Chitin, III Infernal Chitin, IV four Void Chitin and two netherite
  ingots. Species upgrades come from the Colony Upgrade Station.

**Genetics**

- Ten traits per Queen, inherited with variation, and 31 mutations including flaws.
- The FE-powered Genetic Laboratory raises, rerolls, mutates and purges traits and samples Queens; trait levels 8 and 9
  take Infernal and Void Chitin, level 10 a Nether Star. The Generator burns fuel to power it, or any mod's FE does.

**The world**

- Wild nests in their species' biomes, including the Nether's fungus forests and the End's outer islands. Tweezers and
  an empty Test Tube take ants from them; disturbed nests send soldiers.
- Giant anthills: rare mounds over tunnels dug deep into the ground, with loot, defenders and a Queen to catch.
- Nether anthills: the same nest dug into the Nether's floor, in soul soil and blackstone, home to Fire Ants (Warped
  Ants in the fungus forests), with the Nether's loot.
- Home nests: a wild nest picked up with Silk Touch and placed becomes home to three ants, like bees in a beehive. In
  daylight they tend crops and saplings within 10 blocks, harvest ripe crops, replant them and carry the harvest into
  the nest, where hoppers and pipes take it out. Options `nestCropGrowth` and `nestHarvest`.

**Gear and companions**

- Chitin tools, armor and shield, iron tier, in overlapping scales. The helmet is an ant's head with antennae that
  stand out in 3D when worn; the full set makes wild ants ignore you and lets you dig 20% faster. The Chitin Shield is
  raised in 0.15 s, lasts 450 uses and is mended with Chitin Plates.
- Guard Ants: a hunter colony gives up 50 of its ants for a tamed Guard Ant that follows you and fights for you, as
  strong as the colony's genetics.

**Interface and integration**

- The Terrarium's Info page (finds, hunts, climate, evolutions), the Ant Identification Book with how-to-play pages,
  detailed tooltips, and an in-game config screen with an explanation for every option.
- JEI and EMI recipe categories for the whole progression, including a Colony Upgrades page for every upgrade and tier
  (where it goes and what it does), and Jade tooltips for colonies, machines, wild ants and nests.
- Colony upgrade tooltips say in numbers what the upgrade does at its tier in each block it goes in.
- 27 advancements, including a path through the Nether and the End, and the `antcolonies:colony` trigger for modpacks
  and quest mods.
- Comparator outputs and redstone control. Items and FE move through any mod's pipes and cables.
- Data-driven species, evolutions, hybrids, mutations, lab costs, ant food and loot, a full server config, and a modpack
  and KubeJS guide.
- Tested together with MachinaOpus and its Tools Addon: no clashing recipes or names.


[1.0.0]: https://github.com/Kamikadzegga/AntColonies/compare/11d84f3...d399651
[0.8.0]: https://github.com/Kamikadzegga/AntColonies/compare/19a4080...bd8b1de
[0.7.0]: https://github.com/Kamikadzegga/AntColonies/compare/0f90a3c...d95f362
[0.6.0]: https://github.com/Kamikadzegga/AntColonies/compare/v0.5.0-26.1.2...0abd055
[0.5.1]: https://github.com/Kamikadzegga/AntColonies/compare/v0.5.0-26.1.2...26.1.2
[0.5.0]: https://github.com/Kamikadzegga/AntColonies/releases/tag/v0.5.0-26.1.2
[0.4.0]: https://github.com/Kamikadzegga/AntColonies/releases/tag/v0.4.0-26.1.2
[0.3.3]: https://github.com/Kamikadzegga/AntColonies/compare/f90386f...f7d16ce
[0.3.2]: https://github.com/Kamikadzegga/AntColonies/compare/9a1bf3a...0c3306a
[0.3.1]: https://github.com/Kamikadzegga/AntColonies/compare/v0.3.0-26.1.2...d69ef6f
[0.3.0]: https://github.com/Kamikadzegga/AntColonies/releases/tag/v0.3.0-26.1.2
[0.2.0]: https://github.com/Kamikadzegga/AntColonies/compare/v0.1.0-26.1.2...717fdfd
[0.1.0]: https://github.com/Kamikadzegga/AntColonies/releases/tag/v0.1.0-26.1.2
