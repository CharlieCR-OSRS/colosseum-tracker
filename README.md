# Colosseum Tracker

A log of your Fortis Colosseum runs in a RuneLite side panel: wave times, hitpoints going into each wave, damage
taken, deaths (with the last hits taken), death fees, chest contents profit, death rate by wave, chest value, uniques, kill time trends, running profit,
modifiers, wave skips, profit per hour, supplies used and "What to work on". It only records and shows what has
already happened; nothing helps during a fight. Everything stays on your computer; nothing is uploaded.

Needs no other plugin: it reads the reward chest, records the waves and counts supplies itself.

## Develop
- Java 11. `gradlew build` builds and runs the tests; `gradlew run` starts a development client with the plugin.
- History is kept in the plugin's own data folder (`runs.json`).

Waves are only recorded inside the Colosseum arena (Fight Caves and the Inferno word their waves the same way).

## Gear, spawns and replays
The Gear tab shows value, an estimated death fee and bank cash (read when you open the bank) for what you carry or for
any setup you saved. Each saved setup has an upgrade ladder you build yourself: net cost after selling what is replaced,
whether your cash covers it, and the death fee afterwards. Everything is priced at current prices. It also suggests upgrades ranked by damage per second (best value or biggest gain) for the waves and for Sol, from
the items in the setup, your levels and current prices; weapons the damage model does not know are not scored. It shows fees
paid by armour set and results before and after gear changes and notes. The Spawns tab shows results by wave make-up and attacks prayed correctly. The wave you die on can be
replayed afterwards (recordings are saved in the plugin's folder, up to the size set under "Recordings limit", oldest removed first).

## Hands off
A checklist guides a new player until gear, bank and a first run have been seen. What you take into wave 1 is kept as the setup "My Colosseum gear"; the main tab shows your goal or
the best value upgrade for it, and ladder steps disappear once you own the item. Gear changes are noted once they have
lasted two runs.

## Line of sight and pillar stacks
In a finished run, click a wave row with an orange number to open its start, or any moment of the death replay, in the line of sight
tool at los.colosim.com (your browser; only tile positions are in the link). The Spawns tab draws pillar stacks.

## Recordings
Every wave is recorded tick by tick (the setting "Record every wave"): positions, hitpoints, prayers, your attacks, enemy
attacks, damage taken, kills and Sol's pools, lasers, dust and grapples. A finished wave can be replayed with a timeline,
and Trends lists your best time for each wave. The list of your attacks is Blert's (see THIRD_PARTY.md).

## Death review
Each of the last hits is matched with enemy attacks made just before it and labelled "likely X", "X or Y?" or
"unknown". The game does not say who hit you, so these are estimates. Nothing about enemies is shown during a fight.

## Supplies
What is used from five minutes before wave 1 until the run ends: potions (by dose), food, ammo, runes and teleports, at
live prices. Changes while a bank or shop is open, and after a death, are ignored. Charges are worked out from your own
attacks: scythe of vitur, Tumeken's shadow, venator bow, eye of Ayak, amulet of blood fury, and toxic blowpipe scales
and darts (an average). Not seen: other charged items. Potions and food count only after a Drink or Eat click, one dose
at a time; dropped ammo or runes still count.

## Money and accounts
The Loot tab totals chests, death fees and supplies for today, the last 7 days or everything. A death fee is estimated
until the game says what was paid (from the bank or Death's Coffer). Each account sees only its own runs.

## Before publishing
Add a BSD 2-Clause LICENSE, ask on the RuneLite Discord whether a Colosseum log is acceptable
("new high-end PvM boss plugins" are not currently considered), then submit per the plugin-hub README.
