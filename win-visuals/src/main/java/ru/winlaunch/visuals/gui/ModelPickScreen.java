package ru.winlaunch.visuals.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import ru.winlaunch.visuals.model.CharacterModel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/** Tap a model file from the phone's Download folder; nothing has to be moved by hand. */
public final class ModelPickScreen extends Screen {
    private final Screen parent;
    private final List<Path> files = new ArrayList<>();
    private boolean denied;
    private int page;
    private Component message;

    public ModelPickScreen(Screen parent) {
        super(Component.translatable("winvisuals.model.title"));
        this.parent = parent;
        scan();
    }

    /** The files offered, one per name: the Download folders first, then the models used before. */
    private void scan() {
        Map<String, Path> found = new LinkedHashMap<>();
        List<Path> dirs = List.of(Path.of("/storage/emulated/0/Download"), Path.of("/sdcard/Download"),
            Path.of(System.getProperty("user.home", "."), "Downloads"), CharacterModel.folder());
        for (Path dir : dirs) {
            if (!Files.isDirectory(dir)) continue;
            try (Stream<Path> list = Files.list(dir)) {
                list.filter(Files::isRegularFile).forEach(p -> {
                    String n = p.getFileName().toString();
                    String low = n.toLowerCase(Locale.ROOT);
                    if (low.endsWith(".glb") || low.endsWith(".zip")) found.putIfAbsent(n, p);
                });
            } catch (IOException | RuntimeException e) {
                denied = true;
            }
        }
        files.addAll(found.values());
        files.sort((a, b) -> a.getFileName().toString().compareToIgnoreCase(b.getFileName().toString()));
    }

    public int fileCount() {
        return files.size();
    }

    private int rows() {
        return Math.max(1, (height - 90) / 22);
    }

    @Override
    protected void init() {
        int w = Math.min(300, width - 20), x = (width - w) / 2;
        int rows = rows();
        page = Math.max(0, Math.min(page, (files.size() - 1) / rows));
        for (int i = 0; i < rows && page * rows + i < files.size(); i++) {
            Path file = files.get(page * rows + i);
            addRenderableWidget(Button.builder(Component.literal(file.getFileName().toString()), b -> pick(file))
                .bounds(x, 34 + i * 22, w, 20).build());
        }
        int by = height - 28;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> turn(-1)).bounds(x, by, 30, 20).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> turn(1)).bounds(x + w - 30, by, 30, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
            .bounds(x + 36, by, w - 72, 20).build());
    }

    private void turn(int step) {
        page += step;
        rebuildWidgets();
    }

    private void pick(Path file) {
        String error = CharacterModel.use(file);
        message = Component.translatable(error == null ? "winvisuals.model.ok" : "winvisuals.model.err." + error);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 10, 0xFFFFFFFF);
        if (files.isEmpty()) {
            g.drawCenteredString(font, Component.translatable(denied ? "winvisuals.model.denied" : "winvisuals.model.none"),
                width / 2, height / 2, 0xFFB4B8C6);
        }
        if (message != null) g.drawCenteredString(font, message, width / 2, height - 42, 0xFFFFC83A);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
