package com.brainoffvm;

import java.util.ArrayList;
import java.util.List;
import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;
import net.runelite.client.plugins.Plugin;

/** Launches a RuneLite developer client with the plugin loaded ({@code ./gradlew play}). */
public class BrainOffVmPluginTest
{
	@SuppressWarnings("unchecked")
	public static void main(String[] args) throws Exception
	{
		List<Class<? extends Plugin>> plugins = new ArrayList<>(List.of(BrainOffVmPlugin.class, BeastRangePlugin.class));
		try
		{
			plugins.add(Class.forName("com.pluginwatch.PluginWatchPlugin").asSubclass(Plugin.class));
		}
		catch (ClassNotFoundException e)
		{
			// Only there when the PluginWatch project has been built.
		}
		ExternalPluginManager.loadBuiltin(plugins.toArray(new Class[0]));
		((ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger("com.brainoffvm")).setLevel(ch.qos.logback.classic.Level.DEBUG);
		RuneLite.main(args);
	}
}
