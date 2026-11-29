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
		CommandRegistrationCallback.EVENT.register((d, r, u) -> Notizbuch.befehle(d));
		if (Selbsttest.an()) CommandRegistrationCallback.EVENT.register((d, r, u) -> Selbsttest.registrieren(d));
		for (String wort : new String[]{"schutz", "antispam"}) CommandRegistrationCallback.EVENT.register((dispatcher, registry, umgebung) -> dispatcher.register(
				Commands.literal(wort)
						.requires(Permissions.require("fischteich.schutz", 2))
						.executes(ctx -> {
							ctx.getSource().sendSuccess(() -> Component.literal(stand()), false);
							return 1;
						})
						.then(Commands.literal(wort.equals("schutz") ? "neu_laden" : "reload").executes(ctx -> {
							Waechter.einstellungen = Einstellungen.laden();
							ctx.getSource().sendSuccess(() -> Component.literal("Einstellungen neu geladen. " + stand()), true);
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

	private static String stand() {
		Einstellungen e = Waechter.einstellungen;
		return "Fischteich-Schutz " + (e.aktiv ? "an" : "aus") + " · Chat " + e.chatMax + "/" + e.chatSekunden + " s · Befehle "
				+ e.befehleMax + "/" + e.befehleSekunden + " s · stumm nach " + e.verstoesseBisStumm + " Verstößen für "
				+ e.stummSekunden + " s" + (e.opsAusgenommen ? " · Ops ausgenommen" : "");
	}
}
