package com.colosseumtracker;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

public class FeatureTest
{
	private static Run run(Run.Outcome outcome, long started, long loot, long fee, long supplies, String account)
	{
		Run run = new Run();
		run.setOutcome(outcome);
		run.setStarted(started);
		run.setLootValue(loot);
		run.setDeathFee(fee);
		run.setSupplyGp(supplies);
		run.setAccount(account);
		return run;
	}

	@Test
	public void grapplesAreFollowed()
	{
		SolGrapple grapple = new SolGrapple();
		assertNull(grapple.message("Sol Heredit: @mes_hl_red@I'LL BREAK YOUR <col=ffffff>BACK<col=FF0000>!", 10));
		assertEquals("Grapple defended (back)",
			grapple.message("@mes_hl_gre@You successfully defend your Back from Sol Heredit's grapple!</col>", 12));
		grapple.message("Sol Heredit: @mes_hl_red@I'LL CUT YOUR <col=ffffff>FEET<col=FF0000> OFF!", 20);
		assertNull(grapple.tick(23));
		assertEquals("Grapple hit (feet)", grapple.tick(25));
		grapple.message("Sol Heredit: I'LL CRUSH YOUR BODY!", 30);
		assertEquals("Grapple parried (body)", grapple.message("You perfectly parry Sol Heredit's grapple!", 31));
	}

	@Test
	public void attacksAreNamedByWeapon()
	{
		PlayerAttacks attacks = new PlayerAttacks(new com.google.gson.Gson());
		assertEquals("Venator bow", attacks.find(ItemID.VENATOR_BOW, 9858, id -> false));
		assertNull(attacks.find(ItemID.VENATOR_BOW, 829, id -> false));
	}

	@Test
	public void aStaffBashIsNotItsSpecial()
	{
		PlayerAttacks attacks = new PlayerAttacks(new com.google.gson.Gson());
		assertEquals("Nm staff bash", attacks.find(24425, 4505, id -> false));
		assertEquals("Soulreaper axe", attacks.find(28338, 10172, id -> false));
	}

	@Test
	public void watchersSharedBetweenOthersExistOnce()
	{
		assertNotNull(SupplyWatcher.class.getAnnotation(javax.inject.Singleton.class));
		assertNotNull(ArenaWatcher.class.getAnnotation(javax.inject.Singleton.class));
	}

	@Test
	public void solIsSummedUp()
	{
		Replay replay = new Replay();
		replay.setWave(12);
		Replay.Frame frame = new Replay.Frame();
		frame.getNpcs().add(new int[]{Replay.SOL_ID, 1, 1, 42});
		replay.getFrames().add(frame);
		replay.getEvents().add(new Replay.Event(0, Replay.ENEMY, "Sol slam", 0, null, false));
		replay.getEvents().add(new Replay.Event(0, Replay.SOL, "Lasers fire", 0, null, false));
		assertEquals(42, replay.sol().getHpLeft());
		assertEquals(1, replay.sol().getAttacks());
		assertEquals(1, replay.sol().getLasers());
	}

	@Test
	public void losLinksUseTheToolsFormat()
	{
		String url = LosTool.link(7, 13, Arrays.asList(new int[]{12818, 16, 24}, new int[]{12811, 13, 14},
			new int[]{12814, 17, 16}), true);
		assertEquals("https://los.colosim.com/?16244u.13141.#3335_ws", url);
		assertNull(LosTool.link(1, 1, Arrays.asList(new int[]{12814, 1, 1}), true));
	}

	@Test
	public void everyPillarStackIsWhole()
	{
		for (PillarStacks.Stack stack : PillarStacks.ALL)
		{
			assertEquals(stack.getEnemies().length, stack.getOrder().length);
			assertNotNull(stack.link());
		}
	}

	@Test
	public void moneyAddsUpAndRespectsThePeriod()
	{
		List<Run> runs = Arrays.asList(
			run(Run.Outcome.COMPLETED, 100, 1000, 0, 100, null),
			run(Run.Outcome.CASHED_OUT, 200, 500, 0, -1, null),
			run(Run.Outcome.DIED, 300, 0, 50, 20, null));
		Money all = Money.of(runs, 0);
		assertEquals(1330, all.net());
		assertEquals(1, all.unknownSupplies);
		assertEquals(-70, Money.of(runs, 250).net());
	}

	@Test
	public void accountsAreKeptApart()
	{
		List<Run> runs = Arrays.asList(
			run(Run.Outcome.DIED, 1, 0, 0, 0, null),
			run(Run.Outcome.DIED, 2, 0, 0, 0, "alt"));
		assertEquals(1, Accounts.of(runs, "main", "main").size());
		assertEquals(2, Accounts.of(runs, "alt", "main").get(0).getStarted());
		assertEquals(1, Accounts.of(runs, null, "main").get(0).getStarted());
		assertEquals(2, Accounts.of(runs, null, null).size());
	}

	@Test
	public void chargesNeedTheRightWeaponAndAttack()
	{
		assertNotNull(Charges.of(ItemID.VENATOR_BOW, 9858));
		assertNull(Charges.of(ItemID.VENATOR_BOW_UNCHARGED, 9858));
		assertNull(Charges.of(ItemID.TWISTED_BOW, 9858));
		assertEquals(0.2, Charges.dartsLost(ItemID.DIZANAS_QUIVER_CHARGED), 1e-9);
	}

	@Test
	public void spentChargesAreCounted()
	{
		SupplyLedger ledger = new SupplyLedger();
		ledger.spent("Venator bow charges", 1, 1, 10);
		ledger.spent("Venator bow charges", 1, 2, 11);
		assertEquals(2, ledger.used(0, 20).get("Venator bow charges"), 1e-9);
	}

	@Test
	public void deathsCofferFeeReplacesTheEstimate()
	{
		List<Run> done = new ArrayList<>();
		RunTracker tracker = new RunTracker(done::add, run ->
		{
		});
		tracker.chat("Wave: 1", 1000, 1, 99);
		tracker.chat("Oh dear, you are dead!", 2000, 2, 0);
		tracker.chat("Death charges you 10,000 x Coins. You have 5 x Coins left in Death's Coffer.", 3000, 3, 99);
		assertEquals(10_000, done.get(0).getDeathFee());
	}

	@Test
	public void aDeathElsewhereKeepsItsOwnFee()
	{
		List<Run> done = new ArrayList<>();
		RunTracker tracker = new RunTracker(done::add, run ->
		{
		});
		tracker.chat("Wave: 1", 1000, 1, 99);
		tracker.chat("Oh dear, you are dead!", 2000, 2, 0);
		tracker.chat("Oh dear, you are dead!", 3000, 3, 0);
		long before = done.get(0).getDeathFee();
		tracker.chat("Payment has been taken from your bank: 123,000 x Coins", 4000, 4, 99);
		assertEquals(before, done.get(0).getDeathFee());
	}

	@Test
	public void anImbuedRingCountsAsOwningThePlainOne()
	{
		Setups.Setup setup = new Setups.Setup();
		setup.setName("Mine");
		Setups.Upgrade plain = new Setups.Upgrade();
		plain.setItem("Berserker ring");
		Setups.Upgrade imbued = new Setups.Upgrade();
		imbued.setItem("Archers ring (i)");
		setup.getUpgrades().add(plain);
		setup.getUpgrades().add(imbued);
		Run.GearItem ring = new Run.GearItem("Berserker ring (i)", 1, 0);
		Run.GearItem archers = new Run.GearItem("Archers ring", 1, 0);
		assertTrue(Setups.tickOff(setup, Arrays.asList(ring, archers)));
		assertEquals(1, setup.getUpgrades().size()); // the imbued ring ticks off the plain upgrade only
		assertEquals("Archers ring (i)", setup.getUpgrades().get(0).getItem());
	}

	@Test
	public void betterVersionsCountButPlainOnesDoNot()
	{
		assertTrue(Advisor.counts("Berserker ring (i)", "Berserker ring"));
		assertTrue(Advisor.counts("Masori mask (f)", "Masori mask"));
		assertTrue(Advisor.counts("Bow of Faerdhinen (c)", "Bow of faerdhinen"));
		assertTrue(Advisor.counts("Necklace of anguish (or)", "Necklace of anguish"));
		assertFalse(Advisor.counts("Masori mask", "Masori mask (f)"));
		assertFalse(Advisor.counts("Archers ring", "Archers ring (i)"));
	}
}
