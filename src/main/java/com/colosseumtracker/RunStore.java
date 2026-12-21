package com.colosseumtracker;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.StandardCopyOption;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.io.Reader;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.util.Filepath;

/** The run history, kept as one JSON file in the plugin's own folder. Nothing leaves the computer. */
@Slf4j
class RunStore
{
	private static final String FILE = "runs.json";

	private final Gson gson;
	private final Filepath folder;

	RunStore(Gson gson, Filepath folder)
	{
		this.gson = gson;
		this.folder = folder;
	}

	synchronized Extras.State loadState()
	{
		Extras.State state = object("state.json", Extras.State.class);
		return state == null ? new Extras.State() : state;
	}

	/** @return the saved setups, empty if there are none, or null if the file cannot be read */
	synchronized List<Setups.Setup> loadSetups()
	{
		if (!folder.joinSegment("setups.json").exists())
		{
			return new ArrayList<>();
		}
		Setups.Setup[] saved = object("setups.json", Setups.Setup[].class);
		return saved == null ? null : new ArrayList<>(Arrays.asList(saved));
	}

	synchronized void saveSetups(List<Setups.Setup> setups)
	{
		put(folder, "setups.json", setups);
	}

	synchronized void saveState(Extras.State state)
	{
		put(folder, "state.json", state);
	}

	synchronized Replay loadReplay(long started)
	{
		Filepath file = folder.joinSegment("replays").joinSegment(started + ".json");
		return file.exists() ? read(file, Replay.class) : null;
	}

	/** Each recorded wave has its own compressed file. */
	synchronized Replay loadWave(long key, int wave)
	{
		Filepath file = recordings(key).joinSegment(wave + ".json.gz");
		if (!file.exists())
		{
			return null;
		}
		try (Reader reader = new InputStreamReader(new GZIPInputStream(file.openInputStream()), StandardCharsets.UTF_8))
		{
			return gson.fromJson(reader, Replay.class);
		}
		catch (IOException | RuntimeException ex)
		{
			log.warn("Could not read {}", file, ex);
			return null;
		}
	}

	synchronized void saveWave(long key, Replay replay)
	{
		try
		{
			Filepath into = recordings(key);
			into.createDirectories();
			Filepath file = into.joinSegment(replay.getWave() + ".json.gz");
			try (Writer writer = new OutputStreamWriter(new GZIPOutputStream(file.openOutputStream()), StandardCharsets.UTF_8))
			{
				gson.toJson(replay, writer);
			}
		}
		catch (IOException ex)
		{
			log.warn("Could not save the recording of wave {}", replay.getWave(), ex);
		}
	}

	/**
	 * Keeps the recordings within a size: the oldest runs' recordings are removed first, and the run list itself is
	 * never touched. A run whose recording is gone simply has no replay.
	 */
	synchronized void trimRecordings(long maxBytes)
	{
		Filepath root = folder.joinSegment("replays");
		if (!root.exists())
		{
			return;
		}
		try
		{
			List<Filepath> entries;
			try (java.util.stream.Stream<Filepath> found = root.walk(1))
			{
				entries = found.filter(each -> !each.equals(root)).collect(java.util.stream.Collectors.toList());
			}
			long total = 0;
			java.util.Map<Filepath, Long> sizes = new java.util.HashMap<>();
			for (Filepath each : entries)
			{
				long size = sizeOf(each);
				sizes.put(each, size);
				total += size;
			}
			// names start with the time the run began, so the lowest number is the oldest
			entries.sort((a, b) -> Long.compare(startOf(a), startOf(b)));
			for (Filepath each : entries)
			{
				if (total <= maxBytes)
				{
					break;
				}
				each.deleteRecursively();
				total -= sizes.get(each);
			}
		}
		catch (IOException ex)
		{
			log.warn("Could not trim the recordings", ex);
		}
	}

	private static long sizeOf(Filepath path) throws IOException
	{
		if (path.isFile())
		{
			return path.size();
		}
		long total = 0;
		try (java.util.stream.Stream<Filepath> all = path.walk())
		{
			for (Filepath each : (Iterable<Filepath>) all::iterator)
			{
				if (each.isFile())
				{
					total += each.size();
				}
			}
		}
		return total;
	}

	private static long startOf(Filepath path)
	{
		String name = path.getFileName().replace(".json", "");
		try
		{
			return Long.parseLong(name);
		}
		catch (NumberFormatException ex)
		{
			return Long.MAX_VALUE; // not ours: never the first to go
		}
	}

	/** Removes everything recorded under a key. */
	synchronized void deleteRecordings(long key)
	{
		try
		{
			if (recordings(key).exists())
			{
				recordings(key).deleteRecursively();
			}
			folder.joinSegment("replays").joinSegment(key + ".json").deleteIfExists();
		}
		catch (IOException ex)
		{
			log.warn("Could not delete recordings", ex);
		}
	}

	private Filepath recordings(long key)
	{
		return folder.joinSegment("replays").joinSegment(Long.toString(key));
	}

	private <T> T object(String name, Class<T> type)
	{
		Filepath file = folder.joinSegment(name);
		return file.exists() ? read(file, type) : null;
	}

	private <T> T read(Filepath file, Class<T> type)
	{
		try (Reader reader = file.openReader())
		{
			return gson.fromJson(reader, type);
		}
		catch (IOException | RuntimeException ex)
		{
			log.warn("Could not read {}", file, ex);
			return null;
		}
	}

	private void put(Filepath in, String name, Object value)
	{
		try
		{
			in.createDirectories();
			try (Writer writer = in.joinSegment(name).openWriter())
			{
				gson.toJson(value, writer);
			}
		}
		catch (IOException ex)
		{
			log.warn("Could not save {}", name, ex);
		}
	}

	synchronized List<Run> load()
	{
		Filepath file = folder.joinSegment(FILE);
		if (!file.exists())
		{
			return new ArrayList<>();
		}
		return read(file);
	}

	private List<Run> read(Filepath file)
	{
		try (Reader reader = file.openReader())
		{
			List<Run> runs = gson.fromJson(reader, new TypeToken<ArrayList<Run>>()
			{
			}.getType());
			return runs == null ? new ArrayList<>() : runs;
		}
		catch (IOException | RuntimeException ex)
		{
			log.warn("Could not read {}; it is left untouched", file, ex);
			return null;
		}
	}

	/** Writes the two tables to the plugin folder's "export" folder. */
	synchronized boolean export(String runs, String waves)
	{
		try
		{
			Filepath out = folder.joinSegment("export");
			out.createDirectories();
			write(out.joinSegment("runs.csv"), runs);
			write(out.joinSegment("waves.csv"), waves);
			return true;
		}
		catch (IOException ex)
		{
			log.warn("Could not export the history", ex);
			return false;
		}
	}

	private static void write(Filepath file, String text) throws IOException
	{
		try (Writer writer = file.openWriter())
		{
			writer.write(text);
		}
	}

	/** Before the first save of each day, copies the history as it stood, and keeps the last few copies. */
	private void backUp()
	{
		Filepath current = folder.joinSegment(FILE);
		if (!current.exists())
		{
			return;
		}
		try
		{
			Filepath into = folder.joinSegment("backups");
			Filepath today = into.joinSegment(Backups.nameFor(java.time.LocalDate.now()));
			if (!today.exists())
			{
				into.createDirectories();
				current.copyTo(today);
			}
			List<String> names = new ArrayList<>();
			try (java.util.stream.Stream<Filepath> found = into.walk(1))
			{
				found.filter(Filepath::isFile).forEach(each -> names.add(each.getFileName()));
			}
			for (String old : Backups.stale(names))
			{
				into.joinSegment(old).deleteIfExists();
			}
		}
		catch (IOException | RuntimeException ex)
		{
			log.warn("Could not back up the run history", ex);
		}
	}

	synchronized boolean save(List<Run> runs)
	{
		try
		{
			folder.createDirectories();
			backUp();
			// write beside the file and move over it, so a crash cannot leave half a history
			Filepath next = folder.joinSegment(FILE + ".new");
			try (Writer writer = next.openWriter())
			{
				gson.toJson(runs, writer);
			}
			next.moveTo(folder.joinSegment(FILE), StandardCopyOption.REPLACE_EXISTING);
			return true;
		}
		catch (IOException ex)
		{
			log.warn("Could not save the run history", ex);
			return false;
		}
	}
}
