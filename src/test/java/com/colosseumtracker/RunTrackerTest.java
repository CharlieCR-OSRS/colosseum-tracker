package com.colosseumtracker;

import com.colosseumtracker.ui.TrackerPanel;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class RunTrackerTest
{
	private final List<Run> done = new ArrayList<>();
	private final List<Run> amended = new ArrayList<>();
	private final RunTracker tracker = new RunTracker(done::add, amended::add);

	/** Replays "hh:mm:ss message" lines recorded from a real Sol kill. */
	private void replayKill() throws Exception
	{
		try (BufferedReader in = new BufferedReader(new InputStreamReader(
			getClass().getResourceAsStream("sol-kill.txt"), StandardCharsets.UTF_8)))
		{
			for (String line = in.readLine(); line != null; line = in.readLine())
			{
				String[] t = line.substring(0, 8).split(":");
				int s = Integer.parseInt(t[0]) * 3600 + Integer.parseInt(t[1]) * 60 + Integer.parseInt(t[2]);
				tracker.chat(line.substring(9), s * 1000L, (int) (s / 0.6), 99);
			}
		}
	}

	@Test
	public void realSolKill() throws Exception
	{
		replayKill();
		assertTrue("the run stays open until the chest is claimed", done.isEmpty());
		tracker.loot(3_752_601, Arrays.asList("225 x Onyx bolts"), 1);
		assertEquals(1, done.size());
		Run run = done.get(0);
		assertEquals(Run.Outcome.COMPLETED, run.getOutcome());
		assertEquals(145, run.getKillCount());
		assertEquals(12, run.getWaves().size());
		assertEquals(22.2, run.getWaves().get(0).getSeconds(), 0.001);
		assertEquals(122.4, run.getWaves().get(7).getSeconds(), 0.001);
		// matches the existing colo log for this kill: Sol 3:25.8, total 24:10.0
		assertEquals(205.8, run.getWaves().get(11).getSeconds(), 0.001);
		assertEquals(1450.2, run.durationSeconds(), 0.001);
		assertEquals(3_752_601, run.profit());
		assertNull(tracker.current());
	}

	@Test
	public void deathKeepsDamageLastHitsAndFee()
	{
		tracker.chat("@mes_hl_red@Wave: 1</col>", 0, 0, 99);
		tracker.damage(10, 5);
		tracker.chat("Wave 1 completed! Wave duration: <col=ef1020>0:18.00</col>", 18_000, 30, 80);
		tracker.damage(99, 35); // between waves: not counted
		tracker.chat("Wave: 2", 20_000, 40, 89);
		for (int i = 1; i <= 8; i++)
		{
			tracker.damage(i, 40 + i);
		}
		tracker.chat("Oh dear, you are dead!", 50_000, 90, 0);
		tracker.chat("Payment has been taken from your bank to cover your death: 500,000 x Coins", 51_000, 92, 0);
		Run run = done.get(0);
		assertEquals(Run.Outcome.DIED, run.getOutcome());
		assertEquals(10, run.getWaves().get(0).getDamageTaken());
		assertEquals(36, run.getWaves().get(1).getDamageTaken());
		assertEquals(89, run.getWaves().get(1).getHpIn());
		assertEquals(30, run.getDeathSecondsIntoWave());
		assertEquals(6, run.getLastHits().size());
		assertEquals(8, run.getLastHits().get(5).getDamage());
		assertEquals(48.0, run.durationSeconds(), 0.001);
		assertEquals(-500_000, run.profit());
		assertEquals(1, amended.size());
	}

	/** The hits of the real wave 1 test death on 3 Dec, tick by tick, against what its replay recorded. */
	@Test
	public void deathMatchesTheReplay()
	{
		tracker.chat("Wave: 1", 0, 0, 99);
		int[][] hits = {{7, 13}, {10, 8}, {11, 11}, {12, 11}, {16, 8}, {17, 1}, {18, 2}, {22, 18}, {23, 5}, {24, 1}, {27, 24}, {27, 9}};
		int hp = 99;
		for (int tick = 1; tick <= 33; tick++)
		{
			for (int[] hit : hits)
			{
				if (hit[0] == tick)
				{
					tracker.damage(hit[1], tick);
					hp = Math.max(0, hp - hit[1]);
				}
			}
			tracker.hitpoints(hp, tick);
		}
		tracker.chat("Oh dear, you are dead!", 20_000, 33, 0);
		Run run = done.get(0);
		assertEquals(99, run.getWaves().get(0).getDamageTaken());
		assertEquals(16, run.getDeathSecondsIntoWave());
		assertEquals(21, run.getLastHits().get(run.getLastHits().size() - 1).getDamage());
		assertEquals(1, run.getLastHits().get(run.getLastHits().size() - 2).getDamage());
	}

	private static Run run(long ended, double total, Run.Outcome outcome, long loot, long fee, double wave1)
	{
		Run run = new Run();
		run.setStarted(ended - (long) (total * 1000));
		run.setEnded(ended);
		run.setTotalSeconds(total);
		run.setOutcome(outcome);
		run.setLootValue(loot);
		run.setDeathFee(fee);
		Run.Wave wave = new Run.Wave();
		wave.setNumber(1);
		wave.setSeconds(wave1);
		wave.setCompleted(true);
		run.getWaves().add(wave);
		return run;
	}

	private static java.util.Map<String, Double> carry(Object... pairs)
	{
		java.util.Map<String, Double> out = new java.util.HashMap<>();
		for (int i = 0; i < pairs.length; i += 2)
		{
			out.put((String) pairs[i], ((Number) pairs[i + 1]).doubleValue());
		}
		return out;
	}

	@Test
	public void suppliesUsed()
	{
		String[] drink = {"Drink", null, "Drop"};
		String[] eat = {"Eat", null, "Drop"};
		assertEquals("Super restore", Supplies.of("Super restore(4)", drink).getName());
		assertEquals(4, Supplies.of("Super restore(4)", drink).getUnits(), 0);
		assertEquals(2, Supplies.of("Divine ranging potion(2)", drink).getUnits(), 0);
		assertEquals(8, Supplies.of("Ring of dueling(8)", new String[]{"Wear"}).getUnits(), 0);
		assertNull(Supplies.of("Amulet of glory(4)", new String[]{"Wear"}));
		assertEquals("Summer pie", Supplies.of("Half a summer pie", eat).getName());
		assertEquals(0.5, Supplies.of("Half a summer pie", eat).getUnits(), 0);
		assertNotNull(Supplies.of("Anglerfish", eat));
		assertNotNull(Supplies.of("Blood rune", new String[0]));
		assertNotNull(Supplies.of("Seeking dragon arrow", new String[]{"Wield"}));
		assertNotNull(Supplies.of("Black chinchompa", new String[]{"Wield"}));
		assertNotNull(Supplies.of("Dragon bolts (e)", new String[]{"Wield"}));
		assertNull(Supplies.of("Dragon bolts (unf)", new String[0]));
		assertNull(Supplies.of("Rune platebody", new String[]{"Wear"}));
		assertNull(Supplies.of("Rune crossbow", new String[]{"Wield"}));
		assertNull(Supplies.of("Dizana's quiver", new String[]{"Wear"}));
		assertNull(Supplies.of("Vial", new String[0]));

		SupplyLedger potions = new SupplyLedger();
		potions.oneAtATime("Super restore");
		potions.update(carry("Super restore", 12), false, 0, 0);
		potions.update(carry("Super restore", 8), false, 10, 100); // a whole potion dropped
		potions.update(carry("Super restore", 7), false, 20, 200); // a sip
		assertEquals(1, potions.used(0, 1000).get("Super restore"), 0);
		assertTrue(Supplies.of("Super restore(4)", drink).isDosed());

		SupplyLedger drinks = new SupplyLedger();
		drinks.oneAtATime("Super restore");
		drinks.needsClick("Super restore");
		drinks.needsClick("Anglerfish");
		drinks.update(carry("Super restore", 9, "Anglerfish", 3), false, 0, 0);
		drinks.update(carry("Super restore", 8, "Anglerfish", 3), false, 10, 100); // a (1) dose potion stored
		drinks.clicked("Super restore", 20);
		drinks.update(carry("Super restore", 7, "Anglerfish", 3), false, 21, 200); // drunk
		drinks.update(carry("Super restore", 7, "Anglerfish", 2), false, 40, 300); // dropped
		drinks.clicked("Anglerfish", 50);
		drinks.update(carry("Super restore", 7, "Anglerfish", 1), false, 50, 400); // eaten
		assertEquals(1, drinks.used(0, 1000).get("Super restore"), 0);
		assertEquals(1, drinks.used(0, 1000).get("Anglerfish"), 0);
		// drunk just as the bank opens: still counted, once; what is then stored is not
		drinks.clicked("Super restore", 60);
		drinks.update(carry("Super restore", 6, "Anglerfish", 1), true, 61, 500);
		drinks.update(carry("Super restore", 5, "Anglerfish", 1), true, 62, 600);
		assertEquals(2, drinks.used(0, 1000).get("Super restore"), 0);
		assertTrue(Supplies.of("Anglerfish", eat).isSwallowed());
		assertFalse(Supplies.of("Ring of dueling(8)", new String[]{"Wear"}).isSwallowed());

		SupplyLedger ledger = new SupplyLedger();
		ledger.update(carry("Super restore", 8, "Blood rune", 100, "Arrow", 50), false, 0, 0);
		// a dose drunk and an arrow fired
		ledger.update(carry("Super restore", 7, "Blood rune", 100, "Arrow", 49), false, 1, 1000);
		// arrows moved into the quiver, seen as a loss and then a gain
		ledger.update(carry("Super restore", 7, "Blood rune", 100), false, 20, 2000);
		ledger.update(carry("Super restore", 7, "Blood rune", 100, "Arrow", 49), false, 22, 2100);
		// and the other way round: gain first
		ledger.update(carry("Super restore", 7, "Blood rune", 130, "Arrow", 49), false, 40, 3000);
		ledger.update(carry("Super restore", 7, "Blood rune", 100, "Arrow", 49), false, 41, 3100);
		// banking everything is not use
		ledger.update(carry(), true, 60, 4000);
		// withdrawn again, then runes cast much later
		ledger.update(carry("Blood rune", 100), true, 80, 5000);
		ledger.update(carry("Blood rune", 94), false, 100, 6000);
		java.util.Map<String, Double> used = ledger.used(0, 10_000);
		assertEquals(1, used.get("Super restore"), 0);
		assertEquals(1, used.get("Arrow"), 0);
		assertEquals(6, used.get("Blood rune"), 0);
		ledger.forget(1500);
		assertNull(ledger.used(0, 10_000).get("Super restore"));

		Run run = new Run();
		assertEquals(0, run.profit());
		run.setLootValue(1000);
		run.setSupplyGp(300);
		assertEquals(700, run.profit());
	}

	@Test
	public void modifiersSkipsAndTimeBetween()
	{
		tracker.offer(Arrays.asList("Bees!", "Blasphemy", "Solarflare"));
		tracker.pick(0); // not chosen yet
		tracker.pick(2);
		tracker.chat("Wave: 1", 0, 100, 99);
		tracker.chat("Wave 1 completed! Wave duration: 0:18.00", 1, 130, 99);
		tracker.offer(Arrays.asList("Frailty", "Doom", "Myopia"));
		tracker.pick(1);
		tracker.chat("Wave: 2", 2, 150, 99);
		tracker.chat("Wave 2 completed! Wave duration: 0:36.00", 3, 210, 99);
		tracker.chat("Wave: 3", 4, 230, 99);
		tracker.chat("Oh dear, you are dead!", 5, 260, 0);
		Run run = done.get(0);
		assertEquals("Blasphemy", run.getWaves().get(0).getModifier());
		assertEquals("Frailty", run.getWaves().get(1).getModifier());
		assertNull(run.getWaves().get(2).getModifier());
		assertEquals(24, run.getBetweenSeconds(), 0.001);
		Stats stats = Stats.of(done);
		assertEquals(1, stats.skips);
		assertEquals(3, stats.modifiers.get("Blasphemy").waves);
		assertEquals(2, stats.modifiers.get("Frailty").waves);
		assertEquals(1, stats.modifiers.get("Frailty").deaths);
		assertEquals(1, stats.endings.get(Run.Outcome.DIED).runs);
		assertTrue(Advice.of(done).isEmpty()); // far too few runs for any pattern
	}

	@Test
	public void trends()
	{
		long day = 86_400_000L;
		Run recorded = run(10 * day, 1500, Run.Outcome.COMPLETED, 100, 0, 20);
		Run older = run(5 * day, 2000, Run.Outcome.COMPLETED, 50, 0, 30);
		Run death = run(6 * day, 100, Run.Outcome.DIED, 0, 500, 25);
		List<Run> merged = Arrays.asList(older, death, recorded);

		Trends trends = Trends.of(merged, java.time.ZoneOffset.UTC);
		assertEquals(2, trends.killTimes.length);
		assertEquals(1750, trends.recentMedian[1], 0.001);
		assertEquals(1, trends.compared);
		assertEquals(30, trends.earlyWaves[1], 0.001);
		assertEquals(20, trends.recentWaves[1], 0.001);
		assertEquals(3, trends.days.size());
		assertEquals(-350, trends.runningProfit[2] - 0, 0.001);
	}

	@Test
	public void teleportOutAndStats()
	{
		// teleport out 18 s into wave 2
		tracker.chat("Wave: 1", 0, 0, 99);
		tracker.chat("Wave 1 completed! Wave duration: 0:18.00", 1, 30, 99);
		tracker.chat("Wave: 2", 2, 40, 99);
		for (int tick = 70; tick < 70 + RunTracker.TICKS_OUTSIDE_TO_END; tick++)
		{
			tracker.tick(false, tick, 3);
		}
		assertEquals(Run.Outcome.TELEPORTED, done.get(0).getOutcome());
		assertEquals(18, done.get(0).getLeftSecondsIntoWave());
		assertEquals(36, done.get(0).durationSeconds(), 0.001);
		// die on wave 1
		tracker.chat("Wave: 1", 4, 500, 99);
		tracker.chat("Oh dear, you are dead!", 5, 600, 0);
		// cash out after wave 1 with a ralos, then a kill without one
		tracker.chat("Wave: 1", 6, 700, 99);
		tracker.chat("Wave 1 completed! Wave duration: 0:20.00", 7, 733, 99);
		tracker.loot(5_000_000, Arrays.asList("1 x Tonalztics of ralos (uncharged)"), 8);
		for (int wave = 1; wave <= 11; wave++)
		{
			tracker.chat("Wave: " + wave, 9, 800 + wave * 100, 99);
			tracker.chat("Wave " + wave + " completed! Wave duration: 1:00.00", 9, 850 + wave * 100, 99);
		}
		tracker.chat("Sol Heredit jumps down from his seat...", 10, 2100, 99);
		tracker.chat("Wave 12 completed! Wave duration: 14:00.00", 11, 2400, 99);
		tracker.chat("Colosseum duration: 14:00.00", 11, 2400, 99);
		tracker.loot(4_000_000, Arrays.asList("1 x Echo crystal"), 12);

		Stats stats = Stats.of(done);
		assertEquals(4, stats.runs);
		assertEquals(1, stats.kills);
		assertEquals(1, stats.deaths);
		assertEquals(1, stats.teleports);
		assertEquals(0.25, stats.successRate(), 0.001);
		assertEquals(1.0, stats.solKillRate(), 0.001);
		assertEquals(4, stats.waves[1].reached);
		assertEquals(0.25, stats.waves[1].deathRate(), 0.001);
		assertEquals(1, stats.deathTimes[2]);
		assertEquals(5_000_000, stats.chests.get(1).average());
		assertEquals(4_000_000, stats.chests.get(12).average());
		assertEquals(1, stats.uniques.get("Tonalztics of ralos").count);
		assertEquals(1, stats.killsSinceRalos);

		done.get(1).setExcluded(true);
		assertEquals(0, Stats.of(done).deaths);
		assertEquals(3, Stats.of(done).runs);
	}

	@Test
	public void gearFeesTagsAndPrayer()
	{
		List<Run.GearItem> gear = Arrays.asList(new Run.GearItem("Twisted bow", 1, 1_500_000_000L),
			new Run.GearItem("Masori body", 1, 20_000_000), new Run.GearItem("Soulreaper axe", 1, 300_000_000),
			new Run.GearItem("Anguish (or)", 1, 17_000_000), new Run.GearItem("Boots", 1, 2_000_000),
			new Run.GearItem("Ring", 1, 500_000), new Run.GearItem("Gloves", 1, 50_000));
		Fees.Estimate fee = Fees.of(gear, false);
		assertEquals(11_000, fee.fee()); // bow, axe, body and the (or) item kept; boots 10k, ring 1k
		assertEquals(1_000, Fees.of(gear, true).fee());

		tracker.chat("Wave: 1", 0, 100, 99);
		tracker.makeUp(Arrays.asList(12818, 12814));
		tracker.makeUp(Arrays.asList(12818, 12818, 12814));
		tracker.makeUp(Arrays.asList(12814)); // some already dead: ignored
		tracker.attack("Archer", Attacks.RANGE, Attacks.RANGE, 105);
		tracker.attack("Seer", Attacks.MAGE, Attacks.RANGE, 106);
		tracker.attack("Javelin toss", null, null, 107);
		tracker.chat("Oh dear, you are dead!", 1, 110, 0);
		Run run = done.get(0);
		assertEquals(2, run.getWaves().get(0).getAttacks());
		assertEquals(1, run.getWaves().get(0).getPrayedRight());
		assertEquals(Arrays.asList("2× Manticore"), run.getWaves().get(0).getTags());
		run.setDeathFee(500_000);
		run.setSetup("Masori");
		run.setGear(gear);
		run.setNote("new bow");
		Stats stats = Stats.of(done);
		assertEquals(500_000, stats.setups.get("Masori").average());
		assertEquals(1, stats.tags.get("2× Manticore").deaths);
		assertEquals(2, stats.prayer[1].attacks);
		assertEquals("new bow", GearChanges.of(done).get(0).getWhat());

		Replay replay = new Replay();
		replay.setWave(1);
		Replay.Frame frame = new Replay.Frame();
		frame.setMe(new int[]{9, 11, 40});
		frame.getNpcs().add(new int[]{12818, 20, 20});
		frame.getNpcs().add(new int[]{12814, 10, 14});
		replay.getFrames().add(frame);
		Setups.Setup plan = new Setups.Setup();
		plan.setName("Sol");
		plan.setItems(new ArrayList<>(gear));
		Setups.Upgrade scythe = new Setups.Upgrade();
		scythe.setItem("Scythe");
		scythe.setReplaces("Soulreaper axe");
		plan.getUpgrades().add(scythe);
		java.util.Map<String, Long> market = new java.util.HashMap<>();
		gear.forEach(g -> market.put(g.getName(), g.getValue()));
		market.put("Scythe", 900_000_000L);
		Advisor.Catalog prices = new Advisor.Catalog()
		{
			@Override
			public Setups.Quote of(String name)
			{
				return new Setups.Quote(1, market.getOrDefault(name, 0L));
			}

			@Override
			public Dps.Piece piece(String name)
			{
				return DpsTest.catalog().piece(name);
			}
		};
		Setups.Step step = Setups.ladder(plan, prices).get(0);
		assertEquals(295_000_000, step.getResale()); // 2% tax, capped at 5M
		assertEquals(605_000_000, step.getNet());
		assertEquals(11_000, step.getFeeAfter());
		market.put("Scythe", 1_000_000_000L); // prices are read afresh every time
		assertEquals(705_000_000, Setups.ladder(plan, prices).get(0).getNet());
		Extras.State state = new Extras.State();
		state.setGear(gear);
		state.setCash(3_000_000);
		try
		{
			SwingUtilities.invokeAndWait(() ->
			{
				TrackerPanel panel = new TrackerPanel();
				panel.extras(state, new ArrayList<>(Arrays.asList(plan)), prices);
				panel.show(done, 25, true);
				panel.select(TrackerPanel.View.GEAR);
				snapshot(panel, "build/panel-gear.png");
				panel.choose("Sol");
				snapshot(panel, "build/panel-gear-setup.png");
				panel.select(TrackerPanel.View.SPAWNS);
				snapshot(panel, "build/panel-spawns.png");
				panel.select(TrackerPanel.View.RUNS);
				panel.toggle(run.getStarted());
				panel.showReplay(run.getStarted(), run.lastWaveNumber(), replay);
				snapshot(panel, "build/panel-replay.png");
			});
		}
		catch (Exception ex)
		{
			throw new AssertionError(ex);
		}
	}

	private static Run loadout(int number, String... names)
	{
		Run run = run(number * 100_000L, 60, Run.Outcome.DIED, 0, 0, 20);
		for (String name : names)
		{
			run.getGear().add(new Run.GearItem(name, 1, 5_000_000));
		}
		return run;
	}

	@Test
	public void onlyLastingGearChanges()
	{
		List<Run> history = Arrays.asList(loadout(1, "Bow", "Body"), loadout(2, "Bow"), // a switch forgotten once
			loadout(3, "Bow", "Body"), loadout(4, "Bow", "Body", "Ring"), loadout(5, "Bow", "Body", "Ring"),
			loadout(6, "Bow", "Body", "Ring"));
		List<GearChanges.Change> changes = GearChanges.of(history);
		assertEquals(1, changes.size());
		assertEquals("Now using Ring", changes.get(0).getWhat());
		assertEquals(history.get(3).getStarted(), changes.get(0).getWhen());
	}

	@Test
	public void boughtUpgradesAreTickedOff()
	{
		Setups.Setup mine = new Setups.Setup();
		mine.setName("Mine");
		mine.setItems(new ArrayList<>(Arrays.asList(new Run.GearItem("Whip", 1, 0), new Run.GearItem("Boots", 1, 0))));
		Setups.Upgrade fang = new Setups.Upgrade();
		fang.setItem("Osmumten's fang");
		fang.setReplaces("Whip");
		mine.getUpgrades().add(fang);
		assertFalse(Setups.tickOff(mine, Arrays.asList(new Run.GearItem("Whip", 1, 0))));
		assertTrue(Setups.tickOff(mine, Arrays.asList(new Run.GearItem("Osmumten's fang (or)", 1, 0))));
		assertTrue(mine.getUpgrades().isEmpty());
		assertEquals("Boots", mine.getItems().get(0).getName());
		assertEquals("Osmumten's fang (or)", mine.getItems().get(1).getName());
	}

	@Test
	public void mainTabForANewPlayer() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			TrackerPanel panel = new TrackerPanel();
			panel.options(new TrackerPanel.Options(true, false, true));
			panel.show(new ArrayList<>(), 25, true);
			snapshot(panel, "build/panel-new.png");
			Setups.Setup mine = new Setups.Setup();
			mine.setName(Setups.AUTO);
			mine.setItems(DpsTest.gear("Bow of faerdhinen", "Crystal helm", "Crystal body", "Crystal legs", "Necklace of anguish",
				"Barrows gloves", "Pegasian boots", "Abyssal whip"));
			Extras.State state = new Extras.State();
			state.setGear(mine.getItems());
			state.setCash(4_000_000);
			panel.options(new TrackerPanel.Options(true, true, true));
			panel.extras(state, new ArrayList<>(Arrays.asList(mine)), DpsTest.catalog());
			panel.show(new ArrayList<>(), 25, true);
			snapshot(panel, "build/panel-next.png");
		});
	}

	@Test
	public void deathNamesAndExport()
	{
		tracker.chat("Wave: 1", 0, 100, 99);
		tracker.attack("Archer", Attacks.RANGE, Attacks.MAGE, 109);
		tracker.attack("Seer", Attacks.MAGE, Attacks.MAGE, 109); // prayed: no damage
		tracker.damage(20, 110);
		tracker.attack("Shaman", Attacks.MAGE, null, 117);
		tracker.attack("Berserker", Attacks.MELEE, null, 119);
		tracker.damage(30, 120);
		tracker.damage(10, 130); // nothing fits
		tracker.chat("Oh dear, you are dead!", 1, 131, 0);
		List<Run.Hit> hits = done.get(0).getLastHits();
		assertEquals("likely Archer", hits.get(0).getBy());
		assertEquals("Berserker or Shaman?", hits.get(1).getBy());
		assertNull(hits.get(2).getBy());
		assertEquals(1, (int) Stats.of(done).finalHits.get("no match"));
		String csv = Export.runs(done, java.time.ZoneOffset.UTC);
		assertTrue(csv, csv.contains("1,1970-01-01 00:00:00,DIED,1,"));
		assertEquals(2, Export.waves(done).split("\n").length);
	}

	@Test
	public void lateOrbsAndSolarflare()
	{
		tracker.chat("Wave: 1", 0, 100, 99);
		tracker.attack("Manticore", Attacks.MELEE, null, 110);
		tracker.damage(10, 110); // thrown from beside you
		tracker.attack("Manticore", Attacks.RANGE, null, 120);
		tracker.attack("Archer", Attacks.RANGE, null, 121);
		tracker.damage(10, 122); // the archer is on time, so the late orb is not considered
		tracker.flare(140);
		tracker.damage(10, 140);
		tracker.damage(10, 150);
		tracker.chat("Oh dear, you are dead!", 1, 151, 0);
		List<Run.Hit> hits = done.get(0).getLastHits();
		assertEquals("likely Manticore", hits.get(0).getBy());
		assertEquals("likely Archer", hits.get(1).getBy());
		assertEquals("Solarflare?", hits.get(2).getBy());
		assertNull(hits.get(3).getBy());
		assertEquals(1, (int) Stats.of(done).finalHits.get("no match"));
	}

	@Test
	public void activeModifiersByWave()
	{
		tracker.offer(Arrays.asList("Blasphemy", "Doom", "Myopia"));
		tracker.pick(1);
		tracker.chat("Wave: 1", 0, 0, 99);
		tracker.chat("Wave 1 completed! Wave duration: 0:18.00", 1, 30, 99);
		tracker.offer(Arrays.asList("Myopia", "Blasphemy", "Quartet"));
		tracker.pick(2);
		tracker.chat("Wave: 2", 2, 40, 99);
		tracker.chat("Wave 2 completed! Wave duration: 0:50.00", 3, 130, 99);
		tracker.offer(Arrays.asList("Myopia", "Doom", "Quartet"));
		tracker.pick(1);
		tracker.chat("Wave: 3", 4, 140, 99);
		Run run = tracker.current();
		assertEquals("[Blasphemy]", titles(run, 0));
		assertEquals("[Blasphemy II]", titles(run, 1));
		assertEquals("[Blasphemy II, Myopia]", titles(run, 2));
		assertTrue(Modifiers.on(run, run.getWaves().get(2)).get(1).isJustPicked());
		assertFalse(Modifiers.on(run, run.getWaves().get(2)).get(0).isJustPicked());
		assertEquals(5538, Modifiers.sprite("Blasphemy", 1));
		assertEquals(5553, Modifiers.sprite("Blasphemy", 2));
		assertEquals(-1, Modifiers.sprite("Modifier 14", 1)); // one added to the game later
		assertEquals("Modifier 14", Modifiers.name(14));
	}

	private static String titles(Run run, int wave)
	{
		return Modifiers.on(run, run.getWaves().get(wave)).stream().map(Modifiers.Active::title)
			.collect(java.util.stream.Collectors.toList()).toString();
	}

	@Test
	public void offPrayerHits()
	{
		tracker.chat("Wave: 1", 0, 100, 99);
		tracker.attack("Archer", Attacks.RANGE, Attacks.MAGE, 109);
		tracker.damage(20, 110);
		tracker.attack("Javelin toss", null, null, 120); // no prayer stops it
		tracker.damage(30, 126);
		tracker.damage(5, 140); // nothing fits
		tracker.chat("Wave 1 completed! Wave duration: 0:30.00", 1, 150, 40);
		tracker.chat("Wave: 2", 2, 160, 40);
		tracker.attack("Manticore", Attacks.MELEE, null, 169);
		tracker.damage(40, 170);
		tracker.chat("Oh dear, you are dead!", 3, 171, 0);
		Run run = done.get(0);
		assertEquals(2, run.getSlips().size());
		assertEquals("Archer", run.getSlips().get(0).getEnemy());
		assertEquals(Attacks.RANGE, run.getSlips().get(0).getNeeded());
		assertEquals(Attacks.MAGE, run.getSlips().get(0).getHad());
		assertEquals(2, run.getSlips().get(1).getWave());
		assertNull(run.getSlips().get(1).getHad());
		assertEquals(40, (int) Stats.of(done).slipDamage.get("Manticore"));
		assertEquals(Attacks.MELEE, run.getLastHits().get(0).getNeeded());
	}

	@Test
	public void waveMessages()
	{
		assertTrue(RunTracker.startsWave("<col=ef1020>Wave: 1</col>"));
		assertTrue(RunTracker.startsWave("Sol Heredit jumps down from his seat..."));
		assertFalse(RunTracker.startsWave("Wave 1 completed! Wave duration: 0:18.00"));
		assertFalse(RunTracker.startsWave("Oh dear, you are dead!"));
	}

	@Test
	public void cashOutLeaveAndRestart()
	{
		tracker.chat("Wave: 1", 0, 0, 99);
		tracker.chat("Wave 1 completed! Wave duration: 0:20.00", 1, 33, 99);
		tracker.loot(1000, Arrays.asList("1 x Thing"), 2);
		assertEquals(Run.Outcome.CASHED_OUT, done.get(0).getOutcome());

		tracker.chat("Wave: 1", 10, 100, 99);
		for (int i = 0; i < RunTracker.TICKS_OUTSIDE_TO_END - 1; i++)
		{
			tracker.tick(false, 0, 11);
		}
		assertNotNull(tracker.current());
		tracker.tick(true, 0, 12); // back inside resets the count
		for (int i = 0; i < RunTracker.TICKS_OUTSIDE_TO_END; i++)
		{
			tracker.tick(false, 0, 13);
		}
		assertEquals(Run.Outcome.TELEPORTED, done.get(1).getOutcome()); // wave 1 was unfinished

		tracker.chat("Wave: 1", 20, 200, 99);
		tracker.chat("Wave: 2", 21, 210, 99);
		tracker.chat("Wave: 1", 22, 220, 99);
		assertEquals(Run.Outcome.LEFT, done.get(2).getOutcome());
		assertEquals(2, done.get(2).getWaves().size());
	}

	@Test
	public void startedMidRunAndUnrelatedDeath()
	{
		tracker.chat("Oh dear, you are dead!", 0, 0, 0);
		assertTrue(done.isEmpty());
		tracker.chat("Wave: 5", 1, 10, 70);
		tracker.interrupt(2);
		assertTrue(done.get(0).isPartial());
	}

	/** Draws the side panel with real data to build/panel.png, so its layout can be looked at. */
	/** Stands in for the game's item pictures: a block with the item's initials. */
	static void pictures()
	{
		String folder = System.getenv("COLO_SPRITES");
		new TrackerPanel().sprites((label, sprite) ->
		{
			if (folder != null)
			{
				try
				{
					BufferedImage image = ImageIO.read(new File(folder, sprite + ".png"));
					label.setText(null);
					label.setIcon(new javax.swing.ImageIcon(image.getScaledInstance(20, 20, java.awt.Image.SCALE_SMOOTH)));
				}
				catch (java.io.IOException ex)
				{
					throw new java.io.UncheckedIOException(ex);
				}
			}
		});
		new TrackerPanel().icons((label, name) ->
		{
			BufferedImage image = new BufferedImage(32, 28, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = image.createGraphics();
			g.setColor(java.awt.Color.getHSBColor(Math.abs(name.hashCode() % 100) / 100f, 0.45f, 0.65f));
			g.fillRoundRect(3, 2, 26, 24, 8, 8);
			g.setColor(java.awt.Color.BLACK);
			String[] words = name.split(" ");
			g.drawString((words[0].substring(0, 1) + (words.length > 1 ? words[words.length - 1].substring(0, 1) : "")), 9, 19);
			g.dispose();
			label.setIcon(new javax.swing.ImageIcon(image));
		});
	}

	static void snapshot(javax.swing.JPanel panel, String file)
	{
		panel.setSize(new Dimension(242, 1500));
		layoutAll(panel);
		BufferedImage image = new BufferedImage(242, 1500, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		panel.printAll(g);
		g.dispose();
		new File("build").mkdirs();
		try
		{
			ImageIO.write(image, "png", new File(file));
		}
		catch (java.io.IOException ex)
		{
			throw new java.io.UncheckedIOException(ex);
		}
	}

	@Test
	public void panelPicture() throws Exception
	{
		pictures();
		replayKill();
		long now = System.currentTimeMillis();
		tracker.loot(3_752_601, Arrays.asList("225 x Onyx bolts", "200 x Dragon bolts (unf)", "1 x Dragon platelegs"), now);
		done.get(0).setStarted(now);
		tracker.chat("Wave: 1", now + 1, 0, 99);
		tracker.damage(12, 4);
		tracker.chat("Wave 1 completed! Wave duration: 0:18.00", now + 2, 30, 99);
		tracker.chat("Wave: 2", now + 3, 40, 88);
		tracker.damage(45, 60);
		tracker.damage(44, 61);
		tracker.chat("Oh dear, you are dead!", now + 4, 62, 0);
		tracker.chat("Payment has been taken from your bank to cover your death: 500,000 x Coins", now + 5, 63, 0);
		BufferedImage[] picture = new BufferedImage[1];
		SwingUtilities.invokeAndWait(() ->
		{
			TrackerPanel panel = new TrackerPanel();
			panel.show(done, 25, true);
			panel.toggle(done.get(0).getStarted());
			for (TrackerPanel.View view : new TrackerPanel.View[]{TrackerPanel.View.DEATHS, TrackerPanel.View.LOOT, TrackerPanel.View.TRENDS,
				TrackerPanel.View.GEAR, TrackerPanel.View.SPAWNS})
			{
				panel.select(view);
				snapshot(panel, "build/panel-" + view.name().toLowerCase() + ".png");
			}
			panel.select(TrackerPanel.View.RUNS);
			javax.swing.JPanel wrapped = panel;
			wrapped.setSize(new Dimension(242, 900));
			layoutAll(wrapped);
			picture[0] = new BufferedImage(242, 900, BufferedImage.TYPE_INT_RGB);
			Graphics2D g = picture[0].createGraphics();
			wrapped.printAll(g);
			g.dispose();
		});
		new File("build").mkdirs();
		ImageIO.write(picture[0], "png", new File("build/panel.png"));
	}

	private static void layoutAll(java.awt.Container c)
	{
		c.doLayout();
		for (java.awt.Component child : c.getComponents())
		{
			if (child instanceof java.awt.Container)
			{
				layoutAll((java.awt.Container) child);
			}
		}
	}
}
