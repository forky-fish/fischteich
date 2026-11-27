package de.fischteich.heilung;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import me.lucko.fabric.api.permissions.v0.Permissions;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Einstieg: Einstellungen laden, Heiler an Server-Takt und Start/Stopp haengen, Befehl /heilung. */
public class Heilung implements ModInitializer {
	public static final Logger LOG = LoggerFactory.getLogger("Fischteich-Heilung");

	@Override
	public void onInitialize() {
		Heiler.einstellungen = Einstellungen.laden();
		ServerLifecycleEvents.SERVER_STARTED.register(Heiler::laden);
		ServerLifecycleEvents.SERVER_STOPPING.register(Heiler::speichern);
		ServerTickEvents.END_SERVER_TICK.register(Heiler::takt);

		CommandRegistrationCallback.EVENT.register((dispatcher, registry, umgebung) -> dispatcher.register(
				Commands.literal("heilung")
						.requires(Permissions.require("fischteich.heilung", 2))
						.executes(ctx -> {
							ctx.getSource().sendSuccess(() -> Component.literal(Heiler.status()), false);
							return 1;
						})
						.then(Commands.literal("jetzt").executes(ctx -> {
							int n = Heiler.jetztHeilen();
							ctx.getSource().sendSuccess(() -> Component.literal(n + " Löcher werden jetzt geheilt."), true);
							return n;
						}))
						.then(Commands.literal("neu_laden").executes(ctx -> {
							Heiler.einstellungen = Einstellungen.laden();
							ctx.getSource().sendSuccess(() -> Component.literal("Einstellungen neu geladen. " + Heiler.status()), true);
							return 1;
						}))));
		LOG.info("Fischteich Creeper-Heilung geladen");
	}
}
