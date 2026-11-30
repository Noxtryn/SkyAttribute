package dev.skyattribute.dump;

import com.mojang.serialization.JsonOps;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.RegistryOps;

import java.util.Locale;
import java.util.Optional;

/** Hilfen, um Texte für Dumps lesbar und verlustarm aufzuschreiben. */
public final class TextFormat {
	private TextFormat() {}

	/**
	 * Text mit §-Codes, aus den Stilen der Komponente zusammengesetzt (so wie Hypixel ihn alt schreibt).
	 * §-Codes, die schon im Text stehen (Teams, Scoreboard), bleiben erhalten.
	 */
	public static String legacy(Component c) {
		if (c == null) return "";
		StringBuilder sb = new StringBuilder();
		c.visit((style, text) -> {
			if (!text.isEmpty()) {
				sb.append(codes(style)).append(text);
			}
			return Optional.empty();
		}, Style.EMPTY);
		return sb.toString();
	}

	private static String codes(Style s) {
		StringBuilder sb = new StringBuilder();
		TextColor color = s.getColor();
		if (color != null) {
			String name = color.serialize();
			ChatFormatting named = null;
			for (ChatFormatting f : ChatFormatting.values()) {
				if (f.name().toLowerCase(Locale.ROOT).equals(name)) {
					named = f;
					break;
				}
			}
			sb.append(named != null ? named.toString() : "§[" + name + "]");
		} else {
			sb.append(ChatFormatting.RESET);
		}
		if (s.isObfuscated()) sb.append(ChatFormatting.OBFUSCATED);
		if (s.isBold()) sb.append(ChatFormatting.BOLD);
		if (s.isStrikethrough()) sb.append(ChatFormatting.STRIKETHROUGH);
		if (s.isUnderlined()) sb.append(ChatFormatting.UNDERLINE);
		if (s.isItalic()) sb.append(ChatFormatting.ITALIC);
		return sb.toString();
	}

	/**
	 * Macht Sonderzeichen sichtbar: alles außer druckbarem ASCII und § wird zu {U+XXXX}.
	 * So sieht man Emoji-Ersatzzeichen, Leerzeichen-Varianten und Steuerzeichen.
	 */
	public static String visible(String s) {
		if (s == null) return "";
		StringBuilder sb = new StringBuilder(s.length() + 16);
		s.codePoints().forEach(cp -> {
			if ((cp >= 0x20 && cp < 0x7F) || cp == '§') {
				sb.appendCodePoint(cp);
			} else {
				sb.append(String.format(Locale.ROOT, "{U+%04X}", cp));
			}
		});
		return sb.toString();
	}

	/** Komponente als JSON (vollständig, mit Farben, Hover und Klick). Null, wenn nicht kodierbar. */
	public static String json(Component c, HolderLookup.Provider registries) {
		if (c == null) return null;
		try {
			var ops = registries != null ? RegistryOps.create(JsonOps.INSTANCE, registries) : JsonOps.INSTANCE;
			return ComponentSerialization.CODEC.encodeStart(ops, c).result().map(Object::toString).orElse(null);
		} catch (Exception e) {
			return null;
		}
	}

	/** Für Dateinamen: nur Buchstaben, Ziffern, '-' und '_'. */
	public static String fileSafe(String s, int maxLen) {
		String clean = ChatFormatting.stripFormatting(s == null ? "" : s)
				.replaceAll("[^A-Za-z0-9_-]+", "_")
				.replaceAll("_+", "_")
				.replaceAll("^_|_$", "");
		if (clean.isEmpty()) clean = "unnamed";
		return clean.length() > maxLen ? clean.substring(0, maxLen) : clean;
	}
}
