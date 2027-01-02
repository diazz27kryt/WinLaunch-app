package ru.winlaunch.visuals.gui;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.phys.Vec3;
import ru.winlaunch.visuals.FriendStore;
import ru.winlaunch.visuals.Friends;
import ru.winlaunch.visuals.GameTuner;
import ru.winlaunch.visuals.HitEffects;
import ru.winlaunch.visuals.HitSounds;
import ru.winlaunch.visuals.KillEffects;
import ru.winlaunch.visuals.PerfGovernor;
import ru.winlaunch.visuals.Profiles;
import ru.winlaunch.visuals.QuickCommands;
import ru.winlaunch.visuals.TotemEffects;
import ru.winlaunch.visuals.VisualsConfig;
import ru.winlaunch.visuals.VisualsConfig.ColorMode;
import ru.winlaunch.visuals.VisualsConfig.ColorSource;
import ru.winlaunch.visuals.VisualsConfig.DecorShape;
import ru.winlaunch.visuals.VisualsConfig.EspStyle;
import ru.winlaunch.visuals.VisualsConfig.HitStyle;
import ru.winlaunch.visuals.VisualsConfig.KillMode;
import ru.winlaunch.visuals.VisualsConfig.KillSettings;
import ru.winlaunch.visuals.VisualsConfig.Preset;
import ru.winlaunch.visuals.VisualsConfig.TrailType;
import ru.winlaunch.visuals.WinVisuals;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Every feature of WinVisuals as a card of the menu: its category, switch and settings. The settings
 * read and write {@link VisualsConfig} directly, so the cards always show the real state.
 */
public final class Modules {
    private Modules() {}

    /** Categories in the order of the sidebar. */
    public static final String[] CATEGORIES = {"world", "combat", "player", "style", "screen", "interface", "render", "misc"};
    public static final String[] CATEGORY_ICONS = {"moon", "burst", "users", "sparkle", "monitor", "grid", "cube", "gear"};

    public enum Fmt { PERCENT, TIMES, INT }

    public enum Kind { TOGGLE, SLIDER, CHOICE, COLOR, ACTION, INFO, HEADER, ITEM, THEMES }

    /** One option inside the settings panel of a card. */
    public static final class Setting {
        public final Kind kind;
        public final String key;
        public BooleanSupplier visible = () -> true;
        // toggle
        public BooleanSupplier getBool;
        public Consumer<Boolean> setBool;
        // slider
        public float min, max, step;
        public Supplier<Float> getFloat;
        public Consumer<Float> setFloat;
        public Fmt fmt = Fmt.PERCENT;
        // choice
        public String[] labels;
        public java.util.function.IntSupplier getIndex;
        public java.util.function.IntConsumer setIndex;
        // colour
        public Supplier<String> getHex;
        public Consumer<String> setHex;
        public boolean alpha;
        /** Text shown instead of the translated name of the key (used for names typed by the player). */
        public String label;
        // action / info / item
        public String button = "";
        public Runnable run, run2;
        public Supplier<String> info = () -> "";

        Setting(Kind kind, String key) {
            this.kind = kind;
            this.key = key;
        }

        public Setting when(BooleanSupplier v) {
            this.visible = v;
            return this;
        }
    }

    /** One card. */
    public static final class Module {
        public final String id, category, icon;
        public BooleanSupplier on;
        public Consumer<Boolean> setOn;
        public KeyMapping bind;
        public final List<Setting> settings = new ArrayList<>();

        Module(String id, String category, String icon) {
            this.id = id;
            this.category = category;
            this.icon = icon;
        }

        public boolean hasSwitch() {
            return on != null;
        }

        public String name() {
            return I18n.get("winvisuals.gui.mod." + id);
        }

        public String desc() {
            return I18n.get("winvisuals.gui.moddesc." + id);
        }

        public String favId() {
            return "mod:" + id;
        }
    }

    private static List<Module> all;

    public static List<Module> all() {
        if (all == null) all = build();
        return all;
    }

    public static Module find(String id) {
        for (Module m : all()) if (m.id.equals(id)) return m;
        return null;
    }

    // ---------------------------------------------------------------- setting factories

    private static String t(String key) {
        return I18n.get("winvisuals.gui." + key);
    }

    static Setting toggle(String key, BooleanSupplier get, Consumer<Boolean> set) {
        Setting s = new Setting(Kind.TOGGLE, key);
        s.getBool = get;
        s.setBool = set;
        return s;
    }

    static Setting slider(String key, float min, float max, float step, Supplier<Float> get, Consumer<Float> set, Fmt fmt) {
        Setting s = new Setting(Kind.SLIDER, key);
        s.min = min;
        s.max = max;
        s.step = step;
        s.getFloat = get;
        s.setFloat = set;
        s.fmt = fmt;
        return s;
    }

    static <E extends Enum<E>> Setting choice(String key, E[] all, Supplier<E> get, Consumer<E> set, String prefix) {
        Setting s = new Setting(Kind.CHOICE, key);
        s.labels = new String[all.length];
        for (int i = 0; i < all.length; i++) s.labels[i] = prefix + "." + all[i].name().toLowerCase(Locale.ROOT);
        s.getIndex = () -> get.get().ordinal();
        s.setIndex = i -> set.accept(all[i]);
        return s;
    }

    static Setting color(String key, Supplier<String> get, Consumer<String> set) {
        Setting s = new Setting(Kind.COLOR, key);
        s.getHex = get;
        s.setHex = set;
        return s;
    }

    static Setting action(String key, String button, Runnable run) {
        Setting s = new Setting(Kind.ACTION, key);
        s.button = button;
        s.run = run;
        return s;
    }

    static Setting info(String key, Supplier<String> value) {
        Setting s = new Setting(Kind.INFO, key);
        s.info = value;
        return s;
    }

    static Setting header(String key) {
        return new Setting(Kind.HEADER, key);
    }

    /** A row with a name and two buttons: the first runs {@code run}, the second (a bin) {@code run2}. */
    static Setting item(String label, String button, Runnable run, Runnable run2) {
        Setting s = new Setting(Kind.ITEM, "item");
        s.label = label;
        s.button = button;
        s.run = run;
        s.run2 = run2;
        return s;
    }

    private static String low(Enum<?> e) {
        return e.name().toLowerCase(Locale.ROOT);
    }

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }

    static Module mod(String id, String cat, String icon, BooleanSupplier on, Consumer<Boolean> setOn, Setting... settings) {
        Module m = new Module(id, cat, icon);
        m.on = on;
        m.setOn = setOn;
        for (Setting s : settings) m.settings.add(s);
        return m;
    }

    /** Colour source choice plus the colour itself, shown only when the source is CUSTOM. */
    private static void colorPair(Module m, String sourceKey, Supplier<ColorSource> get, Consumer<ColorSource> set,
                                  String colorKey, Supplier<String> hex, Consumer<String> setHex) {
        m.settings.add(choice(sourceKey, ColorSource.values(), get, set, "source"));
        m.settings.add(color(colorKey, hex, setHex).when(() -> get.get() == ColorSource.CUSTOM));
    }

    private static SkyKeep skyKeep = new SkyKeep();

    private static final class SkyKeep {
        VisualsConfig.SkyPreset last = VisualsConfig.SkyPreset.COSMIC;
    }

    private static VisualsConfig.Stretch lastStretch = VisualsConfig.Stretch.R16_9;

    private static void selectRenderPack(VisualsConfig.RenderPack pack) {
        VisualsConfig c = VisualsConfig.get();
        if (ru.winlaunch.visuals.RenderResources.apply(pack)) {
            c.renderPack = pack;
            c.save();
        } else {
            WinVisuals.LOGGER.warn("Could not activate WinVisuals resource pack: {}", pack);
        }
    }

    private static String cpuRamStats() {
        Runtime runtime = Runtime.getRuntime();
        long used = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L);
        long max = runtime.maxMemory() / (1024L * 1024L);
        return "CPU " + systemCpuPercent() + " \u00b7 RAM " + used + "/" + max + " MB";
    }

    private static String gpuFpsStats() {
        double gpu = mc().getGpuUtilization();
        String gpuText = Double.isFinite(gpu) && gpu >= 0d ? Math.round(gpu) + "%" : "\u2014";
        return "GPU " + gpuText + " \u00b7 FPS " + mc().getFps();
    }

    private static String systemCpuPercent() {
        try {
            Class<?> factory = Class.forName("java.lang.management.ManagementFactory");
            Object bean = factory.getMethod("getOperatingSystemMXBean").invoke(null);
            Class<?> extended = Class.forName("com.sun.management.OperatingSystemMXBean");
            if (extended.isInstance(bean)) {
                Object value = extended.getMethod("getCpuLoad").invoke(bean);
                if (value instanceof Number n && n.doubleValue() >= 0d && Double.isFinite(n.doubleValue())) {
                    double load = n.doubleValue();
                    return Math.round(load <= 1d ? load * 100d : load) + "%";
                }
            }
        } catch (Throwable ignored) {
            // Android Java runtimes may not expose the extended operating-system bean.
        }
        return "\u2014";
    }

    // ---------------------------------------------------------------- the catalogue

    private static List<Module> build() {
        VisualsConfig c = VisualsConfig.get();
        List<Module> out = new ArrayList<>();

        // ---- World
        Module sky = mod("sky", "world", "moon", () -> c.skyPreset != VisualsConfig.SkyPreset.VANILLA, v -> {
            if (v) c.skyPreset = skyKeep.last == VisualsConfig.SkyPreset.VANILLA ? VisualsConfig.SkyPreset.COSMIC : skyKeep.last;
            else {
                skyKeep.last = c.skyPreset;
                c.skyPreset = VisualsConfig.SkyPreset.VANILLA;
            }
        },
            choice("skygrid", VisualsConfig.SkyPreset.values(), () -> c.skyPreset, v -> c.skyPreset = v, "sky"),
            toggle("aurora", () -> c.auroraSky, v -> c.auroraSky = v),
            slider("intensity", 0.1f, 2f, 0.05f, () -> c.skyIntensity, v -> c.skyIntensity = v, Fmt.PERCENT),
            toggle("stars", () -> c.skyStars, v -> c.skyStars = v),
            toggle("nebula", () -> c.skyNebula, v -> c.skyNebula = v),
            toggle("fog", () -> c.skyFog, v -> c.skyFog = v));
        out.add(sky);
        out.add(mod("nightvision", "world", "sun", () -> c.nightVision, v -> c.nightVision = v));
        out.add(mod("fog", "world", "cloud", () -> c.fog, v -> c.fog = v,
            slider("fogdistance", 20, 150, 5, () -> c.fogDistance, v -> c.fogDistance = Math.round(v), Fmt.INT),
            color("fogcolor", () -> c.fogColor, v -> c.fogColor = v),
            toggle("fogtheme", () -> c.fogTheme, v -> c.fogTheme = v),
            slider("fogsoft", 0.1f, 0.9f, 0.05f, () -> c.fogSoftness, v -> c.fogSoftness = v, Fmt.PERCENT)));
        out.add(mod("waypoints", "world", "pin", () -> c.waypoints, v -> c.waypoints = v,
            action("wplist", t("do.open"), () -> mc().setScreen(new WaypointScreen())),
            toggle("wpdistance", () -> c.wpDistance, v -> c.wpDistance = v),
            toggle("wpbeam", () -> c.wpBeam, v -> c.wpBeam = v),
            toggle("wpshot", () -> c.wpScreenshot, v -> c.wpScreenshot = v),
            slider("wpsize", 0.6f, 2f, 0.1f, () -> c.wpSize, v -> c.wpSize = v, Fmt.TIMES),
            slider("wpmaxdist", 0, 5000, 100, () -> (float) c.wpMaxDist, v -> c.wpMaxDist = Math.round(v), Fmt.INT)));

        out.add(mod("itemphysics", "world", "burst", () -> c.itemPhysics, v -> c.itemPhysics = v));
        // ---- Combat
        Module kill = mod("kill", "combat", "star", () -> c.killEffects, v -> c.killEffects = v);
        kill.settings.add(choice("killmode", KillMode.values(), () -> c.killEdit, v -> c.killEdit = v, "kill"));
        kill.settings.add(toggle("killrandom", () -> c.killRandom, v -> c.killRandom = v));
        kill.settings.add(toggle("killon", () -> c.kill(c.killEdit).enabled, v -> c.kill(c.killEdit).enabled = v).when(() -> c.killRandom));
        kill.settings.add(action("killtest", t("do.test"), () -> {
            Minecraft m = mc();
            if (m.player != null && m.level != null) {
                Vec3 look = m.player.getLookAngle();
                KillEffects.start(m.level, m.player.getX() + look.x * 4.0, m.player.getY(), m.player.getZ() + look.z * 4.0, 1.8, c.killEdit);
            }
            m.setScreen(null);
        }));
        kill.settings.add(choice("colorsource", ColorSource.values(), () -> c.kill(c.killEdit).source, v -> c.kill(c.killEdit).source = v, "source"));
        kill.settings.add(color("owncolor", () -> c.kill(c.killEdit).color, v -> c.kill(c.killEdit).color = v)
            .when(() -> c.kill(c.killEdit).source == ColorSource.CUSTOM));
        kill.settings.add(slider("killsize", 0.3f, 3f, 0.1f, () -> c.kill(c.killEdit).size, v -> c.kill(c.killEdit).size = v, Fmt.TIMES));
        kill.settings.add(slider("killcount", 0.2f, 3f, 0.1f, () -> c.kill(c.killEdit).count, v -> c.kill(c.killEdit).count = v, Fmt.TIMES));
        kill.settings.add(slider("killduration", 0.4f, 3f, 0.1f, () -> c.kill(c.killEdit).duration, v -> c.kill(c.killEdit).duration = v, Fmt.TIMES));
        kill.settings.add(choice("killshape", DecorShape.values(), () -> parseShape(c.kill(c.killEdit).shape),
            v -> c.kill(c.killEdit).shape = v.name(), "shape").when(() -> c.killEdit == KillMode.CUSTOM));
        Setting pattern = action("killpattern", "", () -> {
            KillSettings ks = c.kill(c.killEdit);
            String[] patterns = {"BURST", "RING", "SPIRAL", "FOUNTAIN"};
            int i = java.util.Arrays.asList(patterns).indexOf(ks.pattern);
            ks.pattern = patterns[(i + 1) % patterns.length];
        }).when(() -> c.killEdit == KillMode.CUSTOM);
        pattern.info = () -> t("pattern." + c.kill(c.killEdit).pattern.toLowerCase(Locale.ROOT));
        kill.settings.add(pattern);
        kill.settings.add(toggle("killsound", () -> c.killSound, v -> c.killSound = v));
        kill.settings.add(toggle("killplayers", () -> c.killOnlyPlayers, v -> c.killOnlyPlayers = v));
        out.add(kill);

        Module hits = mod("hits", "combat", "burst", () -> c.hitEffects, v -> c.hitEffects = v);
        hits.settings.add(action("hittest", t("do.test"), () -> {
            Minecraft m = mc();
            if (m.player != null && m.level != null) {
                Vec3 look = m.player.getLookAngle();
                HitEffects.preview(m.level, m.player.getX() + look.x * 3.0, m.player.getY(), m.player.getZ() + look.z * 3.0);
            }
            m.setScreen(null);
        }));
        hits.settings.add(choice("hitsound", VisualsConfig.HitSound.values(), () -> c.hitSound, v -> c.hitSound = v, "hitsound"));
        hits.settings.add(slider("hitvolume", 0.1f, 1f, 0.05f, () -> c.hitVolume, v -> c.hitVolume = v, Fmt.PERCENT));
        hits.settings.add(action("soundtest", t("do.test"), () -> {
            Minecraft m = mc();
            if (m.level != null && m.player != null) HitSounds.play(m.level, m.player);
        }));
        for (HitStyle h : HitStyle.values()) {
            hits.settings.add(toggle("hit_" + low(h), () -> c.hitOn(h), v -> c.hitStyles.put(h.name(), v)));
        }
        hits.settings.add(slider("hitamount", 2, 60, 1, () -> (float) c.hitParticles, v -> c.hitParticles = Math.round(v), Fmt.INT));
        hits.settings.add(slider("hitsize", 0.4f, 3f, 0.1f, () -> c.hitSize, v -> c.hitSize = v, Fmt.TIMES));
        hits.settings.add(slider("hitduration", 0.4f, 3f, 0.1f, () -> c.hitDuration, v -> c.hitDuration = v, Fmt.TIMES));
        colorPair(hits, "colorsource", () -> c.hitColorSource, v -> c.hitColorSource = v, "owncolor", () -> c.hitColor, v -> c.hitColor = v);
        out.add(hits);

        Module totem = mod("totem", "combat", "ring", () -> c.totemEffects, v -> c.totemEffects = v,
            choice("totemstyle", VisualsConfig.TotemStyle.values(), () -> c.totemStyle, v -> c.totemStyle = v, "totem"),
            action("totemtest", t("do.test"), () -> {
                Minecraft m = mc();
                if (m.player != null && m.level != null) {
                    Vec3 look = m.player.getLookAngle();
                    TotemEffects.preview(m.level, m.player.getX() + look.x * 3.5, m.player.getY(), m.player.getZ() + look.z * 3.5,
                        m.player.getYRot() + 180f, c.totemStyle);
                }
                m.setScreen(null);
            }));
        colorPair(totem, "totemcolorsource", () -> c.totemColorSource, v -> c.totemColorSource = v, "totemcolor", () -> c.totemColor, v -> c.totemColor = v);
        totem.settings.add(slider("totemsize", 0.4f, 2.5f, 0.1f, () -> c.totemSize, v -> c.totemSize = v, Fmt.TIMES));
        totem.settings.add(slider("totemcount", 0.2f, 2.5f, 0.1f, () -> c.totemCount, v -> c.totemCount = v, Fmt.TIMES));
        totem.settings.add(slider("totemduration", 0.4f, 2.5f, 0.1f, () -> c.totemDuration, v -> c.totemDuration = v, Fmt.TIMES));
        totem.settings.add(toggle("totemsound", () -> c.totemSound, v -> c.totemSound = v));
        totem.settings.add(toggle("totemothers", () -> c.totemOthers, v -> c.totemOthers = v));
        out.add(totem);

        Module target = mod("target", "combat", "users", () -> c.targetEsp, v -> c.targetEsp = v,
            choice("espstyle", EspStyle.values(), () -> c.espStyle, v -> c.espStyle = v, "esp"));
        colorPair(target, "colorsource", () -> c.espColorSource, v -> c.espColorSource = v, "owncolor", () -> c.espColor, v -> c.espColor = v);
        target.settings.add(slider("espthickness", 0.4f, 4f, 0.1f, () -> c.espThickness, v -> c.espThickness = v, Fmt.TIMES));
        target.settings.add(slider("espalpha", 0.15f, 1f, 0.05f, () -> c.espAlpha, v -> c.espAlpha = v, Fmt.PERCENT));
        target.settings.add(slider("espsize", 0.8f, 1.6f, 0.05f, () -> c.espSize, v -> c.espSize = v, Fmt.PERCENT));
        out.add(target);
        out.add(mod("targethud", "combat", "monitor", () -> c.targetHud, v -> c.targetHud = v));
        out.add(mod("combathud", "combat", "burst", () -> c.combatHud, v -> c.combatHud = v));

        // ---- Player
        Module free = mod("freelook", "player", "expand", () -> c.freeLook, v -> c.freeLook = v,
            choice("freelookmode", VisualsConfig.FreeLookMode.values(), () -> c.freeLookMode, v -> c.freeLookMode = v, "freelookmode"),
            toggle("freelookthird", () -> c.freeLookThird, v -> c.freeLookThird = v));
        free.bind = WinVisuals.freeLookKey();
        out.add(free);
        Module quick = mod("quick", "player", "bolt", null, null);
        for (QuickCommands.Entry e : QuickCommands.ENTRIES) {
            quick.settings.add(action("qc_" + e.id(), t("do.run"), () -> QuickCommands.run(e)));
        }
        out.add(quick);
        FriendStore.Settings fs = Friends.settings();
        Module friends = mod("friends", "player", "users", () -> fs.enabled, v -> { fs.enabled = v; Friends.save(); },
            action("friendsopen", t("do.open"), () -> mc().setScreen(new FriendsScreen())),
            toggle("friendmarker", () -> fs.marker, v -> { fs.marker = v; Friends.save(); }),
            toggle("friendname", () -> fs.showName, v -> { fs.showName = v; Friends.save(); }),
            toggle("frienddist", () -> fs.showDistance, v -> { fs.showDistance = v; Friends.save(); }),
            toggle("friendarrow", () -> fs.arrow, v -> { fs.arrow = v; Friends.save(); }),
            slider("friendsize", 0.6f, 2f, 0.1f, () -> fs.size, v -> { fs.size = v; Friends.save(); }, Fmt.TIMES),
            slider("friendalpha", 0.2f, 1f, 0.05f, () -> fs.alpha, v -> { fs.alpha = v; Friends.save(); }, Fmt.PERCENT),
            toggle("friendhud", () -> fs.hud, v -> { fs.hud = v; Friends.save(); }),
            toggle("friendcompact", () -> fs.hudCompact, v -> { fs.hudCompact = v; Friends.save(); }));
        friends.bind = WinVisuals.friendsKey();
        out.add(friends);
        out.add(mod("jump", "player", "arrow_up", () -> c.jumpEffects, v -> c.jumpEffects = v,
            choice("jumpstyle", VisualsConfig.LandingStyle.values(), () -> c.jumpStyle, v -> c.jumpStyle = v, "landing"),
            slider("jumpsize", 0.4f, 2.5f, 0.1f, () -> c.jumpSize, v -> c.jumpSize = v, Fmt.TIMES)));
        out.add(mod("landing", "player", "ring", () -> c.landingEffects, v -> c.landingEffects = v,
            choice("landingstyle", VisualsConfig.LandingStyle.values(), () -> c.landingStyle, v -> c.landingStyle = v, "landing"),
            slider("landingsize", 0.4f, 2.5f, 0.1f, () -> c.landingSize, v -> c.landingSize = v, Fmt.TIMES)));

        // ---- Style (cosmetics)
        out.add(mod("halo", "style", "ring", () -> c.cosmeticHalo, v -> c.cosmeticHalo = v));
        out.add(mod("hat", "style", "burst", () -> c.cosmeticHat, v -> c.cosmeticHat = v,
            choice("hatstyle", VisualsConfig.HatStyle.values(), () -> c.hatStyle, v -> c.hatStyle = v, "hatstyle")));
        out.add(mod("glasses", "style", "users", () -> c.glasses != VisualsConfig.GlassesStyle.OFF, v -> {
            c.glasses = v ? VisualsConfig.GlassesStyle.values()[Math.min(1, VisualsConfig.GlassesStyle.values().length - 1)]
                : VisualsConfig.GlassesStyle.OFF;
        }, choice("glasses", VisualsConfig.GlassesStyle.values(), () -> c.glasses, v -> c.glasses = v, "glasses")));
        out.add(mod("wings", "style", "sparkle", () -> c.cosmeticWings, v -> c.cosmeticWings = v));
        out.add(mod("cape", "style", "cloud", () -> c.cosmeticCape, v -> c.cosmeticCape = v,
            choice("capedesign", VisualsConfig.CapeDesign.values(), () -> c.capeDesign, v -> c.capeDesign = v, "capedesign")));
        out.add(mod("mask", "style", "users", () -> c.cosmeticMask, v -> c.cosmeticMask = v));
        out.add(mod("aura", "style", "spiral", () -> c.cosmeticAura, v -> c.cosmeticAura = v,
            choice("aurastyle", VisualsConfig.AuraStyle.values(), () -> c.auraStyle, v -> c.auraStyle = v, "aurastyle")));
        out.add(mod("glow", "style", "sun", () -> c.cosmeticGlow, v -> c.cosmeticGlow = v));

        // ---- Screen
        Module cross = mod("crosshair", "screen", "ring", () -> c.crosshair, v -> c.crosshair = v,
            choice("crossstyle", VisualsConfig.CrosshairStyle.values(), () -> c.crosshairStyle, v -> c.crosshairStyle = v, "cross"),
            slider("crosssize", 1, 15, 1, () -> (float) c.crosshairSize, v -> c.crosshairSize = Math.round(v), Fmt.INT),
            slider("crossgap", 0, 10, 1, () -> (float) c.crosshairGap, v -> c.crosshairGap = Math.round(v), Fmt.INT),
            slider("crossthick", 1, 4, 1, () -> (float) c.crosshairThickness, v -> c.crosshairThickness = Math.round(v), Fmt.INT));
        colorPair(cross, "crosscolorsource", () -> c.crosshairColorSource, v -> c.crosshairColorSource = v,
            "crosscolor", () -> c.crosshairColor, v -> c.crosshairColor = v);
        out.add(cross);
        out.add(mod("stretch", "screen", "expand", () -> c.stretch != VisualsConfig.Stretch.OFF, v -> {
            if (v) c.stretch = lastStretch;
            else {
                if (c.stretch != VisualsConfig.Stretch.OFF) lastStretch = c.stretch;
                c.stretch = VisualsConfig.Stretch.OFF;
            }
        }, choice("stretchratio", VisualsConfig.Stretch.values(), () -> c.stretch, v -> c.stretch = v, "stretch")));
        out.add(mod("showfps", "screen", "monitor", () -> c.showFps, v -> c.showFps = v));

        // ---- Interface
        out.add(mod("hud", "interface", "grid", () -> c.showHud, v -> c.showHud = v,
            action("hudedit", t("do.open"), () -> mc().setScreen(new HudEditorScreen(mc().screen)))));
        out.add(mod("armorhud", "interface", "cube", () -> c.armorHud, v -> c.armorHud = v));
        out.add(mod("keystrokes", "interface", "grid", () -> c.keystrokes, v -> c.keystrokes = v));
        out.add(mod("potionhud", "interface", "sparkle", () -> c.potionHud, v -> c.potionHud = v));
        out.add(mod("itemhud", "interface", "star", () -> c.itemHud, v -> c.itemHud = v));
        out.add(mod("damageind", "interface", "ring", () -> c.damageIndicator, v -> c.damageIndicator = v));
        out.add(mod("island", "interface", "sparkle", () -> c.showIsland, v -> c.showIsland = v,
            toggle("compactwm", () -> c.compactWatermark, v -> c.compactWatermark = v)));

        // ---- Render
        out.add(mod("character", "render", "users", () -> c.charModel, v -> c.charModel = v,
            action("charfile", t("do.open"), () -> mc().setScreen(new ModelPickScreen(mc().screen))),
            slider("charsize", 0.3f, 2f, 0.05f, () -> c.charSize, v -> c.charSize = v, Fmt.TIMES),
            slider("charturn", 0, 270, 90, () -> (float) c.charTurn, v -> c.charTurn = Math.round(v), Fmt.INT)));
        out.add(mod("hands", "render", "sparkle", () -> c.handView, v -> c.handView = v,
            choice("swingstyle", VisualsConfig.SwingStyle.values(), () -> c.swingStyle, v -> c.swingStyle = v, "swing"),
            slider("swingpower", 0.2f, 2f, 0.1f, () -> c.swingPower, v -> c.swingPower = v, Fmt.TIMES),
            slider("handx", -10, 10, 1, () -> (float) c.handX, v -> c.handX = Math.round(v), Fmt.INT),
            slider("handy", -10, 10, 1, () -> (float) c.handY, v -> c.handY = Math.round(v), Fmt.INT),
            slider("handz", -10, 10, 1, () -> (float) c.handZ, v -> c.handZ = Math.round(v), Fmt.INT),
            slider("handsize", 0.4f, 1.6f, 0.05f, () -> c.handSize, v -> c.handSize = v, Fmt.TIMES),
            slider("handtilt", -60, 60, 5, () -> c.handTilt, v -> c.handTilt = v, Fmt.INT)));
        out.add(mod("miniitems", "render", "cube", () -> c.miniItems, v -> c.miniItems = v,
            slider("minisize", 0.3f, 1f, 0.05f, () -> c.miniSize, v -> c.miniSize = v, Fmt.TIMES)));
        Module outline = mod("blockoutline", "render", "cube", () -> c.blockOutline, v -> c.blockOutline = v,
            choice("outlinestyle", VisualsConfig.OutlineStyle.values(), () -> c.outlineStyle, v -> c.outlineStyle = v, "outline"),
            slider("outlinewidth", 0.4f, 4f, 0.1f, () -> c.outlineWidth, v -> c.outlineWidth = v, Fmt.TIMES));
        colorPair(outline, "outlinecolorsource", () -> c.outlineColorSource, v -> c.outlineColorSource = v,
            "outlinecolor", () -> c.outlineColor, v -> c.outlineColor = v);
        out.add(outline);

        Module trails = mod("trails", "render", "spiral", () -> c.trails, v -> c.trails = v);
        for (TrailType type : TrailType.values()) {
            trails.settings.add(toggle("trail_" + low(type), () -> c.trailOn(type), v -> c.trailTypes.put(type.name(), v)));
        }
        trails.settings.add(slider("density", 1, 10, 1, () -> (float) c.trailDensity, v -> c.trailDensity = Math.round(v), Fmt.INT));
        trails.settings.add(slider("traillength", 0.3f, 3f, 0.1f, () -> c.trailLength, v -> c.trailLength = v, Fmt.TIMES));
        trails.settings.add(slider("trailfade", 0.4f, 3f, 0.1f, () -> c.trailFade, v -> c.trailFade = v, Fmt.TIMES));
        trails.settings.add(slider("trailsize", 0.3f, 3f, 0.1f, () -> c.trailSize, v -> c.trailSize = v, Fmt.TIMES));
        colorPair(trails, "colorsource", () -> c.trailColorSource, v -> c.trailColorSource = v, "owncolor", () -> c.trailColor, v -> c.trailColor = v);
        trails.settings.add(toggle("sprint", () -> c.trailOnlySprint, v -> c.trailOnlySprint = v));
        trails.settings.add(toggle("elytra", () -> c.trailElytra, v -> c.trailElytra = v));
        out.add(trails);

        Module particles = mod("particles", "render", "particles", null, null,
            choice("mode", ColorMode.values(), () -> c.colorMode, v -> c.colorMode = v, "mode"),
            color("color", () -> c.color, v -> {
                c.color = v;
                if (c.colorMode == ColorMode.RAINBOW || c.colorMode == ColorMode.PRESET) c.colorMode = ColorMode.SOLID;
            }),
            color("color2", () -> c.color2, v -> c.color2 = v).when(() -> c.colorMode == ColorMode.GRADIENT),
            choice("preset", Preset.values(), () -> c.preset, v -> c.preset = v, "preset").when(() -> c.colorMode == ColorMode.PRESET),
            choice("shape", DecorShape.values(), () -> c.decorShape, v -> c.decorShape = v, "shape"),
            slider("speed", 0.1f, 5f, 0.1f, () -> c.colorSpeed, v -> c.colorSpeed = v, Fmt.TIMES),
            slider("size", 0.3f, 3f, 0.1f, () -> c.particleSize, v -> c.particleSize = v, Fmt.TIMES),
            slider("pspeed", 0.3f, 3f, 0.1f, () -> c.particleSpeed, v -> c.particleSpeed = v, Fmt.TIMES),
            slider("plife", 0.4f, 3f, 0.1f, () -> c.particleLifetime, v -> c.particleLifetime = v, Fmt.TIMES),
            slider("pdensity", 0.25f, 3f, 0.05f, () -> c.particleDensity, v -> c.particleDensity = v, Fmt.PERCENT));
        out.add(particles);

        // ---- Extra overlays and screen effects (all off by default)
        out.add(mod("nametags", "player", "users", () -> c.nametags, v -> c.nametags = v,
            toggle("nametaghead", () -> c.nametagHead, v -> c.nametagHead = v),
            toggle("nametaghealth", () -> c.nametagHealth, v -> c.nametagHealth = v)));
        out.add(mod("effectcolor", "style", "palette", () -> c.globalColorOn, v -> c.globalColorOn = v,
            color("effectcolorpick", () -> c.globalColor, v -> c.globalColor = v),
            action("effectcolorrandom", t("do.apply"), () -> {
                c.globalColor = String.format("%06X", java.awt.Color.HSBtoRGB(new java.util.Random().nextFloat(), 0.7f, 1f) & 0xFFFFFF);
                c.globalColorOn = true;
            })));
        out.add(mod("infoline", "interface", "monitor", () -> c.infoLine, v -> c.infoLine = v,
            toggle("infofps", () -> c.infoFps, v -> c.infoFps = v),
            toggle("infocoords", () -> c.infoCoords, v -> c.infoCoords = v),
            toggle("infotime", () -> c.infoTime, v -> c.infoTime = v),
            toggle("infoping", () -> c.infoPing, v -> c.infoPing = v)));
        out.add(mod("modulelist", "interface", "grid", () -> c.moduleList, v -> c.moduleList = v));
        out.add(mod("notifications", "interface", "bolt", () -> c.notifications, v -> c.notifications = v));
        out.add(mod("motionblur", "screen", "spiral", () -> c.motionBlur, v -> c.motionBlur = v,
            slider("mblurstrength", 0.1f, 1f, 0.05f, () -> c.motionBlurStrength, v -> c.motionBlurStrength = v, Fmt.PERCENT)));

        Module packs = mod("resources", "render", "cube", () -> c.renderPack != VisualsConfig.RenderPack.OFF,
            v -> selectRenderPack(v ? VisualsConfig.RenderPack.PLAYER_FOCUS : VisualsConfig.RenderPack.OFF));
        packs.settings.add(action("focuspack", t("do.apply"), () -> selectRenderPack(VisualsConfig.RenderPack.PLAYER_FOCUS)));
        packs.settings.add(action("beautypack", t("do.apply"), () -> selectRenderPack(VisualsConfig.RenderPack.PLAYER_BEAUTY)));
        packs.settings.add(action("clearpack", t("do.apply"), () -> selectRenderPack(VisualsConfig.RenderPack.OFF)));
        packs.settings.add(info("activepack", () -> t("pack." + low(c.renderPack))));
        out.add(packs);
        out.add(mod("colorgrade", "render", "palette", () -> c.colorTemperature != VisualsConfig.ColorTemperature.NEUTRAL || c.colorSaturation < 0.999f,
            v -> {
                if (!v) {
                    c.colorTemperature = VisualsConfig.ColorTemperature.NEUTRAL;
                    c.colorSaturation = 1f;
                } else if (c.colorTemperature == VisualsConfig.ColorTemperature.NEUTRAL && c.colorSaturation >= 0.999f) {
                    c.colorTemperature = VisualsConfig.ColorTemperature.WARM;
                }
            },
            choice("colortemp", VisualsConfig.ColorTemperature.values(), () -> c.colorTemperature, v -> c.colorTemperature = v, "temperature"),
            slider("saturation", 0.5f, 1f, 0.05f, () -> c.colorSaturation, v -> c.colorSaturation = v, Fmt.PERCENT)));

        // ---- Misc
        Module perf = mod("performance", "misc", "bolt", () -> c.perfMode != VisualsConfig.PerfMode.OFF,
            v -> c.perfMode = v ? VisualsConfig.PerfMode.AUTO : VisualsConfig.PerfMode.OFF);
        for (Profiles.Builtin profile : Profiles.Builtin.values()) {
            perf.settings.add(action("profile_" + low(profile), t("do.apply"), () -> Profiles.apply(profile)));
        }
        for (int i = 1; i <= 3; i++) {
            int slot = i;
            perf.settings.add(action("slot" + slot + "save", t("do.save"), () -> Profiles.save(slot)));
            perf.settings.add(action("slot" + slot + "load", t("do.apply"), () -> Profiles.load(slot)).when(() -> Profiles.exists(slot)));
        }
        perf.settings.add(choice("perfmode", VisualsConfig.PerfMode.values(), () -> c.perfMode, v -> {
            c.perfMode = v;
            c.perfProfileApplied = 0;
        }, "perf"));
        perf.settings.add(slider("targetfps", 30, 144, 5, () -> (float) c.targetFps, v -> c.targetFps = Math.round(v), Fmt.INT));
        perf.settings.add(toggle("tune", () -> c.tuneGameSettings, v -> c.tuneGameSettings = v));
        perf.settings.add(action("applynow", t("do.apply"), () -> GameTuner.apply(mc(), c)));
        perf.settings.add(slider("intensityfx", 0.2f, 2f, 0.05f, () -> c.effectIntensity, v -> c.effectIntensity = v, Fmt.PERCENT));
        perf.settings.add(slider("maxparticles", 40, 1000, 20, () -> (float) c.maxParticles, v -> c.maxParticles = Math.round(v), Fmt.INT));
        perf.settings.add(slider("distance", 16, 96, 4, () -> (float) c.effectDistance, v -> c.effectDistance = Math.round(v), Fmt.INT));
        perf.settings.add(toggle("reduced", () -> c.reducedParticles, v -> c.reducedParticles = v));
        perf.settings.add(info("stats", () -> Math.round(PerfGovernor.fps()) + " FPS, Q" + (PerfGovernor.MAX_LEVEL - PerfGovernor.level())));
        perf.settings.add(info("cpuramstats", Modules::cpuRamStats));
        perf.settings.add(info("gpufpsstats", Modules::gpuFpsStats));
        out.add(perf);

        out.add(mod("general", "misc", "gear", () -> c.enabled, v -> c.enabled = v,
            toggle("others", () -> c.showOthers, v -> c.showOthers = v),
            toggle("animations", () -> c.uiAnimations, v -> c.uiAnimations = v),
            toggle("compact", () -> c.compactUi, v -> c.compactUi = v)));
        out.add(mod("titlewall", "misc", "moon", () -> c.titleWallpaper, v -> c.titleWallpaper = v));
        XmasFxModules.addTo(out);
        return out;
    }

    private static DecorShape parseShape(String name) {
        try {
            return DecorShape.valueOf(name);
        } catch (IllegalArgumentException | NullPointerException e) {
            return DecorShape.STAR;
        }
    }
}
