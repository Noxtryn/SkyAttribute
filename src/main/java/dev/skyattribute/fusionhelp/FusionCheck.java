package dev.skyattribute.fusionhelp;

import dev.skyattribute.data.Shard;

import java.util.ArrayList;
import java.util.List;

/**
 * Abgleich mit den Daten: Zeigt die Maschine für ein Paar andere Ergebnisse, Mengen oder einen anderen Verbrauch als unsere
 * Daten, gibt es je Unterschied eine Zeile (für den learn-Ordner und das kleine "?" im Panel). So prüfen wir die Annahmen
 * zu A + A, Chameleon und den Ergebnis-Mengen. Ohne Minecraft.
 */
public final class FusionCheck {
	/** Ein Ergebnis mit Menge je Fusion (0 = Menge nicht lesbar). */
	public record Out(Shard result, int amount) {}

	private FusionCheck() {}

	/**
	 * @param shownA   Verbrauch von A je Fusion laut Menü (0 = nicht lesbar)
	 * @param shownB   Verbrauch von B je Fusion laut Menü (0 = nicht lesbar)
	 * @param shown    Ergebnisse laut Menü (höchstens drei)
	 * @param data     Ergebnisse laut Daten
	 */
	public static List<String> compare(Shard a, Shard b, int shownA, int shownB, List<Out> shown, List<Out> data) {
		List<String> out = new ArrayList<>();
		if (shownA > 0 && shownA != a.fuseAmount()) out.add("consumes " + shownA + " " + a.name() + " per fusion (data " + a.fuseAmount() + ")");
		if (!a.equals(b) && shownB > 0 && shownB != b.fuseAmount()) {
			out.add("consumes " + shownB + " " + b.name() + " per fusion (data " + b.fuseAmount() + ")");
		}
		for (Out s : shown) {
			Out d = find(data, s.result());
			if (d == null) out.add("shows " + s.result().name() + " (not in data)");
			else if (s.amount() > 0 && d.amount() > 0 && s.amount() != d.amount()) {
				out.add("gives " + s.amount() + " " + s.result().name() + " (data " + d.amount() + ")");
			}
		}
		// die Maschine zeigt höchstens drei: fehlt eins aus den Daten, obwohl Platz war, ist das eine Abweichung
		if (shown.size() < 3) {
			for (Out d : data) if (find(shown, d.result()) == null) out.add("data lists " + d.result().name() + ", machine does not show it");
		}
		return out;
	}

	private static Out find(List<Out> l, Shard s) {
		for (Out o : l) if (o.result().equals(s)) return o;
		return null;
	}
}
