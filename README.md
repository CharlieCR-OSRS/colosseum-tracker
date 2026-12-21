# Colosseum Tracker

![Colosseum Tracker](https://raw.githubusercontent.com/CharlieCR-OSRS/colosseum-tracker/main/docs/banner.png)

A RuneLite side panel that keeps a log of your Fortis Colosseum runs: how each wave went, what you took in, what you
got out, and where your runs tend to end. It also helps you decide what to buy next.

Everything is recorded automatically. The plugin only records and shows what has already happened, and it never
displays anything during a fight. All data stays on your computer, and nothing is uploaded.

It needs no other plugin: it reads the reward chest, records the waves and counts your supplies itself.

## Getting started

1. Wear your Colosseum gear.
2. Open your bank once, so the plugin can read your cash.
3. Do a run.

The main tab shows a short checklist until all three are done. From then on, everything is kept for you.

The main tab also shows your current or last play session (runs, kills, deaths and profit; a break of more than an hour
starts a new session) and the one thing worth working on first. After a death, that run opens by itself so its replay
is one click away.

## What it shows

| Tab | What you get |
|---|---|
| **Runs** | Totals (runs, deaths, Sol kills, chest value, fees, profit), a list of your recent runs, and a detail view for each: per-wave time, hitpoints going in, damage taken, modifiers picked, chest, supplies used and the last hits before a death. |
| **Deaths** | Death rate by wave, how far into the wave you died, who probably dealt the final hit, damage taken off prayer, and the modifiers that wave deaths cluster around. A "Work on" list points at your weakest spots once there is enough data to say. |
| **Loot** | Profit and loss (chests against death fees and supplies) for today, the last 7 days or everything, running profit, uniques with the date they first dropped, and chests by the number of waves cleared. |
| **Trends** | Sol kill times with a rolling median, your first kills against your latest by wave, a table of the last days you played (kills, deaths, profit) and your fastest clear of each wave. |
| **Gear** | Value, estimated death fee and bank cash for what you carry or any setup you save, plus damage upgrade ideas and a ladder you build yourself. See below. |
| **Spawns** | Results by wave make-up (double manticores, javelins, shockwaves, shamans), how many attacks you prayed correctly, and a reference of pillar stacks. |

### Gear and upgrades
- **Death fee:** your most valuable items are kept (the top three, or four with Protect Item) along with every
  ornamented "(or)" item. Kept items are listed first. The fee for the rest is estimated from item value and capped.
  The game charges a little more for untradeable items than the plugin counts, so treat the figure as an estimate.
- **Upgrade ideas:** for the waves and for Sol, the plugin ranks items from a built-in list by damage per second,
  either by best value or by biggest gain. It uses your worn and carried gear, your levels and live prices, and it
  skips anything your levels cannot wear. A step marked "+ 2 more" is bought together, such as a crossbow and its bolts.
  Hover a step for the full list.
- **Your ladder:** save setups and add upgrades you are saving for. Each step shows its net cost after selling the item
  it replaces, whether your cash covers it, and the death fee afterwards.
- **Automatic setup:** what you take into wave 1 is kept as "My Colosseum gear". Ladder steps disappear once you own the item.

### Recordings and replays
Every wave is recorded tick by tick: positions, hitpoints, prayers, your attacks, enemy attacks, damage taken, kills,
and Sol's pools, lasers, dust and grapples. Afterwards a wave can be replayed with a timeline. In the run detail, click
a wave with an orange number to replay it. The replay can also open its moment in the line-of-sight tool at
los.colosim.com in your browser; only tile positions are in the link, and nothing is sent until you click.

Recordings take about 50 KB a run and are kept within a size limit you set (500 MB by default). The oldest are removed
first, and your run list is never touched.

### Supplies
Supplies are counted from five minutes before wave 1 until the run ends: potions by dose, food, ammo, runes and
teleports, at live prices. Potions and food count after a Drink or Eat click. Changes while a bank or shop is open, and
after a death, are ignored. Charges are worked out from your own attacks for the scythe of vitur, Tumeken's shadow,
venator bow, eye of Ayak, amulet of blood fury and toxic blowpipe.

## Settings

| Setting | What it does |
|---|---|
| Runs listed | How many recent runs the Runs tab lists |
| Value quivers as splinters | Counts each Dizana's quiver from a chest as the 4,000 sunfire splinters it can be traded for |
| Keep my gear setup | Saves what you take into wave 1 as a setup |
| Next upgrade on the main tab | Shows your goal, or the best-value upgrade, with how close your cash is |
| Fees with Protect Item | Works out death fees as if you use Protect Item |
| Spawns tab | Shows the Spawns tab |
| Record every wave | Records waves tick by tick so they can be replayed |
| Recordings limit (MB) | The most disk space recordings may take |
| Attacker names | After a death, shows which enemy probably dealt each of the last hits |
| Chat line after a run | Prints a one-line summary in your chat box when a run ends: outcome, time, profit and any new personal bests |

## Good to know
- The death review matches each of the last hits with enemy attacks made just before it, and labels it "likely X",
  "X or Y?" or "unknown". The game does not say who hit you, so these are estimates.
- Upgrade ideas rank damage only, not defence or healing, and they do not check quest or Agility requirements. Special
  bolt effects are not counted, and weapons the damage model does not know are not scored.
- A death fee is estimated until the game reports what was paid, from the bank or Death's Coffer.
- Each account sees only its own runs.
- Your history is kept in the plugin's own data folder, so it survives updates. A copy of your run list is saved once a
  day and the last 7 copies are kept, in the `backups` folder next to it.
- Waves are only recorded inside the Colosseum arena.

## Credits and license
Released under the BSD 2-Clause license; see [LICENSE](LICENSE). Third-party notices are in [THIRD_PARTY.md](THIRD_PARTY.md).
