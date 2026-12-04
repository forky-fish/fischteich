package de.fischteich.schutz;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import me.lucko.fabric.api.permissions.v0.Permissions;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Einstieg: Chat-Pruefung, Befehl /schutz (Stand, neu laden, Spieler freigeben). */
public class Schutz implements ModInitializer {
	public static final Logger LOG = LoggerFactory.getLogger("Fischteich-Schutz");

	@Override
	public void onInitialize() {
		Waechter.einstellungen = Einstellungen.laden();
		ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((nachricht, spieler, art) ->
				Waechter.erlaubeChat(spieler, nachricht.signedContent()));

		CommandRegistrationCallback.EVENT.register((d, r, u) -> Durchsage.registrieren(d));
		CommandRegistrationCallback.EVENT.register((d, r, u) -> Teamhilfe.registrieren(d));
		Sprachwahl.registrieren();
		ChatKopieren.registrieren();
		Notizbuch.registrieren();
		Teleport.registrieren();
		ChatVerlauf.registrieren();
		ShopKiste.registrieren();
		Umfrage.registrieren();
		Rolle.registrieren();
		CommandRegistrationCallback.EVENT.register((d, r, u) -> Rolle.befehle(d));
		CommandRegistrationCallback.EVENT.register((d, r, u) -> Umfrage.befehle(d));
		CommandRegistrationCallback.EVENT.register((d, r, u) -> ChatVerlauf.befehle(d));
		CommandRegistrationCallback.EVENT.register((d, r, u) -> Teleport.befehle(d));
		CommandRegistrationCallback.EVENT.register((d, r, u) -> Notizbuch.befehle(d));
		if (Selbsttest.an()) CommandRegistrationCallback.EVENT.register((d, r, u) -> Selbsttest.registrieren(d));
		for (String wort : new String[]{"schutz", "antispam"}) CommandRegistrationCallback.EVENT.register((dispatcher, registry, umgebung) -> dispatcher.register(
				Commands.literal(wort)
						.requires(Permissions.require("fischteich.schutz", 2))
						.executes(ctx -> {
							ctx.getSource().sendSuccess(() -> Component.literal(stand(ctx.getSource())), false);
							return 1;
						})
						.then(Commands.literal(wort.equals("schutz") ? "neu_laden" : "reload").executes(ctx -> {
							Waechter.einstellungen = Einstellungen.laden();
							ctx.getSource().sendSuccess(() -> Component.literal(Sprache.t(ctx.getSource(), "Einstellungen neu geladen. ", "Settings reloaded. ") + stand(ctx.getSource())), true);
							return 1;
						}))
						.then(Commands.literal(wort.equals("schutz") ? "stumm" : "mute").then(Commands.argument("spieler", EntityArgument.player())
								.executes(ctx -> stumm(ctx.getSource(), EntityArgument.getPlayer(ctx, "spieler"), 300))
								.then(Commands.argument("sekunden", IntegerArgumentType.integer(10, 86400))
										.executes(ctx -> stumm(ctx.getSource(), EntityArgument.getPlayer(ctx, "spieler"),
												IntegerArgumentType.getInteger(ctx, "sekunden"))))))
						.then(Commands.literal(wort.equals("schutz") ? "frei" : "unmute").then(Commands.argument("spieler", EntityArgument.player()).executes(ctx -> {
							ServerPlayer p = EntityArgument.getPlayer(ctx, "spieler");
							Waechter.freigeben(p.getUUID());
							ctx.getSource().sendSuccess(() -> Component.literal(Sprache.t(ctx.getSource(), p.getName().getString() + " ist nicht mehr stumm.", p.getName().getString() + " is no longer muted.")), true);
							return 1;
						})))));
		LOG.info("Fischteich-Schutz geladen");
	}

	private static int stumm(net.minecraft.commands.CommandSourceStack q, ServerPlayer p, int sekunden) {
		Waechter.stummSchalten(p, sekunden);
		q.sendSuccess(() -> Component.literal(Sprache.t(q, p.getName().getString() + " ist für " + sekunden + " s stumm.", p.getName().getString() + " is muted for " + sekunden + " s.")), true);
		LOG.info("{} hat {} für {} s stumm geschaltet", q.getTextName(), p.getName().getString(), sekunden);
		return 1;
	}

	private static String stand(net.minecraft.commands.CommandSourceStack q) {
		Einstellungen e = Waechter.einstellungen;
		return Sprache.t(q,
				"Fischteich-Schutz " + (e.aktiv ? "an" : "aus") + " · Chat " + e.chatMax + "/" + e.chatSekunden + " s · Befehle "
						+ e.befehleMax + "/" + e.befehleSekunden + " s · stumm nach " + e.verstoesseBisStumm + " Verstößen für "
						+ e.stummSekunden + " s" + (e.opsAusgenommen ? " · Ops ausgenommen" : ""),
				"Fishpond protection " + (e.aktiv ? "on" : "off") + " · chat " + e.chatMax + "/" + e.chatSekunden + " s · commands "
						+ e.befehleMax + "/" + e.befehleSekunden + " s · muted after " + e.verstoesseBisStumm + " violations for "
						+ e.stummSekunden + " s" + (e.opsAusgenommen ? " · ops exempt" : ""));
	}
}
