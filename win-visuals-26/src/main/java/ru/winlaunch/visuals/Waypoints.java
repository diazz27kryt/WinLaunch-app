package ru.winlaunch.visuals;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Waypoints: named, coloured points that are saved per world (server address or singleplayer world name).
 * They are drawn on the HUD as a marker with a name and the distance, with an arrow at the screen edge
 * when the point is off screen, and optionally as a vertical beam in the world.
 */
public final class Waypoints {
    private Waypoints() {}

    /** One saved point. Plain fields so that Gson can read and write it. */
    public static final class Waypoint {
        public String world = "";
        public String dim = "overworld";
        public String name = "";
        public String color = "9B6BFF";
        public int x, y, z;
        public boolean visible = true;
        public String id = "";
        public boolean shot;

        public int rgb() {
            return VisualsConfig.hex(color, 0x9B6BFF);
        }
    }

    /** Colours given to new points one after another. */
    public static final int[] PALETTE = {0x9B6BFF, 0x4C9EFF, 0x4CD964, 0xFFC93C, 0xFF4D6D, 0x5CF2C0, 0xFF8FB8, 0xF28A3C};

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("winvisuals-waypoints.json");
    private static final Type LIST_TYPE = new TypeToken<ArrayList<Waypoint>>() {}.getType();
    private static final List<Waypoint> ALL = new ArrayList<>();
    private static boolean loaded;

    // ------------------------------------------------------------------ storage

    private static void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        try {
            if (Files.isReadable(FILE)) {
                List<Waypoint> read = GSON.fromJson(Files.readString(FILE), LIST_TYPE);
                if (read != null) {
                    for (Waypoint w : read) {
                        if (w == null) continue;
                        if (w.id == null || w.id.isEmpty()) w.id = java.util.UUID.randomUUID().toString();
                        ALL.add(w);
                    }
                }
            }
        } catch (Exception e) {
            WinVisuals.LOGGER.warn("Could not read winvisuals-waypoints.json", e);
        }
    }

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(ALL, LIST_TYPE));
        } catch (IOException e) {
            WinVisuals.LOGGER.warn("Could not save winvisuals-waypoints.json", e);
        }
    }

    /** Identifies the world the player is in: the server address or the singleplayer world name. */
    public static String worldKey(Minecraft mc) {
        if (mc.getCurrentServer() != null) return "srv:" + mc.getCurrentServer().ip;
        if (mc.getSingleplayerServer() != null) return "sp:" + mc.getSingleplayerServer().getWorldData().getLevelName();
        return "local";
    }

    /** Short dimension name such as "overworld", "the_nether" or "the_end" (namespace removed). */
    public static String dimKey(Minecraft mc) {
        if (mc.level == null) return "overworld";
        String s = mc.level.dimension().toString();
        int slash = s.lastIndexOf('/');
        String id = slash >= 0 ? s.substring(slash + 1) : s;
        id = id.replace("]", "").trim();
        int colon = id.indexOf(':');
        return colon >= 0 ? id.substring(colon + 1) : id;
    }

    /** Waypoints of the world the player is in (every dimension), in the order they were added. */
    public static List<Waypoint> inWorld(Minecraft mc) {
        ensureLoaded();
        String key = worldKey(mc);
        List<Waypoint> out = new ArrayList<>();
        for (Waypoint w : ALL) {
            if (key.equals(w.world)) out.add(w);
        }
        return out;
    }

    /** Adds a point at the player's feet and returns it. */
    public static Waypoint addHere(Minecraft mc, String name) {
        ensureLoaded();
        LocalPlayer p = mc.player;
        if (p == null) return null;
        List<Waypoint> mine = inWorld(mc);
        Waypoint w = new Waypoint();
        w.id = java.util.UUID.randomUUID().toString();
        w.world = worldKey(mc);
        w.dim = dimKey(mc);
        w.x = (int) Math.floor(p.getX());
        w.y = (int) Math.floor(p.getY());
        w.z = (int) Math.floor(p.getZ());
        w.name = name == null || name.isBlank() ? "Точка " + (mine.size() + 1) : name;
        w.color = String.format("%06X", PALETTE[mine.size() % PALETTE.length]);
        ALL.add(w);
        save();
        return w;
    }

    public static void remove(Waypoint w) {
        ALL.remove(w);
        try {
            Files.deleteIfExists(shotFile(w));
        } catch (IOException ignored) {
            // the picture stays on disk, harmless
        }
        dropTexture(w);
        save();
    }

    // ------------------------------------------------------------------ screenshots

    private static final int SHOT_WIDTH = 192;
    private static final java.util.Map<String, Identifier> TEXTURES = new java.util.HashMap<>();
    private static final java.util.Set<String> NO_TEXTURE = new java.util.HashSet<>();
    private static Waypoint pending;
    private static Runnable after;
    private static int shotWait;
    private static boolean prevHideGui;

    public static Path shotFile(Waypoint w) {
        return FILE.getParent().resolve("winvisuals-waypoints").resolve(w.id + ".png");
    }

    /**
     * Takes a picture of the world for the point: the interface is hidden for a few ticks, the picture is
     * shrunk and saved, then {@code done} runs. The player must be in the world with no screen open.
     */
    public static void requestShot(Waypoint w, Runnable done) {
        pending = w;
        after = done;
        shotWait = -1;
    }

    /** Called every client tick. */
    public static void tickShot(Minecraft mc) {
        if (pending == null) return;
        if (mc.level == null || mc.player == null) {
            pending = null;
            after = null;
            return;
        }
        if (mc.gui.screen() != null) return;
        if (shotWait < 0) {
            prevHideGui = mc.gui.hud.isHidden();
            if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
            shotWait = 3;
            return;
        }
        if (--shotWait > 0) return;
        Waypoint w = pending;
        Runnable done = after;
        pending = null;
        after = null;
        try {
            Screenshot.takeScreenshot(mc.getMainRenderTarget(), image -> {
                try {
                    saveThumbnail(image, shotFile(w));
                    w.shot = true;
                    save();
                } catch (Exception e) {
                    WinVisuals.LOGGER.warn("Could not save the waypoint picture", e);
                } finally {
                    image.close();
                }
                mc.execute(() -> {
                    dropTexture(w);
                    if (done != null) done.run();
                });
            });
        } catch (RuntimeException e) {
            WinVisuals.LOGGER.warn("Could not take the waypoint picture", e);
            if (done != null) done.run();
        } finally {
            if (mc.gui.hud.isHidden() != prevHideGui) mc.gui.hud.toggle();
        }
    }

    private static void saveThumbnail(NativeImage src, Path file) throws IOException {
        int sw = src.getWidth(), sh = src.getHeight();
        int tw = Math.min(SHOT_WIDTH, sw);
        int th = Math.max(1, Math.round(tw * (sh / (float) sw)));
        NativeImage out = new NativeImage(tw, th, false);
        try {
            for (int y = 0; y < th; y++) {
                int y0 = y * sh / th, y1 = Math.max(y0 + 1, (y + 1) * sh / th);
                for (int x = 0; x < tw; x++) {
                    int x0 = x * sw / tw, x1 = Math.max(x0 + 1, (x + 1) * sw / tw);
                    long c0 = 0, c1 = 0, c2 = 0;
                    int n = 0;
                    for (int yy = y0; yy < y1; yy++) {
                        for (int xx = x0; xx < x1; xx++) {
                            int px = src.getPixel(xx, yy);
                            c0 += px & 255;
                            c1 += (px >> 8) & 255;
                            c2 += (px >> 16) & 255;
                            n++;
                        }
                    }
                    out.setPixel(x, y, 0xFF000000 | ((int) (c2 / n) << 16) | ((int) (c1 / n) << 8) | (int) (c0 / n));
                }
            }
            Files.createDirectories(file.getParent());
            out.writeToFile(file);
        } finally {
            out.close();
        }
    }

    /** Texture with the point's picture, or null when there is none. */
    public static Identifier shotTexture(Waypoint w) {
        if (!w.shot || w.id.isEmpty() || NO_TEXTURE.contains(w.id)) return null;
        Identifier id = TEXTURES.get(w.id);
        if (id != null) return id;
        Path file = shotFile(w);
        if (!Files.isReadable(file)) {
            NO_TEXTURE.add(w.id);
            return null;
        }
        try (java.io.InputStream in = Files.newInputStream(file)) {
            NativeImage image = NativeImage.read(in);
            id = Identifier.fromNamespaceAndPath("winvisuals", "wpshot/" + w.id);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "winvisuals waypoint", image));
            TEXTURES.put(w.id, id);
            return id;
        } catch (Exception e) {
            NO_TEXTURE.add(w.id);
            return null;
        }
    }

    private static void dropTexture(Waypoint w) {
        NO_TEXTURE.remove(w.id);
        Identifier id = TEXTURES.remove(w.id);
        if (id != null) Minecraft.getInstance().getTextureManager().release(id);
    }

    // ------------------------------------------------------------------ helpers

    /** "342 м" or "1.2 км". */
    public static String distanceText(double blocks) {
        if (blocks < 1000.0) return Math.round(blocks) + " м";
        double km = blocks / 1000.0;
        return (km < 10.0 ? String.format(java.util.Locale.ROOT, "%.1f", km) : String.valueOf(Math.round(km))) + " км";
    }

    /** Distance from the player to a point, ignoring dimensions. */
    public static double distance(LocalPlayer p, Waypoint w) {
        double dx = w.x + 0.5 - p.getX(), dy = w.y + 0.5 - p.getY(), dz = w.z + 0.5 - p.getZ();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /**
     * Angle for an arrow pointing at the point as seen from above: 0 is straight ahead, positive is to the
     * right, in radians.
     */
    public static double relativeAngle(LocalPlayer p, Waypoint w, float partial) {
        double dx = w.x + 0.5 - p.getX(), dz = w.z + 0.5 - p.getZ();
        double target = Math.toDegrees(Math.atan2(-dx, dz));
        double rel = target - p.getViewYRot(partial);
        rel = ((rel + 540.0) % 360.0) - 180.0;
        return Math.toRadians(rel);
    }

    /** Fills a triangle with the given corners (screen units, scanline fill). */
    public static void fillTriangle(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, float x2, float y2, int color) {
        float minY = Math.min(y0, Math.min(y1, y2)), maxY = Math.max(y0, Math.max(y1, y2));
        float[] xs = {x0, x1, x2}, ys = {y0, y1, y2};
        for (int y = (int) Math.floor(minY); y <= (int) Math.ceil(maxY); y++) {
            float sy = y + 0.5f;
            float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
            for (int i = 0; i < 3; i++) {
                int j = (i + 1) % 3;
                float ya = ys[i], yb = ys[j];
                if ((sy < Math.min(ya, yb)) || (sy > Math.max(ya, yb)) || ya == yb) continue;
                float x = xs[i] + (sy - ya) / (yb - ya) * (xs[j] - xs[i]);
                lo = Math.min(lo, x);
                hi = Math.max(hi, x);
            }
            if (hi >= lo) g.fill(Math.round(lo), y, Math.max(Math.round(lo) + 1, Math.round(hi)), y + 1, color);
        }
    }

    /** An arrow that points along the angle (0 = up, positive = right). */
    public static void arrow(GuiGraphicsExtractor g, float cx, float cy, float size, double angle, int color) {
        float dx = (float) Math.sin(angle), dy = (float) -Math.cos(angle);
        float px = -dy, py = dx;
        fillTriangle(g, cx + dx * size, cy + dy * size,
            cx - dx * size * 0.7f + px * size * 0.75f, cy - dy * size * 0.7f + py * size * 0.75f,
            cx - dx * size * 0.25f, cy - dy * size * 0.25f, color);
        fillTriangle(g, cx + dx * size, cy + dy * size,
            cx - dx * size * 0.7f - px * size * 0.75f, cy - dy * size * 0.7f - py * size * 0.75f,
            cx - dx * size * 0.25f, cy - dy * size * 0.25f, color);
    }

    /** A filled diamond. */
    public static void diamond(GuiGraphicsExtractor g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int half = r - Math.abs(dy);
            g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }

    // ------------------------------------------------------------------ HUD

    /** Projects a world point to the screen. Returns {screenX, screenY, depth, camX, camY} or null. */
    private static double[] project(Minecraft mc, LocalPlayer p, float partial, double wx, double wy, double wz, int sw, int sh) {
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        float yaw, pitch;
        if (FreeLook.active()) {
            yaw = FreeLook.yaw();
            pitch = FreeLook.pitch();
        } else {
            yaw = p.getViewYRot(partial);
            pitch = p.getViewXRot(partial);
        }
        if (mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT) {
            yaw += 180f;
            pitch = -pitch;
        }
        double ya = Math.toRadians(yaw), pa = Math.toRadians(pitch);
        double fx = -Math.sin(ya) * Math.cos(pa), fy = -Math.sin(pa), fz = Math.cos(ya) * Math.cos(pa);
        double rx = -Math.cos(ya), rz = -Math.sin(ya);
        double ux = -rz * fy, uy = rz * fx - rx * fz, uz = rx * fy;
        double dx = wx - cam.x, dy = wy - cam.y, dz = wz - cam.z;
        double camX = dx * rx + dz * rz;
        double camY = dx * ux + dy * uy + dz * uz;
        double depth = dx * fx + dy * fy + dz * fz;
        double tan = Math.tan(Math.toRadians(mc.options.fov().get()) / 2.0);
        double aspect = sw / (double) Math.max(1, sh);
        if (depth < 0.05) return new double[] {Double.NaN, Double.NaN, depth, camX, camY};
        double nx = camX / depth / (tan * aspect);
        double ny = camY / depth / tan;
        return new double[] {sw / 2.0 * (1.0 + nx), sh / 2.0 * (1.0 - ny), depth, camX, camY};
    }

    public static void renderHud(GuiGraphicsExtractor gui, Minecraft mc, VisualsConfig cfg, float partial) {
        if (!cfg.waypoints || mc.player == null || mc.level == null || mc.gui.hud.isHidden()) return;
        List<Waypoint> list = inWorld(mc);
        if (list.isEmpty()) return;
        LocalPlayer p = mc.player;
        String dim = dimKey(mc);
        int sw = gui.guiWidth(), sh = gui.guiHeight();
        int r = Math.max(3, Math.round(4f * cfg.wpSize));
        int margin = 14 + r;
        for (Waypoint w : list) {
            if (!w.visible || !dim.equals(w.dim)) continue;
            double dist = distance(p, w);
            if (cfg.wpMaxDist > 0 && dist > cfg.wpMaxDist) continue;
            double[] s = project(mc, p, partial, w.x + 0.5, w.y + 1.0, w.z + 0.5, sw, sh);
            if (s == null) continue;
            int rgb = w.rgb();
            int color = 0xFF000000 | rgb;
            boolean on = !Double.isNaN(s[0]) && s[0] >= margin && s[0] <= sw - margin && s[1] >= margin && s[1] <= sh - margin;
            if (on) {
                int cx = (int) Math.round(s[0]), cy = (int) Math.round(s[1]);
                diamond(gui, cx, cy, r + 1, 0xCC000000);
                diamond(gui, cx, cy, r, color);
                diamond(gui, cx, cy, Math.max(1, r - 2), 0xFFFFFFFF);
                String label = w.name;
                int ly = cy - r - 12;
                int lw = mc.font.width(label);
                gui.fill(cx - lw / 2 - 3, ly - 2, cx + (lw + 1) / 2 + 3, ly + 10, 0x80000000);
                gui.text(mc.font, label, cx - lw / 2, ly, color, false);
                if (cfg.wpDistance) {
                    String d = distanceText(dist);
                    gui.text(mc.font, d, cx - mc.font.width(d) / 2, cy + r + 4, 0xFFE8ECF6, true);
                }
            } else {
                // Off screen: an arrow on the edge that points towards the point.
                double dx, dy;
                if (Double.isNaN(s[0])) {
                    dx = s[3];
                    dy = -s[4];
                } else {
                    dx = s[0] - sw / 2.0;
                    dy = s[1] - sh / 2.0;
                }
                double len = Math.sqrt(dx * dx + dy * dy);
                if (len < 1e-6) {
                    dx = 0;
                    dy = -1;
                    len = 1;
                }
                dx /= len;
                dy /= len;
                double hx = sw / 2.0 - margin, hy = sh / 2.0 - margin;
                double k = Math.min(Math.abs(dx) < 1e-6 ? 1e9 : hx / Math.abs(dx), Math.abs(dy) < 1e-6 ? 1e9 : hy / Math.abs(dy));
                float ex = (float) (sw / 2.0 + dx * k), ey = (float) (sh / 2.0 + dy * k);
                double ang = Math.atan2(dx, -dy);
                arrow(gui, ex, ey, r + 3, ang, 0xCC000000);
                arrow(gui, ex, ey, r + 2, ang, color);
                if (cfg.wpDistance) {
                    String d = distanceText(dist);
                    int tx = Math.round(ex) - mc.font.width(d) / 2;
                    tx = Math.max(2, Math.min(sw - mc.font.width(d) - 2, tx));
                    int ty = ey < sh / 2f ? Math.round(ey) + r + 6 : Math.round(ey) - r - 14;
                    gui.text(mc.font, d, tx, ty, 0xFFE8ECF6, true);
                }
            }
        }
    }

    // ------------------------------------------------------------------ world

    private static long beamFrames = 0;

    public static long beamFrames() {
        return beamFrames;
    }

    /** Vertical beams, drawn with the game's depth-tested lines. */
    public static void renderWorld(float partial) {
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled || !cfg.waypoints || !cfg.wpBeam) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        String dim = dimKey(mc);
        for (Waypoint w : inWorld(mc)) {
            if (!w.visible || !dim.equals(w.dim)) continue;
            double dist = distance(mc.player, w);
            if (dist < 3.0 || dist > 400.0 || (cfg.wpMaxDist > 0 && dist > cfg.wpMaxDist)) continue;
            int rgb = w.rgb();
            int color = 0xB0000000 | rgb;
            double x = w.x + 0.5, z = w.z + 0.5, y = w.y;
            Gizmos.line(new Vec3(x, y, z), new Vec3(x, y + 90.0, z), color, 3.0f * cfg.wpSize);
            int steps = 20;
            for (int i = 0; i < steps; i++) {
                double a0 = Math.PI * 2.0 * i / steps, a1 = Math.PI * 2.0 * (i + 1) / steps;
                Gizmos.line(new Vec3(x + Math.cos(a0) * 0.45, y + 0.05, z + Math.sin(a0) * 0.45),
                    new Vec3(x + Math.cos(a1) * 0.45, y + 0.05, z + Math.sin(a1) * 0.45), color, 2.5f);
            }
            beamFrames++;
        }
    }
}
