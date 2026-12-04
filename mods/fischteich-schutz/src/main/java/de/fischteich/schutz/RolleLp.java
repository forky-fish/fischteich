package de.fischteich.schutz;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.NodeType;
import net.luckperms.api.node.types.InheritanceNode;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Alles, was LuckPerms direkt anfasst (eigene Klasse: wird nur geladen, wenn LuckPerms da ist).
 * Rollen von oben nach unten: owner > admin > moderator > (keine = Spieler).
 */
final class RolleLp {
	private RolleLp() {}

	static final List<String> ROLLEN = List.of("owner", "admin", "moderator");

	private static LuckPerms lp() {
		return LuckPermsProvider.get();
	}

	/** Rang: owner 3, admin 2, moderator 1, Spieler 0. */
	static int rang(String rolle) {
		int i = ROLLEN.indexOf(rolle);
		return i < 0 ? 0 : ROLLEN.size() - i;
	}

	/** Hoechste Rolle, die der Spieler gerade wirklich hat (auch geerbt), oder "spieler". */
	static CompletableFuture<String> rolle(UUID id) {
		return lp().getUserManager().loadUser(id).thenApply(RolleLp::hoechste);
	}

	private static String hoechste(User u) {
		List<String> namen = new ArrayList<>();
		for (var g : u.getInheritedGroups(u.getQueryOptions())) namen.add(g.getName());
		for (String r : ROLLEN) if (namen.contains(r)) return r;
		return "spieler";
	}

	/**
	 * Eine Rolle tiefer: alle direkten (dauerhaften) Rollen ueber dem Ziel entfernen, Ziel als vorlaeufige Rolle dazu
	 * (laeuft bei LuckPerms selbst ab, falls der Mod einmal nicht zurueckschaltet). Liefert die entfernten Rollen.
	 */
	static CompletableFuture<List<String>> runter(UUID id, String ziel, long minuten) {
		return lp().getUserManager().loadUser(id).thenCompose(u -> {
			List<String> weg = new ArrayList<>();
			for (InheritanceNode n : u.getNodes(NodeType.INHERITANCE)) {
				if (n.hasExpiry() || !ROLLEN.contains(n.getGroupName())) continue;
				if (rang(n.getGroupName()) > rang(ziel)) {
					u.data().remove(n);
					weg.add(n.getGroupName());
				}
			}
			vorlaeufigSetzen(u, ziel, minuten);
			return lp().getUserManager().saveUser(u).thenApply(x -> weg);
		});
	}

	/** Verlaengern: vorlaeufige Rolle neu mit voller Dauer. */
	static CompletableFuture<Void> verlaengern(UUID id, String ziel, long minuten) {
		return lp().getUserManager().loadUser(id).thenCompose(u -> {
			vorlaeufigSetzen(u, ziel, minuten);
			return lp().getUserManager().saveUser(u);
		});
	}

	/** Zurueck: vorlaeufige Rolle weg, entfernte Rollen wieder dauerhaft dazu. */
	static CompletableFuture<Void> zurueck(UUID id, String ziel, List<String> weg) {
		return lp().getUserManager().loadUser(id).thenCompose(u -> {
			entfernenVorlaeufig(u, ziel);
			for (String g : weg) u.data().add(InheritanceNode.builder(g).build());
			return lp().getUserManager().saveUser(u);
		});
	}

	private static void vorlaeufigSetzen(User u, String ziel, long minuten) {
		entfernenVorlaeufig(u, ziel);
		if (!ROLLEN.contains(ziel)) return;   // "spieler" = keine Rolle
		u.data().add(InheritanceNode.builder(ziel).expiry(Duration.ofMinutes(minuten)).build());
	}

	private static void entfernenVorlaeufig(User u, String ziel) {
		for (InheritanceNode n : u.getNodes(NodeType.INHERITANCE))
			if (n.hasExpiry() && n.getGroupName().equals(ziel)) u.data().remove(n);
	}
}
