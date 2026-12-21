package com.colosseumtracker;

import com.colosseumtracker.ui.GearActions;
import com.colosseumtracker.ui.TrackerPanel;
import com.google.gson.Gson;
import com.google.inject.Provides;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.inject.Inject;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.AnimationChanged;
import net.runelite.api.ChatMessageType;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.GraphicsObjectCreated;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import java.util.LinkedHashMap;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.ProjectileMoved;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.ItemEquipmentStats;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStats;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.ColorUtil;
import net.runelite.client.util.ImageUtil;
import net.runelite.http.api.item.ItemPrice;

@Slf4j
@PluginDescriptor(
	name = "Colosseum Tracker",
	internalName = "colosseum-tracker",
	description = "A log of your Fortis Colosseum runs: wave times, damage taken, deaths and profit",
	tags = {"colosseum", "sol", "heredit", "log", "splits", "profit"}
)
public class ColosseumTrackerPlugin extends Plugin
{
	private static final String LOOT_SOURCE = "Fortis Colosseum";
	private static final int NO_REGION = -1;
	private static final int ICON = 20;
	private static final Setups.Quote UNKNOWN = new Setups.Quote(0, 0);
	/** Prices are looked up again this often, in game ticks (about five minutes). */
	private static final int REPRICE_TICKS = 500;
	/** Items put together from others, or upgraded, that the price list does not sell under their own name. */
	private static final Map<String, Integer> ASSEMBLED = anyCase(Map.of(
		"Eldritch nightmare staff", ItemID.NIGHTMARE_STAFF_ELDRITCH,
		"Harmonised nightmare staff", ItemID.NIGHTMARE_STAFF_HARMONISED,
		"Volatile nightmare staff", ItemID.NIGHTMARE_STAFF_VOLATILE,
		"Blessed Dizana's quiver", ItemID.DIZANAS_QUIVER_INFINITE,
		"Necklace of anguish (or)", ItemID.ZENYTE_NECKLACE_ORNAMENT,
		"Amulet of blood fury", ItemID.BLOOD_AMULET,
		"Soulreaper axe (o)", ItemID.SOULREAPER_AXE_ORN,
		"Echo venator bow", ItemID.VENATOR_BOW_ORNAMENT,
		"Echo boots", ItemID.ECHO_BOOTS,
		"Neitiznot faceguard", ItemID.NEITIZNOT_FACEGUARD));

	/** Items whose worn form is not the one sold: the id that carries their bonuses. */
	private static final Map<String, Integer> WORN_AS = anyCase(Map.of(
		"Bow of faerdhinen", ItemID.BOW_OF_FAERDHINEN,
		"Crystal helm", ItemID.CRYSTAL_HELMET,
		"Crystal body", ItemID.CRYSTAL_CHESTPLATE,
		"Crystal legs", ItemID.CRYSTAL_PLATELEGS,
		"Scythe of vitur", ItemID.SCYTHE_OF_VITUR,
		"Blade of saeldor", ItemID.BLADE_OF_SAELDOR,
		"Ferocious gloves", ItemID.FEROCIOUS_GLOVES,
		"Avernic treads (max)", ItemID.AVERNIC_TREADS_MAX,
		"Rada's blessing 3", ItemID.ZEAH_BLESSING_HARD));

	/** Imbued rings are not sold on the Grand Exchange, so their ids are listed here and their price is the plain ring's. */
	private static final Map<String, Integer> IMBUED = anyCase(Map.of(
		"Archers ring (i)", ItemID.NZONE_RANGER_RING,
		"Berserker ring (i)", ItemID.NZONE_BERZERKER_RING));

	/** Untradeable things that turn up in chests and gear, which the price list therefore does not name. */
	private static final Map<String, Integer> UNSOLD = anyCase(Map.ofEntries(
		Map.entry("Dizana's quiver (uncharged)", ItemID.DIZANAS_QUIVER_UNCHARGED),
		Map.entry("Dizana's quiver", ItemID.DIZANAS_QUIVER_CHARGED),
		Map.entry("Fire cape", ItemID.TZHAAR_CAPE_FIRE),
		Map.entry("Infernal cape", ItemID.INFERNAL_CAPE),
		Map.entry("Barrows gloves", ItemID.HUNDRED_GAUNTLETS_LEVEL_10),
		Map.entry("Avernic defender", ItemID.INFERNAL_DEFENDER),
		Map.entry("Book of the dead", ItemID.BOOK_OF_THE_DEAD)));

	/** The game does not capitalise these consistently. */
	private static Map<String, Integer> anyCase(Map<String, Integer> names)
	{
		Map<String, Integer> out = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		out.putAll(names);
		return out;
	}
	/** Fewer wearable items than this is not a loadout. */
	private static final int LOADOUT = 8;
	/** Map region of the Colosseum arena. */
	/** The map region of the arena; the API has no named constant for regions. */
	private static final int ARENA_REGION = 7216;
	/** The client script that draws the modifier choice; its arguments 2 to 4 are the modifiers offered. */
	/** The client script that draws the modifier choice; the API has no named constant for scripts. */
	private static final int MODIFIER_SCRIPT = 4931;
	private static final int QUIVER_SPLINTERS = 4000;

	@Inject
	private Client client;
	@Inject
	private ChatMessageManager chatMessageManager;

	@Inject
	private ClientToolbar clientToolbar;
	@Inject
	private ItemManager itemManager;
	@Inject
	private ColosseumTrackerConfig config;
	@Inject
	private SupplyWatcher supplies;
	@Inject
	private ChargeWatcher charges;
	@Inject
	private EnemyWatcher enemies;
	@Inject
	private ArenaWatcher arena;
	@Inject
	private GearWatcher gear;
	private volatile Extras.State state = new Extras.State();
	private volatile List<Setups.Setup> setups = new ArrayList<>();
	/** False if the saved setups could not be read: they are then left alone. */
	private volatile boolean keepSetups;
	private volatile Map<String, Setups.Quote> quotes = new HashMap<>();
	private volatile Map<String, Dps.Piece> pieces = new HashMap<>();
	private int priceAge;
	/** Ids of items met this session, by name, for anything the tables and price list do not know. */
	private final Map<String, Integer> seen = new ConcurrentSkipListMap<>(String.CASE_INSENSITIVE_ORDER);
	/** True once the saved setups have been read, so automatic changes cannot overwrite them. */
	private volatile boolean setupsLoaded;
	@Inject
	private ConfigManager configManager;
	@Inject
	private ClientThread clientThread;
	@Inject
	private SpriteManager spriteManager;
	/** Set when the worn items or inventory changed, so gear is read once on the next tick. */
	private boolean gearChanged = true;
	@Inject
	private Gson gson;
	@Inject
	private ScheduledExecutorService executor;

	private final List<Run> runs = new ArrayList<>();
	/** The account last seen logged in, null until then. */
	private volatile String account;
	/** True once the saved history and state have been read. */
	private volatile boolean loadedHistory;
	private RunTracker tracker;
	private RunStore store;
	private boolean canSave;
	private TrackerPanel panel;
	private NavigationButton button;

	@Provides
	ColosseumTrackerConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(ColosseumTrackerConfig.class);
	}

	@Override
	protected void startUp() throws IOException
	{
		supplies.reset();
		charges.clear();
		loadedHistory = false;
		store = new RunStore(gson, getPluginDirectory());
		tracker = new RunTracker(this::onFinished, run -> changed());
		panel = new TrackerPanel();
		panel.onEdit(this::setExcluded, this::delete);
		panel.onExport(this::export);
		panel.onNote(this::note);
		panel.onReplay(this::openReplay);
		panel.icons(this::picture);
		panel.sprites(this::sprite);
		panel.gearActions(new GearActions()
		{
			@Override
			public void saveCarried(String name)
			{
				saveSetup(name);
			}

			@Override
			public void keep(List<Setups.Setup> changed)
			{
				storeSetups(copy(changed));
			}

			@Override
			public List<String> search(String text)
			{
				return itemManager.search(text).stream().map(ItemPrice::getName).sorted().collect(Collectors.toList());
			}

			@Override
			public void reprice()
			{
				ColosseumTrackerPlugin.this.reprice();
			}
		});
		gearChanged = true;
		button = NavigationButton.builder()
			.tooltip("Colosseum Tracker")
			.icon(icon())
			.priority(7)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(button);
		executor.execute(() ->
		{
			state = store.loadState();
			List<Setups.Setup> saved = store.loadSetups();
			keepSetups = saved != null;
			setups = saved == null ? new ArrayList<>() : saved;
			setupsLoaded = keepSetups;
			gearChanged = true;
			reprice();
			List<Run> loaded = store.load();
			synchronized (runs)
			{
				runs.clear();
				canSave = loaded != null;
				if (loaded != null)
				{
					runs.addAll(loaded);
				}
				log.debug("history loaded: {} run(s), readable {}", runs.size(), canSave);
			}
			loadedHistory = true;
			refresh();
		});
	}

	@Override
	protected void shutDown()
	{
		tracker.interrupt(System.currentTimeMillis());
		clientToolbar.removeNavigation(button);
		panel = null;
	}

	private void onFinished(Run run)
	{
		supplies.charge(run, System.currentTimeMillis());
		keepRecording(run, true);
		RunStore target = store;
		long limit = config.recordingsMb() * 1024L * 1024L;
		executor.execute(() -> target.trimRecordings(limit));
		arena.clear();
		if (run.getOutcome() == Run.Outcome.DIED)
		{
			log.debug("death, hits of the wave: {}", tracker.waveHits());
			log.debug("death, attacks of the wave: {}", tracker.waveAttacks());
		}
		log.debug("run finished: {} on wave {}, supplies {} gp {}", run.getOutcome(), run.lastWaveNumber(),
			run.getSupplyGp(), run.getSupplies());
		log.debug("run finished: {} on wave {}, {}s, {} gp loot, {} fee", run.getOutcome(), run.lastWaveNumber(),
			run.durationSeconds(), run.getLootValue(), run.getDeathFee());
		String line = null;
		synchronized (runs)
		{
			if (config.chatSummary())
			{
				line = Summary.line(run, Accounts.of(new ArrayList<>(runs), account, state.getOwner()));
			}
			runs.add(run);
		}
		if (line != null)
		{
			chatMessageManager.queue(QueuedMessage.builder().type(ChatMessageType.CONSOLE).runeLiteFormattedMessage(ColorUtil.wrapWithColorTag(line, Color.YELLOW)).build());
		}
		changed();
		TrackerPanel shown = panel;
		if (shown != null && run.getOutcome() == Run.Outcome.DIED)
		{
			// the death you will want to look at is already open, with its Replay button
			long started = run.getStarted();
			SwingUtilities.invokeLater(() -> shown.open(started));
		}
	}

	/** Saves the recording of a wave that has ended, if there is one not yet saved. */
	private boolean keepRecording(Run run, boolean over)
	{
		Replay replay = arena.take(over);
		if (replay == null)
		{
			return false;
		}
		Run.Wave wave = run.getWaves().stream().filter(w -> w.getNumber() == replay.getWave()).findFirst().orElse(null);
		// the wave you died on is always kept, the others only if wanted
		boolean death = run.getOutcome() == Run.Outcome.DIED && wave == run.currentWave();
		if (wave == null || !death && !config.recordWaves())
		{
			return false;
		}
		long key = run.getStarted();
		wave.setRecording(key);
		wave.setSol(replay.sol());
		RunStore target = store;
		executor.execute(() -> target.saveWave(key, replay));
		return true;
	}

	/**
	 * Keeps the automatic setup up to date and ticks bought items off the ladders. The setup follows what you take into
	 * wave 1; before the first run it is made from whatever gear is seen first.
	 */
	private void followGear(List<Run.GearItem> carried, boolean startingRun)
	{
		if (!setupsLoaded || carried.size() < LOADOUT)
		{
			return;
		}
		List<Setups.Setup> next = copy(setups);
		boolean changed = false;
		for (Setups.Setup each : next)
		{
			changed |= Setups.tickOff(each, carried);
		}
		if (config.autoSetup())
		{
			Setups.Setup mine = next.stream().filter(s -> Setups.AUTO.equals(s.getName())).findFirst().orElse(null);
			if (mine == null)
			{
				mine = new Setups.Setup();
				mine.setName(Setups.AUTO);
				next.add(0, mine);
				mine.setItems(carried);
				changed = true;
			}
			else if (startingRun && !carried.equals(mine.getItems()))
			{
				mine.setItems(carried);
				changed = true;
			}
		}
		if (changed)
		{
			storeSetups(next);
		}
	}

	/** A copy the panel may change without touching the saved list. */
	private List<Setups.Setup> copy(List<Setups.Setup> list)
	{
		return new ArrayList<>(Arrays.asList(gson.fromJson(gson.toJson(list), Setups.Setup[].class)));
	}

	private void saveSetup(String name)
	{
		clientThread.invokeLater(() ->
		{
			List<Run.GearItem> carried = gear.carried();
			if (carried.isEmpty())
			{
				carried = state.getGear();
			}
			if (carried.isEmpty())
			{
				return;
			}
			List<Setups.Setup> next = copy(setups);
			Setups.Setup target = next.stream().filter(s -> s.getName().equals(name)).findFirst().orElse(null);
			if (target == null)
			{
				target = new Setups.Setup();
				target.setName(name);
				next.add(target);
			}
			target.setItems(carried);
			storeSetups(next);
		});
	}

	private void storeSetups(List<Setups.Setup> next)
	{
		setups = next;
		if (keepSetups)
		{
			RunStore target = store;
			executor.execute(() -> target.saveSetups(next));
		}
		reprice();
	}

	/** Looks up the current price of everything the Gear tab shows, then redraws it. */
	private void reprice()
	{
		clientThread.invokeLater(() ->
		{
			Map<String, Integer> wanted = new HashMap<>();
			Stream.concat(state.getGear().stream(), setups.stream().flatMap(s -> s.getItems().stream()))
				.forEach(item -> wanted.merge(item.getName(), item.getId(), Math::max));
			setups.forEach(s -> s.getUpgrades().forEach(u -> wanted.merge(u.getItem(), 0, Math::max)));
			Advisor.priced().forEach(name -> wanted.merge(name, 0, Math::max));
			Map<String, Setups.Quote> found = new HashMap<>();
			Map<String, Dps.Piece> worn = new HashMap<>();
			wanted.forEach((name, known) ->
			{
				int id = known > 0 ? known : idOf(name);
				found.put(name.toLowerCase(Locale.ENGLISH),
					new Setups.Quote(id, priceOf(name, id)));
				Dps.Piece piece = id > 0 ? bonuses(name, id) : null;
				if (piece != null)
				{
					worn.put(name.toLowerCase(Locale.ENGLISH), piece);
				}
			});
			pieces = worn;
			quotes = found;
			refresh();
		});
	}

	/** An item's combat bonuses from the client's item data, or null if it is not worn. */
	private Dps.Piece bonuses(String name, int id)
	{
		ItemStats stats = itemManager.getItemStats(id);
		ItemEquipmentStats e = stats == null ? null : stats.getEquipment();
		if (e == null)
		{
			return null;
		}
		Dps.Slot slot = slot(e.getSlot(), name);
		return slot == null ? null : new Dps.Piece(name, slot, e.getAstab(), e.getAslash(), e.getAcrush(), e.getArange(),
			e.getStr(), e.getRstr(), e.getAspeed(), e.isTwoHanded());
	}

	/** The client numbers worn slots; arrows are kept apart from other things in the ammunition slot. */
	private static Dps.Slot slot(int number, String name)
	{
		switch (number)
		{
			case 0:
				return Dps.Slot.HEAD;
			case 1:
				return Dps.Slot.CAPE;
			case 2:
				return Dps.Slot.NECK;
			case 3:
				return Dps.Slot.WEAPON;
			case 4:
				return Dps.Slot.BODY;
			case 5:
				return Dps.Slot.SHIELD;
			case 7:
				return Dps.Slot.LEGS;
			case 9:
				return Dps.Slot.HANDS;
			case 10:
				return Dps.Slot.FEET;
			case 12:
				return Dps.Slot.RING;
			case 13:
				{
				// arrows and bolts are what the damage model needs; anything else in the slot is ignored
				String lower = name.toLowerCase(Locale.ENGLISH);
				return lower.contains("arrow") || lower.contains("bolt") ? Dps.Slot.ARROWS : Dps.Slot.AMMO;
			}
			default:
				return null;
		}
	}

	/** The id for an item's name: assembled items from the table, otherwise the price list; 0 if neither has it. */
	/** An item's price; an imbued "(i)" item that cannot be sold is valued at the plain item, assuming it is imbued. */
	private long priceOf(String name, int id)
	{
		long price = id > 0 ? itemManager.getItemPrice(id) : 0;
		if (price <= 0 && name.toLowerCase(Locale.ENGLISH).endsWith(" (i)"))
		{
			int plain = idOf(name.substring(0, name.length() - " (i)".length()));
			price = plain > 0 ? itemManager.getItemPrice(plain) : 0;
		}
		return price;
	}

	private int idOf(String name)
	{
		for (Map<String, Integer> table : Arrays.asList(ASSEMBLED, WORN_AS, IMBUED, UNSOLD, seen))
		{
			Integer found = table.get(name);
			if (found != null)
			{
				return found;
			}
		}
		String plain = name.replace(" (or)", "").replace(" (o)", "");
		List<ItemPrice> found = itemManager.search(plain);
		// charged items are only sold uncharged, e.g. "Tonalztics of ralos (uncharged)"
		// supplies are recorded without their dose or charge number
		for (String wanted : new String[]{plain, plain + " (uncharged)", plain + "(4)", plain + "(8)"})
		{
			for (ItemPrice price : found)
			{
				if (price.getName().equalsIgnoreCase(wanted))
				{
					return price.getId();
				}
			}
		}
		return 0;
	}

	/** Puts a game sprite on a label once the client has it. */
	private void sprite(JLabel label, int id)
	{
		spriteManager.getSpriteAsync(id, 0, image ->
		{
			if (image != null)
			{
				SwingUtilities.invokeLater(() ->
				{
					label.setText(null);
					label.setIcon(new ImageIcon(ImageUtil.resizeImage(image, ICON, ICON, true)));
				});
			}
		});
	}

	/** Puts an item's picture on a label. */
	private void picture(JLabel label, String recorded)
	{
		// a weapon's charges are shown with the weapon's picture
		String name = recorded.endsWith(Charges.SUFFIX)
			? recorded.substring(0, recorded.length() - Charges.SUFFIX.length()) : recorded;
		Setups.Quote quote = quotes.get(name.toLowerCase(Locale.ENGLISH));
		int id = quote != null && quote.getId() > 0 ? quote.getId() : idOf(name);
		if (id > 0)
		{
			itemManager.getImage(id).addTo(label);
		}
	}

	private void note(long started, String text)
	{
		synchronized (runs)
		{
			for (Run run : runs)
			{
				if (run.getStarted() == started)
				{
					run.setNote(text.trim().isEmpty() ? null : text.trim());
				}
			}
		}
		changed();
	}

	private void openReplay(long started, int wave)
	{
		long found = 0;
		synchronized (runs)
		{
			for (Run run : runs)
			{
				if (run.getStarted() == started)
				{
					found = run.getWaves().stream().filter(w -> w.getNumber() == wave).mapToLong(Run.Wave::getRecording)
						.findFirst().orElse(0);
				}
			}
		}
		long key = found;
		RunStore from = store;
		TrackerPanel shownOn = panel;
		executor.execute(() ->
		{
			Replay saved = key == 0 ? null : from.loadWave(key, wave);
			if (saved == null)
			{
				// deaths recorded before every wave was kept
				Replay old = from.loadReplay(started);
				saved = old != null && old.getWave() == wave ? old : null;
			}
			Replay replay = saved;
			SwingUtilities.invokeLater(() -> shownOn.showReplay(started, wave, replay));
		});
	}

	private void saveState()
	{
		Extras.State copy = state;
		RunStore target = store;
		executor.execute(() -> target.saveState(copy));
		refresh();
	}

	/** Writes the history as CSV files in the plugin's folder and says whether that worked. */
	private void export()
	{
		List<Run> copy;
		synchronized (runs)
		{
			copy = new ArrayList<>(runs);
		}
		List<Run> mine = Accounts.of(copy, account, state.getOwner());
		RunStore target = store;
		TrackerPanel shownOn = panel;
		executor.execute(() ->
		{
			boolean done = target.export(Export.runs(mine, ZoneId.systemDefault()), Export.waves(mine));
			SwingUtilities.invokeLater(() -> shownOn.exported(done));
		});
	}

	private void setExcluded(long started, boolean excluded)
	{
		synchronized (runs)
		{
			for (Run run : runs)
			{
				if (run.getStarted() == started)
				{
					run.setExcluded(excluded);
				}
			}
		}
		changed();
	}

	private void delete(long started)
	{
		List<Long> keys = new ArrayList<>();
		keys.add(started);
		synchronized (runs)
		{
			for (Run run : runs)
			{
				if (run.getStarted() == started)
				{
					run.getWaves().stream().map(Run.Wave::getRecording).filter(k -> k != 0 && k != started)
						.distinct().forEach(keys::add);
				}
			}
			runs.removeIf(run -> run.getStarted() == started);
		}
		RunStore target = store;
		executor.execute(() -> keys.forEach(target::deleteRecordings));
		changed();
	}

	private void changed()
	{
		List<Run> copy;
		boolean save;
		synchronized (runs)
		{
			copy = new ArrayList<>(runs);
			save = canSave;
		}
		if (save)
		{
			RunStore target = store;
			executor.execute(() -> target.save(copy));
		}
		refresh();
	}

	private void refresh()
	{
		TrackerPanel target = panel;
		if (target == null)
		{
			return;
		}
		List<Run> copy;
		boolean readable;
		synchronized (runs)
		{
			copy = new ArrayList<>(runs);
			readable = canSave;
		}
		int shown = config.runsShown();
		Extras.State now = state;
		List<Run> mine = Accounts.of(copy, account, now.getOwner());
		List<Setups.Setup> kept = copy(setups);
		Map<String, Setups.Quote> prices = quotes;
		Map<String, Dps.Piece> bonuses = pieces;
		boolean protect = config.protectItem();
		boolean quivers = config.quiverAsSplinters();
		TrackerPanel.Options options = new TrackerPanel.Options(config.nextUpgrade(), config.showSpawns(),
			config.showAttackers());
		Advisor.Catalog catalog = new Advisor.Catalog()
		{
			@Override
			public boolean protectItem()
			{
				return protect;
			}

			@Override
			public Setups.Quote of(String name)
			{
				return prices.getOrDefault(name.toLowerCase(Locale.ENGLISH), UNKNOWN);
			}

			@Override
			public Dps.Piece piece(String name)
			{
				return bonuses.get(name.toLowerCase(Locale.ENGLISH));
			}
		};
		SwingUtilities.invokeLater(() ->
		{
			target.extras(now, kept, catalog);
			target.options(options);
			target.quivers(quivers);
			target.show(mine, shown, readable);
		});
	}

	private int region()
	{
		Player player = client.getLocalPlayer();
		if (player == null)
		{
			return NO_REGION;
		}
		return WorldPoint.fromLocalInstance(client, player.getLocalLocation()).getRegionID();
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		switch (event.getType())
		{
			case GAMEMESSAGE:
			case SPAM:
				break;
			default:
				return; // never react to anything another player can type
		}
		if (RunTracker.startsWave(event.getMessage()) && region() != ARENA_REGION)
		{
			log.debug("wave message outside the Colosseum (region {}), ignored", region());
			return;
		}
		if (tracker.current() != null)
		{
			arena.message(event.getMessage());
		}
		tracker.pick(client.getVarbitValue(VarbitID.COLOSSEUM_SELECTED_MODIFIER));
		Run before = tracker.current();
		int waves = before == null ? 0 : before.getWaves().size();
		boolean wasDone = before != null && before.currentWave() != null && before.currentWave().isCompleted();
		tracker.chat(event.getMessage(), System.currentTimeMillis(), client.getTickCount(),
			client.getBoostedSkillLevel(Skill.HITPOINTS));
		Run now = tracker.current();
		if (now != null && (now != before || now.getWaves().size() != waves))
		{
			if (now.getAccount() == null)
			{
				now.setAccount(account);
			}
			if (now.getGear().isEmpty())
			{
				now.setGear(gear.carried());
				now.setSetup(gear.setup());
				if (now.currentWave().getNumber() == 1)
				{
					followGear(now.getGear(), true);
				}
			}
			arena.clear();
			Run.Wave wave = now.currentWave();
			log.debug("wave {} started, hp {}, modifier {}", wave.getNumber(), wave.getHpIn(), wave.getModifier());
		}
		else if (now != null && !wasDone && now.currentWave() != null && now.currentWave().isCompleted())
		{
			Run.Wave wave = now.currentWave();
			log.debug("wave {} completed in {}s, damage taken {}, prayed {}/{}, hits: {}", wave.getNumber(), wave.getSeconds(),
				wave.getDamageTaken(), wave.getPrayedRight(), wave.getAttacks(), tracker.waveHits());
			log.debug("wave {} attacks: {}", wave.getNumber(), tracker.waveAttacks());
		}
	}

	@Subscribe
	public void onScriptPreFired(ScriptPreFired event)
	{
		if (event.getScriptId() != MODIFIER_SCRIPT || event.getScriptEvent() == null)
		{
			return;
		}
		Object[] arguments = event.getScriptEvent().getArguments();
		List<String> names = new ArrayList<>();
		for (int i = 2; i <= 4 && arguments != null && i < arguments.length; i++)
		{
			if (arguments[i] instanceof Integer)
			{
				names.add(Modifiers.name((Integer) arguments[i]));
			}
		}
		if (names.size() == 3)
		{
			log.debug("modifiers offered: {}", names);
			tracker.offer(names);
		}
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		if (event.getVarbitId() == VarbitID.COLOSSEUM_SELECTED_MODIFIER)
		{
			tracker.pick(event.getValue());
		}
	}

	@Subscribe
	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		supplies.clicked(event.getMenuOption(), event.getItemId());
	}

	@Subscribe
	public void onAnimationChanged(AnimationChanged event)
	{
		if (tracker.current() == null)
		{
			return;
		}
		if (event.getActor() instanceof NPC)
		{
			enemies.animation((NPC) event.getActor());
		}
		else if (event.getActor() == client.getLocalPlayer())
		{
			arena.yourAnimation(event.getActor().getAnimation());
			charges.animation(event.getActor().getAnimation());
		}
	}

	@Subscribe
	public void onProjectileMoved(ProjectileMoved event)
	{
		if (tracker.current() != null)
		{
			charges.projectile(event.getProjectile());
		}
	}

	@Subscribe
	public void onNpcDespawned(NpcDespawned event)
	{
		if (tracker.current() != null)
		{
			arena.gone(event.getNpc());
		}
		enemies.despawned(event.getNpc());
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		if (event.getContainerId() == InventoryID.BANK)
		{
			long cash = gear.cash(event.getItemContainer());
			if (cash != state.getCash())
			{
				Extras.State next = state.copy();
				next.setCash(cash);
				next.setCashAt(System.currentTimeMillis());
				state = next;
				saveState();
			}
		}
		else if (event.getContainerId() == InventoryID.WORN || event.getContainerId() == InventoryID.INV)
		{
			gearChanged = true;
		}
	}

	@Subscribe
	public void onHitsplatApplied(HitsplatApplied event)
	{
		if (event.getActor() == client.getLocalPlayer() && event.getHitsplat().isMine())
		{
			tracker.damage(event.getHitsplat().getAmount(), client.getTickCount());
			if (tracker.current() != null)
			{
				arena.hit(event.getHitsplat().getAmount());
			}
		}
		else if (tracker.current() != null && event.getActor() instanceof NPC && event.getHitsplat().isMine()
			&& event.getHitsplat().getAmount() > 0)
		{
			charges.dealt();
		}
	}

	/** The reward chest window has opened: read what the chest holds. */
	@Subscribe
	public void onWidgetLoaded(WidgetLoaded event)
	{
		if (event.getGroupId() != InterfaceID.COLOSSEUM_REWARD_CHEST_2 || tracker.current() == null)
		{
			return;
		}
		ItemContainer chest = client.getItemContainer(InventoryID.COLOSSEUM_REWARDS);
		if (chest == null)
		{
			log.warn("The reward chest opened but its contents could not be read");
			return;
		}
		Map<Integer, Integer> held = new LinkedHashMap<>();
		for (Item item : chest.getItems())
		{
			if (item.getId() > 0 && item.getQuantity() > 0)
			{
				held.merge(item.getId(), item.getQuantity(), Integer::sum);
			}
		}
		if (held.isEmpty())
		{
			return;
		}
		long value = 0;
		List<String> items = new ArrayList<>();
		for (Map.Entry<Integer, Integer> stack : held.entrySet())
		{
			String name = itemManager.getItemComposition(stack.getKey()).getMembersName();
			long each = itemManager.getItemPrice(stack.getKey());
			if (config.quiverAsSplinters() && name.startsWith("Dizana's quiver"))
			{
				each = (long) QUIVER_SPLINTERS * itemManager.getItemPrice(ItemID.SUNFIRESPLINTER);
			}
			value += each * stack.getValue();
			seen.put(name, stack.getKey());
			items.add(stack.getValue() + " x " + name);
		}
		log.debug("chest claimed: {} gp, {}", value, items);
		tracker.loot(value, items, System.currentTimeMillis());
	}

	@Subscribe
	public void onGraphicsObjectCreated(GraphicsObjectCreated event)
	{
		if (tracker.current() != null)
		{
			arena.graphic(event.getGraphicsObject());
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		followAccount();
		if (gearChanged && tracker.current() == null)
		{
			gearChanged = false;
			List<Run.GearItem> carried = gear.carried();
			log.debug("gear read: {} wearable item(s), armour set {}", carried.size(), gear.setup());
			// "Carried now" follows whatever you carry, however small; only an empty read (login, loading) is ignored.
			// The automatic setup still needs a full loadout, which followGear checks.
			if (!carried.isEmpty() && !carried.equals(state.getGear()))
			{
				Extras.State next = state.copy();
				next.setGear(carried);
				next.setGearAt(System.currentTimeMillis());
				gear.levels(next);
				state = next;
				saveState();
				reprice();
				followGear(carried, false);
			}
		}
		if (++priceAge >= REPRICE_TICKS)
		{
			priceAge = 0;
			reprice();
		}
		supplies.tick(tracker.current() != null);
		if (tracker.current() != null)
		{
			enemies.tick(tracker);
			arena.tick(tracker);
			Run running = tracker.current();
			if (running.currentWave() != null && keepRecording(running, running.currentWave().isCompleted()))
			{
				changed();
			}
		}
		else
		{
			enemies.clear();
		}
		tracker.hitpoints(client.getBoostedSkillLevel(Skill.HITPOINTS), client.getTickCount());
		if (tracker.current() != null)
		{
			tracker.tick(region() == ARENA_REGION, client.getTickCount(),
				System.currentTimeMillis());
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGIN_SCREEN)
		{
			tracker.interrupt(System.currentTimeMillis());
			supplies.reset();
		}
		else if (event.getGameState() == GameState.HOPPING)
		{
			supplies.reset();
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (ColosseumTrackerConfig.GROUP.equals(event.getGroup()))
		{
			refresh();
		}
	}

	/** Notes who is logged in; the first account seen also gets the runs saved before accounts were told apart. */
	private void followAccount()
	{
		long hash = client.getAccountHash();
		if (!loadedHistory || hash == -1 || String.valueOf(hash).equals(account))
		{
			return;
		}
		account = String.valueOf(hash);
		if (state.getOwner() == null)
		{
			Extras.State next = state.copy();
			next.setOwner(account);
			state = next;
			saveState();
		}
		else
		{
			refresh();
		}
	}

	/** The gold sun on the side bar button. */
	private static BufferedImage icon()
	{
		return ImageUtil.loadImageResource(ColosseumTrackerPlugin.class, "icon.png");
	}
}
