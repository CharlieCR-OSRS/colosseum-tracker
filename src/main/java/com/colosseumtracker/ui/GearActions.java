package com.colosseumtracker.ui;

import com.colosseumtracker.Setups;
import java.util.List;

/** What the Gear tab asks the plugin to do. */
public interface GearActions
{
	/** Saves what you carry now as a setup of this name, replacing the items of one that already has it. */
	void saveCarried(String name);

	/** Replaces all saved setups. */
	void keep(List<Setups.Setup> setups);

	/** Names of tradeable items containing this text. */
	List<String> search(String text);

	/** Asks for current prices again. */
	void reprice();
}
