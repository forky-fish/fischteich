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

		// Deutsch: /heilung jetzt | neu_laden  ·  Englisch: /creeperheal now | reload  (/heal gehoert Essential Commands)
		for (String[] w : new String[][]{{"heilung", "jetzt", "neu_laden"}, {"creeperheal", "now", "reload"}}) {
			boolean en = w[0].equals("creeperheal");
			CommandRegistrationCallback.EVENT.register((dispatcher, registry, umgebung) -> dispatcher.register(
					Commands.literal(w[0])
							.requires(Permissions.require("fischteich.heilung", 2))
							.executes(ctx -> {
								ctx.getSource().sendSuccess(() -> Component.literal(Heiler.status(en)), false);
								return 1;
							})
							.then(Commands.literal(w[1]).executes(ctx -> {
								int n = Heiler.jetztHeilen();
								ctx.getSource().sendSuccess(() -> Component.literal(en ? n + " holes are being healed now." : n + " Löcher werden jetzt geheilt."), true);
								return n;
							}))
							.then(Commands.literal(w[2]).executes(ctx -> {
								Heiler.einstellungen = Einstellungen.laden();
								ctx.getSource().sendSuccess(() -> Component.literal((en ? "Settings reloaded. " : "Einstellungen neu geladen. ") + Heiler.status(en)), true);
								return 1;
							}))));
		}
		LOG.info("Fischteich Creeper-Heilung geladen");
	}
}
