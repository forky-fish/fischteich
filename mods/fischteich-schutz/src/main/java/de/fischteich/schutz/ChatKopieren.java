package de.fischteich.schutz;

import net.fabricmc.fabric.api.message.v1.ServerMessageDecoratorEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

/**
 * Klick auf eine Chat-Nachricht kopiert ihren Text (ohne Namen) in die Zwischenablage.
 * Laeuft als letzter Schritt (STYLING), also nach Styled Chat: Icons sind dann schon ersetzt.
 * Teile mit eigenem Klick (Links, :item:) behalten ihren Klick.
 */
public final class ChatKopieren {
	private static final Component HINWEIS = Component.literal("Klicken: Text kopieren · Click: copy text").withStyle(ChatFormatting.GRAY);

	private ChatKopieren() {}

	public static void registrieren() {
		ServerMessageDecoratorEvent.EVENT.register(ServerMessageDecoratorEvent.STYLING_PHASE, (spieler, nachricht) -> {
			if (!Waechter.einstellungen.chatKopieren) return nachricht;
			return mitKopieren(nachricht);
		});
	}

	public static Component mitKopieren(Component nachricht) {
		String text = nachricht.getString();
		if (text.isBlank()) return nachricht;
		return Component.empty().append(nachricht).withStyle(st -> st
				.withClickEvent(new ClickEvent.CopyToClipboard(text))
				.withHoverEvent(new HoverEvent.ShowText(HINWEIS)));
	}
}
