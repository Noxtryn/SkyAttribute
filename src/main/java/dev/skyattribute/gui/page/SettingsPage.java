package dev.skyattribute.gui.page;

import dev.skyattribute.SkyAttribute;
import dev.skyattribute.config.Settings;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.gui.DashboardPage;
import dev.skyattribute.input.SkyAttributeKeys;
import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Theme;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.widget.Badge;
import dev.skyattribute.ui.widget.Button;
import dev.skyattribute.ui.widget.Card;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.Label;
import dev.skyattribute.ui.widget.ListRow;
import dev.skyattribute.ui.widget.Panel;
import dev.skyattribute.ui.widget.Segmented;
import dev.skyattribute.ui.widget.IconButton;
import dev.skyattribute.ui.widget.SettingRow;
import dev.skyattribute.ui.widget.Slider;
import dev.skyattribute.ui.widget.Swatches;
import dev.skyattribute.ui.widget.Tabs;
import dev.skyattribute.ui.widget.TextField;
import dev.skyattribute.ui.widget.Toggle;
import dev.skyattribute.ui.widget.Widget;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Einstellungen (Zahnrad): Appearance, General, About. Jede Änderung wird sofort gespeichert und live angewandt. */
public final class SettingsPage extends Page {
	private static final String[] TABS = {"Appearance", "General", "Playstyle", "Assistant", "Fusion", "About"};
	private final Tabs tabs;
	private final Consumer<DashboardPage> navigate;
	private int tab;
	private final List<Card> cards = new ArrayList<>();
	private final List<List<Widget>> cardRows = new ArrayList<>();
	/** Gleicht Bedienelemente mit den Einstellungen ab (falls sie anderswo geändert wurden, z. B. Seitenleisten-Knopf). */
	private final List<Runnable> sync = new ArrayList<>();
	/** Redesign R6: one search over every setting of every tab, "Changed" (only what differs from the start), reset per entry. */
	private final TextField search = TextField.search("Search settings…");
	private final Button changed = new Button("Changed", Button.Style.PLAIN);
	private String query = "";
	private boolean onlyChanged;

	public SettingsPage(Ctx ctx, Consumer<DashboardPage> navigate) {
		super(ctx);
		this.navigate = navigate;
		tabs = add(new Tabs(TABS, 0, i -> {
			ctx.focus(null);
			tab = i;
			build();
			requestLayout();
		}));
		search.onChange(q -> {
			query = q == null ? "" : q.strip();
			build();
			requestLayout();
		});
		changed.tooltip = "Only what you changed from the start";
		changed.onClick(() -> {
			onlyChanged = !onlyChanged;
			build();
			requestLayout();
		});
		build();
	}

	@Override
	public String subtitle() {
		return "Appearance and behaviour";
	}

	// ------------------------------------------------------------------ Inhalt

	private void build() {
		children.clear();
		children.add(search);
		children.add(changed);
		children.add(tabs);
		cards.clear();
		cardRows.clear();
		sync.clear();
		changed.label(onlyChanged ? "Changed ✓" : "Changed");
		if (!query.isEmpty() || onlyChanged) {
			tabs.visible = false;
			results();
			return;
		}
		tabs.visible = Settings.get().expertMode;
		if (!Settings.get().expertMode) {
			simple();
			return;
		}
		switch (tab) {
			case 0 -> appearance();
			case 2 -> playstyle();
			case 1 -> general();
			case 3 -> assistant();
			case 4 -> fusion();
			default -> about();
		}
	}

	/** Einfach-Modus: eine Seite, höchstens zehn Schalter. "Expert mode" zeigt alle Reiter wie bisher. */
	private void simple() {
		Settings s = Settings.get();
		seenCloud = dev.skyattribute.gui.CloudRuntime.revision();
		Card c = card("Settings");
		row(c, new SettingRow("Expert mode", "Shows every page and every setting", new Toggle(s.expertMode, v -> {
			s.expertMode = v;
			Settings.changed();
		})));
		String[] themeNames = new String[Theme.ALL.length];
		int themeSel = 0;
		for (int i = 0; i < Theme.ALL.length; i++) {
			themeNames[i] = Theme.ALL[i].label();
			if (Theme.ALL[i].id().equals(s.theme)) themeSel = i;
		}
		if (!dev.skyattribute.ui.SkyGlassLook.present()) {
			row(c, new SettingRow("Theme", null, new Segmented(themeNames, themeSel, i -> {
				s.theme = Theme.ALL[i].id();
				Settings.changed();
			})));
		}
		String[] sizes = {Settings.SIZE_SMALL, Settings.SIZE_NORMAL, Settings.SIZE_LARGE};
		row(c, new SettingRow("Size", null, new Segmented(new String[] {"Small", "Normal", "Large"}, indexOf(sizes, s.size), i -> {
			s.size = sizes[i];
			Settings.changed();
		})));
		boolean avail = dev.skyattribute.gui.CloudRuntime.available();
		Toggle online = new Toggle(avail && dev.skyattribute.gui.CloudRuntime.ON.equals(s.onlineModel), v -> {
			if (v) {
				ctx.overlays.open(new dev.skyattribute.ui.overlay.DialogOverlay("Use Claude?", ONLINE_CONSENT, "Allow", false, () -> {
					s.onlineModel = dev.skyattribute.gui.CloudRuntime.ON;
					Settings.changed();
					dev.skyattribute.gui.CloudRuntime.refresh();
				}));
			} else {
				s.onlineModel = dev.skyattribute.gui.CloudRuntime.OFF;
				Settings.changed();
			}
			build();
			requestLayout();
		});
		online.enabled = avail;
		row(c, new SettingRow("Claude", dev.skyattribute.gui.CloudRuntime.stateLine(), online));
		String[] langs = {"auto", "de", "en"};
		row(c, new SettingRow("Assistant language", null, new Segmented(new String[] {"Auto", "Deutsch", "English"}, indexOf(langs, s.assistantLang), i -> {
			s.assistantLang = langs[i];
			Settings.changed();
		})));
		row(c, new SettingRow("HUD", "The small card in the game", new Toggle(s.hudEnabled, v -> {
			s.hudEnabled = v;
			Settings.changed();
		})));
		row(c, new SettingRow("Way as a line", "Key J shows the way to what you need", new Toggle(s.guideLine, v -> {
			s.guideLine = v;
			Settings.changed();
		})));
		row(c, new SettingRow("Mark the mobs you need", "Only mobs you can see, only while you still need them", new Toggle(s.guideMarks, v -> {
			s.guideMarks = v;
			Settings.changed();
		})));
		row(c, new SettingRow("Way for", "Teleport: the shortest way through the air (Aspect of the End)",
				new Segmented(new String[] {"Walking", "Teleport"}, Settings.GUIDE_TELEPORT.equals(s.guideMode) ? 1 : 0, i -> {
					s.guideMode = i == 1 ? Settings.GUIDE_TELEPORT : Settings.GUIDE_WALK;
					Settings.changed();
				})));
		row(c, new SettingRow("Fusion helper", "A panel next to the Fusion Machine", new Toggle(s.fusionPanel, v -> {
			s.fusionPanel = v;
			Settings.changed();
		})));
	}

	/** Expert mode, Reiter General: die Führung im Einzelnen. */
	private void guideCard() {
		Settings s = Settings.get();
		Card g = card("Guide (key J)");
		row(g, new SettingRow("Way for", "Walking: steps, jumps over gaps, ladders. Teleport: shortest way through open space",
				new Segmented(new String[] {"Walking", "Teleport"}, Settings.GUIDE_TELEPORT.equals(s.guideMode) ? 1 : 0, i -> {
					s.guideMode = i == 1 ? Settings.GUIDE_TELEPORT : Settings.GUIDE_WALK;
					Settings.changed();
				})));
		row(g, new SettingRow("Way as a line", "Off: only arrow and distance on the HUD", new Toggle(s.guideLine, v -> {
			s.guideLine = v;
			Settings.changed();
		})));
		row(g, new SettingRow("Mark the mobs you need", "Outline in the accent colour; only visible mobs, only while the shard is missing",
				new Toggle(s.guideMarks, v -> {
					s.guideMarks = v;
					Settings.changed();
				})));
		row(g, new SettingRow("Lead to full traps", "When the game says a trap is full on this island, the key leads there first (it only shows the way)",
				new Toggle(s.guideTraps, v -> {
					s.guideTraps = v;
					Settings.changed();
				})));
		row(g, new SettingRow("Search time per tick", "More finds long ways faster; less keeps every frame light",
				new Segmented(new String[] {"1 ms", "2 ms", "4 ms"}, s.guideBudgetMs >= 4 ? 2 : s.guideBudgetMs >= 2 ? 1 : 0, i -> {
					s.guideBudgetMs = i == 0 ? 1 : i == 1 ? 2 : 4;
					Settings.changed();
				})));
		row(g, new SettingRow("Expert mode", "Off: the simple dashboard for new players", new Toggle(s.expertMode, v -> {
			s.expertMode = v;
			Settings.changed();
		})));
	}

	/**
	 * The search: every setting whose name, note, page or group holds the words (or, with "Changed", every one that differs from the
	 * start), grouped by page, each with its control - it acts at once, so what you set is what you see - and "↺" back to the start.
	 */
	@SuppressWarnings("unchecked")
	private void results() {
		String[] words = query.toLowerCase(java.util.Locale.ROOT).split("\\s+");
		java.util.Map<String, Card> byPage = new java.util.LinkedHashMap<>();
		int found = 0;
		for (java.util.Map<String, Object> e : dev.skyattribute.compat.SettingsExport.list()) {
			Object now = ((java.util.function.Supplier<Object>) e.get("get")).get(), def = e.get("default");
			boolean differs = def != null && !sameValue(now, def);
			if (onlyChanged && !differs) continue;
			String hay = (e.get("label") + " " + e.getOrDefault("hint", "") + " " + e.get("page") + " " + e.get("group")).toLowerCase(java.util.Locale.ROOT);
			boolean all = true;
			for (String w : words) if (!w.isEmpty() && !hay.contains(w)) all = false;
			if (!all) continue;
			Card c = byPage.computeIfAbsent((String) e.get("page"), this::card);
			row(c, new SettingRow((String) e.get("label"), (String) e.get("hint"), control(e, now, def, differs)));
			found++;
		}
		if (found == 0) {
			Card none = card(onlyChanged && query.isEmpty() ? "Nothing changed" : "Nothing found");
			row(none, new Label(onlyChanged && query.isEmpty() ? "Every setting is as it was at the start." : "No setting matches \"" + query
					+ "\". Try one word, like \"hud\" or \"title\".", Typo.Role.MUTED).wrap());
		}
		if (onlyChanged && found > 0) {
			final int count = found;
			Card all = card("All of them");
			Button reset = new Button("Reset all " + count, Button.Style.PLAIN);
			reset.onClick(() -> ctx.overlays.open(new dev.skyattribute.ui.overlay.DialogOverlay("Reset " + count + " settings?",
					"They go back to how they were at the start. Your plans and data stay.", "Reset", true, () -> {
						for (java.util.Map<String, Object> e : dev.skyattribute.compat.SettingsExport.list()) {
							Object d = e.get("default");
							if (d != null) ((java.util.function.Consumer<Object>) e.get("set")).accept(d);
						}
						Settings.changed();
						build();
						requestLayout();
					})));
			row(all, new SettingRow("Back to the start", "Every setting listed above", new Fixed(reset, Math.max(90, reset.preferredWidth()))));
		}
	}

	private static boolean sameValue(Object a, Object b) {
		if (a instanceof Number x && b instanceof Number y) return Math.abs(x.doubleValue() - y.doubleValue()) < 1e-9;
		return java.util.Objects.equals(a, b);
	}

	/** The control of one entry; with "↺" next to it when it differs from the start. */
	@SuppressWarnings("unchecked")
	private Widget control(java.util.Map<String, Object> e, Object now, Object def, boolean differs) {
		java.util.function.Consumer<Object> set = (java.util.function.Consumer<Object>) e.get("set");
		Runnable done = () -> {
			Settings.changed();
			build();
			requestLayout();
		};
		Widget w;
		switch ((String) e.get("kind")) {
			case "toggle" -> w = new Toggle(Boolean.TRUE.equals(now), v -> {
				set.accept(v);
				done.run();
			});
			case "choice" -> {
				java.util.List<String> opts = (java.util.List<String>) e.get("options");
				String[] o = opts.toArray(String[]::new);
				int sel = Math.max(0, opts.indexOf(String.valueOf(now)));
				java.util.function.IntConsumer pick = i -> {
					set.accept(o[i]);
					done.run();
				};
				w = o.length <= 3 ? new Segmented(o, sel, pick) : new Fixed(new dev.skyattribute.ui.widget.Dropdown(o, sel, pick), 130);
			}
			case "slider" -> w = new Fixed(new Slider(((Number) e.get("min")).doubleValue(), ((Number) e.get("max")).doubleValue(),
					((Number) e.get("step")).doubleValue(), now instanceof Number n ? n.doubleValue() : 0, v -> {
						set.accept(v);
						Settings.changed();
					}), 120);
			default -> w = new Label("", Typo.Role.MUTED);
		}
		if (!differs) return w;
		IconButton back = new IconButton(Icon.RESET, "Back to the start");
		back.onClick(() -> {
			set.accept(def);
			done.run();
		});
		return new WithReset(w, back);
	}

	/** A control and its "↺" button side by side. */
	private static final class WithReset extends Panel {
		private final Widget control, reset;

		WithReset(Widget control, Widget reset) {
			this.control = add(control);
			this.reset = add(reset);
		}

		@Override
		public int preferredWidth() {
			return control.preferredWidth() + Ui.S4 + Ui.CONTROL_H;
		}

		@Override
		public int preferredHeight() {
			return Math.max(control.preferredHeight(), Ui.CONTROL_H);
		}

		@Override
		protected void layout() {
			int cw = control.preferredWidth();
			reset.bounds(new Rect(b.right() - Ui.CONTROL_H, b.y() + (b.h() - Ui.CONTROL_H) / 2, Ui.CONTROL_H, Ui.CONTROL_H));
			control.bounds(new Rect(reset.bounds().x() - Ui.S4 - cw, b.y(), cw, b.h()));
		}
	}

	private Card card(String title) {
		Card c = add(new Card(title));
		cards.add(c);
		cardRows.add(new ArrayList<>());
		return c;
	}

	private void row(Card c, Widget w) {
		c.add(w);
		cardRows.get(cards.indexOf(c)).add(w);
	}

	private void appearance() {
		Settings s = Settings.get();
		if (dev.skyattribute.ui.SkyGlassLook.present()) {
			// with SkyGlass the look (glass, accent, effects) comes from there and follows it at once (redesign R2)
			Card from = card("Look");
			row(from, new Label("Colours, glass and effects come from SkyGlass. Change them in SkyGlass › Look; SkyAttribute follows at once.",
					Typo.Role.MUTED).wrap());
		} else {
			lookCards(s);
		}
		layoutCards(s);
	}

	private void lookCards(Settings s) {
		Card look = card("Look");
		String[] themeNames = new String[Theme.ALL.length];
		int themeSel = 0;
		for (int i = 0; i < Theme.ALL.length; i++) {
			themeNames[i] = Theme.ALL[i].label();
			if (Theme.ALL[i].id().equals(s.theme)) themeSel = i;
		}
		row(look, new SettingRow("Theme", null, new Segmented(themeNames, themeSel, i -> {
			s.theme = Theme.ALL[i].id();
			Settings.changed();
		})));
		Swatches sw = new Swatches(Palette.ACCENTS, Palette.ACCENT_NAMES, s.accent, rgb -> {
			s.accent = rgb;
			Settings.changed();
		});
		row(look, new SettingRow("Accent", null, sw));
		TextField hex = new TextField("#RRGGBB").maxLength(7);
		hex.value(Argb.hex(s.accent));
		hex.onSubmit(v -> {
			int rgb = Argb.parseHex(v);
			if (rgb < 0) {
				ctx.overlays.toast("Use a colour like #40C8E0", Icon.WARNING, Palette.Status.WARNING);
				return;
			}
			s.accent = rgb;
			sw.selectedRgb = rgb;
			Settings.changed();
			ctx.overlays.toast("Accent colour set", Icon.CHECK, Palette.Status.SUCCESS);
		});
		row(look, new SettingRow("Custom accent", "Type a hex colour and press Enter", new Fixed(hex, 84)));
		row(look, new SettingRow("Background", "Behind the dashboard. Blur follows Minecraft's menu blur option",
				new Segmented(new String[] {"Dim", "Blur"}, Settings.BACKDROP_BLUR.equals(s.backdrop) ? 1 : 0, i -> {
					s.backdrop = i == 1 ? Settings.BACKDROP_BLUR : Settings.BACKDROP_DIM;
					Settings.changed();
				})));

	}

	private void layoutCards(Settings s) {
		Card layout = card("Layout");
		String[] sizes = {Settings.SIZE_SMALL, Settings.SIZE_NORMAL, Settings.SIZE_LARGE};
		row(layout, new SettingRow("Size", "Scales the whole dashboard in whole screen pixels",
				new Segmented(new String[] {"Small", "Normal", "Large"}, indexOf(sizes, s.size), i -> {
					s.size = sizes[i];
					Settings.changed();
				})));
		Toggle side = new Toggle(s.sidebarExpanded, v -> {
			s.sidebarExpanded = v;
			Settings.changed();
		});
		sync.add(() -> side.on = Settings.get().sidebarExpanded);
		row(layout, new SettingRow("Sidebar labels", "Show page names next to the icons", side));
		Toggle assist = new Toggle(s.assistantOpen, v -> {
			s.assistantOpen = v;
			Settings.changed();
		});
		sync.add(() -> assist.on = Settings.get().assistantOpen);
		row(layout, new SettingRow("Assistant", "The column on the right; folds away first when space is short", assist));

		if (dev.skyattribute.ui.SkyGlassLook.present()) return;
		Card motion = card("Motion");
		String[] fx = {Settings.FX_OFF, Settings.FX_MINIMAL, Settings.FX_FULL};
		row(motion, new SettingRow("Effects", "Off: everything jumps. Minimal: soft movement. Full: a little extra shine",
				new Segmented(new String[] {"Off", "Minimal", "Full"}, indexOf(fx, s.effects), i -> {
					s.effects = fx[i];
					Settings.changed();
				})));
	}

	private void general() {
		Settings s = Settings.get();
		guideCard();
		Card keys = card("Keys and commands");
		Button keyBtn = new Button(SkyAttributeKeys.openKey().getTranslatedKeyMessage().getString(), Button.Style.PLAIN);
		keyBtn.tooltip = "Change in Minecraft's Controls";
		sync.add(() -> keyBtn.label(SkyAttributeKeys.openKey().getTranslatedKeyMessage().getString()));
		keyBtn.onClick(() -> {
			Minecraft mc = Minecraft.getInstance();
			mc.gui.setScreen(new KeyBindsScreen(mc.gui.screen(), mc.options));
		});
		row(keys, new SettingRow("Open dashboard", "Press again to close", new Fixed(keyBtn, Math.max(44, keyBtn.preferredWidth()))));
		row(keys, new SettingRow("Commands", null, new Label("/skyattribute  ·  /skya", Typo.Role.MUTED)));
		row(keys, new SettingRow("Menu dump", "In any menu or your inventory", new Label("Ctrl+Shift+A", Typo.Role.MUTED)));
		row(keys, new SettingRow("Scoreboard and tab dump", null, new Label("/skyattribute dump", Typo.Role.MUTED)));

		Card start = card("Start");
		row(start, new SettingRow("Remember last page", "Open the dashboard where you left it", new Toggle(s.rememberLastPage, v -> {
			s.rememberLastPage = v;
			Settings.changed();
		})));
		Card read = card("Reading the game");
		row(read, new SettingRow("Notice when a menu is read", "Small text top right, e.g. \"Hunting Box read: 212 shards\"",
				new Toggle(s.readToasts, v -> {
					s.readToasts = v;
					Settings.changed();
				})));
		row(read, new SettingRow("Learn files", "Formats the mod does not fully understand go to config/skyattribute/learn (no player names)",
				new Label("automatic", Typo.Role.MUTED)));
		Button gallery = new Button("Open", Button.Style.TINTED);
		gallery.onClick(() -> navigate.accept(DashboardPage.GALLERY));
		row(start, new SettingRow("Component gallery", "Every building block in every state (/skyattribute ui)", new Fixed(gallery, 60)));
	}

	/** Argument "playstyle" öffnet den Playstyle-Tab (z. B. aus dem Fusion-Rechner). */
	@Override
	public void open(String arg) {
		if ("fusion".equals(arg)) {
			tab = 4;
			tabs.selected = 4;
			build();
			requestLayout();
			return;
		}
		if ("assistant".equals(arg)) {
			tab = 3;
			tabs.selected = 3;
			build();
			requestLayout();
			dev.skyattribute.gui.ModelRuntime.check();
			return;
		}
		if ("playstyle".equals(arg)) {
			tab = 2;
			tabs.selected = 2;
			build();
			requestLayout();
		}
	}

	/** Was ich spiele: abgewählte Aktivitäten und Inseln fallen als Quelle weg; ausgeschlossene Shards und eigene Raten. */
	private void playstyle() {
		dev.skyattribute.fusion.Playstyle ps = dev.skyattribute.config.PlaystyleStore.get();
		Card act = card("Activities I do");
		for (dev.skyattribute.data.Source.Activity a : dev.skyattribute.data.Source.Activity.values()) {
			if (a == dev.skyattribute.data.Source.Activity.NONE) continue;
			Toggle t = new Toggle(!ps.excludedActivities.contains(a), v -> {
				if (v) ps.excludedActivities.remove(a);
				else ps.excludedActivities.add(a);
				dev.skyattribute.config.PlaystyleStore.changed();
			});
			sync.add(() -> t.on = !ps.excludedActivities.contains(a));
			String hint = switch (a) {
				case DIANA -> "Mythological creatures, only while Diana is mayor";
				case SLAYER -> "Shards from slayer bosses";
				case FISHING -> "Sea creatures and shards caught with a rod";
				default -> null;
			};
			row(act, new SettingRow(a.label, hint, t));
		}
		Card isl = card("Islands I visit");
		dev.skyattribute.data.ShardData d = dev.skyattribute.data.ShardDb.get();
		if (d == null) {
			row(isl, new Label("Loading shard data…", Typo.Role.MUTED));
		} else {
			for (String island : dev.skyattribute.data.ShardQuery.allIslands(d)) {
				Toggle t = new Toggle(!ps.excludedIslands.contains(island), v -> {
					if (v) ps.excludedIslands.remove(island);
					else ps.excludedIslands.add(island);
					dev.skyattribute.config.PlaystyleStore.changed();
				});
				sync.add(() -> t.on = !ps.excludedIslands.contains(island));
				row(isl, new SettingRow(island, null, t));
			}
		}
		Card own = card("Per shard");
		if (ps.excludedShards.isEmpty() && ps.customRates.isEmpty()) {
			row(own, new Label("Nothing set. In the Fusion path, use ⋯ on a shard to stop collecting it or to set your own rate.", Typo.Role.MUTED).wrap());
		}
		for (String id : ps.excludedShards) {
			String name = d != null && d.byId(id) != null ? d.byId(id).name() : id;
			ListRow r = new ListRow(Icon.CROSS, Palette.Status.DANGER::color, name + ": not collected", "click to undo");
			r.onClick(() -> {
				ps.excludedShards.remove(id);
				dev.skyattribute.config.PlaystyleStore.changed();
				build();
				requestLayout();
			});
			row(own, r);
		}
		for (java.util.Map.Entry<String, Double> e : new java.util.TreeMap<>(ps.customRates).entrySet()) {
			String name = d != null && d.byId(e.getKey()) != null ? d.byId(e.getKey()).name() : e.getKey();
			ListRow r = new ListRow(Icon.SLIDERS, Palette::accent, name + ": " + e.getValue() + " per hour", "click to reset");
			r.onClick(() -> {
				ps.customRates.remove(e.getKey());
				dev.skyattribute.config.PlaystyleStore.changed();
				build();
				requestLayout();
			});
			row(own, r);
		}
		row(own, new Label("The Bazaar is never used. Rates are estimates; time is shown as a rough guide only.", Typo.Role.MUTED).wrap());
	}

	private void about() {
		String version = FabricLoader.getInstance().getModContainer(SkyAttribute.MOD_ID)
				.map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("?");
		Card mod = card("SkyAttribute");
		row(mod, new LogoRow("Attribute shards for Hypixel SkyBlock: lexicon, planner and HUD, made for Ironman."));
		row(mod, new SettingRow("Version", null, new Label(version, Typo.Role.MUTED)));
		row(mod, new SettingRow("Licence", null, new Label("MIT", Typo.Role.MUTED)));
		row(mod, new SettingRow("Built for", null, new Label("Minecraft 26.2 · Fabric", Typo.Role.MUTED)));

		Card credits = card("Credits and licences");
		row(credits, new ListRow(Icon.SHARD, Palette::accent, "SkyAttribute", "MIT").badge(Badge.status("This mod", Palette.Status.ACCENT)));
		ShardData d = ShardDb.get();
		aboutWaitsForData = d == null && ShardDb.state() != ShardDb.State.FAILED;
		String neuDate = "", skyDate = "";
		if (d != null) {
			for (ShardData.SourceInfo si : d.sources()) {
				if (si.key().equals("neu")) neuDate = "data " + si.date() + " · ";
				if (si.key().equals("skyshards")) skyDate = "data " + si.date() + " · ";
			}
		}
		row(credits, new ListRow(Icon.BOX, Palette.Status.INFO::color, "NotEnoughUpdates-REPO (shards, textures)", neuDate + "MIT"));
		row(credits, new ListRow(Icon.FUSION, Palette.Status.INFO::color, "SkyShards (fusions, effects, sources)", skyDate + "MIT"));
		String state = switch (ShardDb.state()) {
			case READY -> "Shard data built " + d.generated() + ": " + d.size() + " shards, " + d.recipes().size() + " fusion pairs.";
			case FAILED -> "Shard data could not be loaded: " + ShardDb.error();
			default -> "Loading shard data…";
		};
		row(credits, new Label(state + " Licence texts are bundled next to the data. SkyShards builds its fusion list from a"
				+ " Hypixel Wiki page (CC BY-NC-SA 3.0).", Typo.Role.MUTED).wrap());
	}

	private boolean aboutWaitsForData;
	private int seenModel = -1, seenCloud = -1;
	/** Assistant › Advanced aufgeklappt (nur für diese Sitzung; oben bleibt es einfach). */
	private static boolean showAdvanced;
	private static volatile String testResult = "";

	/** Tab "Assistant": Modus, Zustand, Test, Adresse, Modell, Speicher, Denken, Anleitung. Netzwerk nur auf Anfrage. */
	private static final String ONLINE_CONSENT = "SkyAttribute sends your question and a short context (open page, goal names, skill "
			+ "and slayer levels, Hunter Fortune) to SkyAttribute Cloud, which asks a small language model. Never your player name, UUID, "
			+ "server or inventory. It also works without: then the local rules answer. You can turn it off here at any time.";

	/**
	 * Assistent (Phase 13): oben einfach – "Online model" an/aus mit einer Zeile Zustand, Datenschutz, Sprache. Darunter
	 * "Advanced" (zugeklappt): Modus, lokales Modell (Ollama), eigener Schlüssel, Modell-Optionen.
	 */
	private void assistant() {
		Settings s = Settings.get();
		seenModel = dev.skyattribute.gui.ModelRuntime.revision();
		seenCloud = dev.skyattribute.gui.CloudRuntime.revision();
		dev.skyattribute.gui.CloudRuntime.fetchOnce();
		Card top = card("Claude");
		boolean avail = dev.skyattribute.gui.CloudRuntime.available();
		Toggle online = new Toggle(avail && dev.skyattribute.gui.CloudRuntime.ON.equals(s.onlineModel), v -> {
			if (v) {
				// Einschalten ist eine Einwilligung: erst sagen, was gesendet wird
				ctx.overlays.open(new dev.skyattribute.ui.overlay.DialogOverlay("Use Claude?", ONLINE_CONSENT, "Allow", false, () -> {
					s.onlineModel = dev.skyattribute.gui.CloudRuntime.ON;
					Settings.changed();
					dev.skyattribute.gui.CloudRuntime.refresh();
					build();
					requestLayout();
				}));
			} else {
				s.onlineModel = dev.skyattribute.gui.CloudRuntime.OFF;
				Settings.changed();
			}
			build();
			requestLayout();
		});
		online.enabled = avail;
		row(top, new SettingRow("Claude", dev.skyattribute.gui.CloudRuntime.stateLine(), online));
		row(top, new Label(avail ? "Understands free sentences without installing anything. Sends only your sentence and a short context "
				+ "to SkyAttribute Cloud; never your player name, UUID, server or inventory. Off: the local rules answer."
				: "This build has no online service. The local rules answer.",
				Typo.Role.MUTED).wrap());
		Button privacy = new Button("What is sent", Button.Style.PLAIN);
		privacy.onClick(() -> ctx.overlays.open(new dev.skyattribute.ui.overlay.DialogOverlay("Privacy",
				dev.skyattribute.gui.CloudRuntime.privacy(dev.skyattribute.assistant.Lang.EN), "OK", false, null)));
		row(top, new SettingRow("Privacy", "What is sent, where to, what is stored (PRIVACY.md)", new Fixed(privacy, Math.max(80, privacy.preferredWidth()))));
		String[] langs = {"auto", "de", "en"};
		int langSel = 0;
		for (int i = 0; i < langs.length; i++) if (langs[i].equals(s.assistantLang)) langSel = i;
		row(top, new SettingRow("Assistant language", "Auto answers in the language you write (German when unsure); names stay as in the game",
				new Segmented(new String[] {"Auto", "Deutsch", "English"}, langSel, i -> {
					s.assistantLang = langs[i];
					Settings.changed();
				})));

		Card more = card("Answers");
		row(more, new SettingRow("Claude writes the answer text", "Off: the sentence above the table comes from a fixed template (faster, "
				+ "invents nothing)", new Toggle(s.modelText, v -> {
					s.modelText = v;
					Settings.changed();
				})));
		Button test = new Button("Test", Button.Style.TINTED);
		test.tooltip = "Asks Claude one tiny question";
		test.onClick(() -> {
			testResult = "Testing…";
			dev.skyattribute.gui.ModelRuntime.test(r -> testResult = r);
			build();
			requestLayout();
		});
		row(more, new SettingRow("Status", testResult.isEmpty() ? "Now: " + dev.skyattribute.gui.ModelRuntime.badge() : testResult, new Fixed(test, 60)));
	}

	/** Fusion-Helfer: Panel, Markierung, Schutz, Hilfstaste, Hinweise. */
	private void fusion() {
		Settings s = Settings.get();
		Card at = card("At the Fusion Machine");
		row(at, new SettingRow("Helper panel", "Next fusion, progress and what is missing, next to the menu", new Toggle(s.fusionPanel, v -> {
			s.fusionPanel = v;
			Settings.changed();
		})));
		row(at, new SettingRow("Mark the next slot", "Only when the menu is recognised for sure; the rest is dimmed", new Toggle(s.fusionMarks, v -> {
			s.fusionMarks = v;
			Settings.changed();
		})));
		row(at, new SettingRow("Hold back wrong results", "A click on a result that is not your step is stopped; Shift-click goes through",
				new Toggle(s.fusionGuardResult, v -> {
					s.fusionGuardResult = v;
					Settings.changed();
				})));
		row(at, new SettingRow("Lock at the target", "Confirm is locked once the step is done, even with shards left; Shift-click lets one through",
				new Toggle(s.fusionLockTarget, v -> {
					s.fusionLockTarget = v;
					Settings.changed();
				})));
		String key = dev.skyattribute.input.SkyAttributeKeys.fusionKey() == null ? "Space"
				: dev.skyattribute.input.SkyAttributeKeys.fusionKey().getTranslatedKeyMessage().getString();
		row(at, new SettingRow("Helper key (" + key + ")", "One click on the marked slot per key press; holding does nothing more. "
				+ "Change it in Controls", new Toggle(s.fusionKey, v -> {
					s.fusionKey = v;
					Settings.changed();
				})));
		Card notes = card("Notices");
		row(notes, new SettingRow("Titles", "STEP DONE small, PLAN FUSED big", new Toggle(s.fusionTitles, v -> {
			s.fusionTitles = v;
			Settings.changed();
		})));
		row(notes, new SettingRow("Ready notice", "\"You can fuse 12 × Newt\", once per step", new Toggle(s.fusionHint, v -> {
			s.fusionHint = v;
			Settings.changed();
		})));
		Card honest = card("Good to know");
		row(honest, new Label("The mod never clicks on its own and never repeats a click. The real Fusion Machine menu has not been seen "
				+ "yet: until it is, the helper only shows the next step as text there (no markings, no protection, no key). Try it all in "
				+ "single player with /skyattribute demo fusion (a rebuild).", Typo.Role.MUTED).wrap());
	}

	/** Voreinstellungen für "Own key" (Recherche 2026-11-28, docs/CLOUD.md): Name, Adresse, Modell, reasoning_effort. */
	private static final String[][] PRESETS = {
			{"groq", "Groq", "https://api.groq.com/openai/v1", "openai/gpt-oss-20b", "low"},
			{"mistral", "Mistral", "https://api.mistral.ai/v1", "ministral-8b-latest", ""},
			{"gemini", "Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash-lite", "none"}};

	/** Quelle für "Always model" (Local, Own key, Online model nur mit eingebauter Adresse) und der eigene Schlüssel. */
	private void sources(Settings s) {
		boolean cloud = dev.skyattribute.gui.CloudRuntime.available();
		if (Settings.ASSIST_MODEL.equals(s.assistantMode)) {
			Card src = card("Source for \"Always model\"");
			String[] ids = cloud ? new String[] {Settings.SOURCE_LOCAL, Settings.SOURCE_KEY, Settings.SOURCE_CLOUD}
					: new String[] {Settings.SOURCE_LOCAL, Settings.SOURCE_KEY};
			String[] labels = cloud ? new String[] {"Local (Ollama)", "Own key", "Online model"} : new String[] {"Local (Ollama)", "Own key"};
			int sel = 0;
			for (int i = 0; i < ids.length; i++) if (ids[i].equals(s.modelSource)) sel = i;
			row(src, new SettingRow("Use", "Auto does not need this: it picks by itself", new Segmented(labels, sel, i -> {
				s.modelSource = ids[i];
				Settings.changed();
			})));
		}

		Card key = card("Own key");
		String[] presetLabels = new String[PRESETS.length + 1];
		int psel = PRESETS.length;
		for (int i = 0; i < PRESETS.length; i++) {
			presetLabels[i] = PRESETS[i][1];
			if (PRESETS[i][0].equals(s.keyPreset)) psel = i;
		}
		presetLabels[PRESETS.length] = "Other";
		row(key, new SettingRow("Provider", "Fills address and model; any OpenAI-compatible provider works",
				new Segmented(presetLabels, psel, i -> {
					if (i < PRESETS.length) {
						s.keyPreset = PRESETS[i][0];
						s.keyUrl = PRESETS[i][2];
						s.keyModel = PRESETS[i][3];
						s.keyReasoning = PRESETS[i][4];
					} else s.keyPreset = "custom";
					Settings.changed();
					build();
					requestLayout();
				})));
		TextField kurl = new TextField("https://…/v1").maxLength(200);
		kurl.value(s.keyUrl);
		kurl.onSubmit(v -> {
			s.keyUrl = v.trim();
			s.keyPreset = "custom";
			Settings.changed();
			build();
			requestLayout();
		});
		row(key, new SettingRow("Address", "With the version path, e.g. …/v1. Enter to save", new Fixed(kurl, 170)));
		TextField kmodel = new TextField("model").maxLength(80);
		kmodel.value(s.keyModel);
		kmodel.onSubmit(v -> {
			s.keyModel = v.trim();
			Settings.changed();
		});
		row(key, new SettingRow("Model", "As the provider names it. Enter to save", new Fixed(kmodel, 140)));
		TextField kfield = new TextField(dev.skyattribute.config.KeyStore.has() ? "saved " + dev.skyattribute.config.KeyStore.masked() : "paste your key")
				.maxLength(200).masked();
		kfield.onSubmit(v -> {
			dev.skyattribute.config.KeyStore.set(v);
			ctx.overlays.toast(v.isBlank() ? "Key removed" : "Key saved (only in api-key.txt)", Icon.CHECK, Palette.Status.SUCCESS);
			build();
			requestLayout();
		});
		row(key, new SettingRow("Key", "Stored only in its own file; never in logs, reports or the plan code. Enter to save, empty to remove",
				new Fixed(kfield, 140)));
		if ("gemini".equals(s.keyPreset)) {
			row(key, new Label("Gemini free tier: Google may use prompts to improve its products; 18+ only.", Typo.Role.MUTED).wrap());
		}
		consentRow(key, s.keyUrl, dev.skyattribute.gui.ModelRuntime.keyConsented(), () -> {
			s.consentKey = s.keyUrl.trim();
			Settings.changed();
		}, () -> {
			s.consentKey = "";
			Settings.changed();
		});
	}

	/** Einwilligung für eine Adresse: Zustand, "Allow sending" mit deutlichem Dialog, zurücknehmen. */
	private void consentRow(Card c, String url, boolean ok, Runnable allow, Runnable revoke) {
		String host = dev.skyattribute.gui.ModelRuntime.host(url);
		Button b = new Button(ok ? "Stop sending" : "Allow sending", ok ? Button.Style.PLAIN : Button.Style.TINTED);
		b.onClick(() -> {
			if (ok) {
				revoke.run();
				build();
				requestLayout();
				return;
			}
			ctx.overlays.open(new dev.skyattribute.ui.overlay.DialogOverlay("Send questions to " + host + "?",
					"When the local model is not ready, SkyAttribute sends your question and a short context (open page, goal names, skill "
							+ "and slayer levels) to " + host + ". Never your player name, UUID, server, inventory or learn files. Everything "
							+ "works without this: the local rules answer instead. You can stop it here at any time.", "Allow", false, () -> {
								allow.run();
								build();
								requestLayout();
							}));
		});
		row(c, new SettingRow("Sending", ok ? "Allowed for " + host : "Not allowed: nothing leaves this PC", new Fixed(b, Math.max(80, b.preferredWidth()))));
	}

	/** Adresse setzen; außerhalb dieses Rechners erst nach einer deutlichen Warnung. */
	private void setUrl(String v) {
		if (v.isEmpty()) return;
		Settings s = Settings.get();
		Runnable save = () -> {
			s.modelUrl = v;
			Settings.changed();
			dev.skyattribute.gui.ModelRuntime.check();
			build();
			requestLayout();
		};
		if (dev.skyattribute.assistant.llm.HttpLlmClient.isLocal(v)) {
			save.run();
			return;
		}
		ctx.overlays.open(new dev.skyattribute.ui.overlay.DialogOverlay("Data leaves your computer",
				"This address is not on this PC. Your questions, your goals and a summary of your profile would be sent to " + v
						+ ". Only use a server you own and trust.", "Use anyway", true, () -> {
							s.modelRemoteOk = v;
							save.run();
						}));
	}

	/** Zwei Bausteine nebeneinander (Abzeichen + Knopf) in einer Einstellungs-Zeile. */
	private static final class Pair extends Panel {
		private final Widget a, bWidget;

		Pair(Widget a, Widget b) {
			this.a = add(a);
			this.bWidget = add(b);
		}

		@Override
		public int preferredWidth() {
			return a.preferredWidth() + Ui.S8 + Math.max(50, bWidget.preferredWidth());
		}

		@Override
		public int preferredHeight() {
			return Ui.CONTROL_H;
		}

		@Override
		protected void layout() {
			int bw = Math.max(50, bWidget.preferredWidth());
			bWidget.bounds(new Rect(b.right() - bw, b.y(), bw, Ui.CONTROL_H));
			a.bounds(new Rect(bWidget.bounds().x() - Ui.S8 - a.preferredWidth(), b.y() + (Ui.CONTROL_H - Badge.H) / 2, a.preferredWidth(), Badge.H));
		}
	}

	@Override
	public void render(Ctx x) {
		if ((tab == 3 || !Settings.get().expertMode) && (dev.skyattribute.gui.ModelRuntime.revision() != seenModel || dev.skyattribute.gui.CloudRuntime.revision() != seenCloud)) {
			build();
			requestLayout();
		}
		if (aboutWaitsForData && ShardDb.state() != ShardDb.State.LOADING && ShardDb.state() != ShardDb.State.NOT_STARTED) {
			aboutWaitsForData = false;
			build();
			requestLayout();
		}
		super.render(x);
	}

	private static int indexOf(String[] a, String v) {
		for (int i = 0; i < a.length; i++) if (a[i].equals(v)) return i;
		return 0;
	}

	// ------------------------------------------------------------------ Layout

	@Override
	protected void layout() {
		for (Runnable r : sync) r.run();
		int y = b.y();
		int sw = Math.min(b.w(), 560);
		int cw = Math.max(64, changed.preferredWidth());
		search.bounds(new Rect(b.x(), y, sw - cw - Ui.S8, Ui.CONTROL_H));
		changed.bounds(new Rect(b.x() + sw - cw, y, cw, Ui.CONTROL_H));
		y += Ui.CONTROL_H + Ui.GAP;
		tabs.bounds(new Rect(b.x(), y, b.w(), Tabs.H));
		if (tabs.visible) y += Tabs.H + Ui.GAP + 2;
		int w = Math.min(b.w(), 560);
		for (int i = 0; i < cards.size(); i++) {
			Card c = cards.get(i);
			List<Widget> rows = cardRows.get(i);
			int inner = w - 2 * Ui.PAD;
			int bodyH = 0;
			for (Widget r : rows) bodyH += rowHeight(r, inner);
			c.bounds(new Rect(b.x(), y, w, c.heightFor(bodyH)));
			Rect body = c.body();
			int ry = body.y();
			boolean first = true;
			for (Widget r : rows) {
				int h = rowHeight(r, inner);
				if (r instanceof ListRow) r.bounds(new Rect(body.x() - Ui.S4, ry, body.w() + Ui.S8, h));
				else r.bounds(new Rect(body.x(), ry, body.w(), h));
				if (r instanceof SettingRow sr) {
					sr.divider = !first;
				}
				first = false;
				ry += h;
			}
			y += c.bounds().h() + Ui.GAP;
		}
		contentHeight = y - b.y() - Ui.GAP;
	}

	private static int rowHeight(Widget r, int w) {
		if (r instanceof LogoRow) return LogoRow.H;
		if (r instanceof SettingRow sr) return sr.height();
		if (r instanceof Label l) return l.heightFor(w) + Ui.S8;
		return Ui.ROW_H;
	}

	/** Logo groß (128er-Fassung) mit Name und einem Satz. */
	private static final class LogoRow extends Widget {
		static final int H = 56;
		private final Label text;

		LogoRow(String line) {
			text = new Label(line, Typo.Role.MUTED).wrap();
		}

		@Override
		protected void layout() {
			int tx = b.x() + 48 + Ui.S12;
			text.bounds(new Rect(tx, b.y() + 22, b.w() - (tx - b.x()), 24));
		}

		@Override
		public void render(Ctx x) {
			dev.skyattribute.ui.Logo.draw(x.c, b.x(), b.y() + 2, 48);
			x.c.text("SkyAttribute", b.x() + 48 + Ui.S12, b.y() + 6, Typo.Role.HEADING, Palette.text1());
			text.render(x);
		}
	}

	/** Gibt einem Baustein eine feste bevorzugte Breite (für Textfelder und Knöpfe in Einstellungs-Zeilen). */
	private static final class Fixed extends Panel {
		private final Widget inner;
		private final int width;

		Fixed(Widget inner, int width) {
			this.inner = add(inner);
			this.width = width;
		}

		@Override
		public int preferredWidth() {
			return width;
		}

		@Override
		public int preferredHeight() {
			return inner.preferredHeight();
		}

		@Override
		protected void layout() {
			inner.bounds(b);
		}
	}
}
