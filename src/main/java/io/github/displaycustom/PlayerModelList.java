package io.github.displaycustom;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import io.github.displaycustom.ggui.api.GguiControlEvent;
import io.github.displaycustom.ggui.api.GguiPanelEvent;
import io.github.displaycustom.ggui.api.GguiService;
import io.github.displaycustom.ggui.api.GguiService.ControlUpdate;
import io.github.displaycustom.ggui.api.PanelBuilder;
import io.github.displaycustom.ggui.api.PanelBuilder.Type;
import io.github.displaycustom.ggui.api.PanelRegistration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.scheduler.BukkitTask;
import org.joml.Matrix4f;

final class PlayerModelList implements Listener {
    static final int PAGE_SIZE = 6;
    static final float PREVIEW_WIDTH = .384f, PREVIEW_HEIGHT = .38f;
    private static final int INFO_LINES = 7;
    private static final String NAME = "player-model-list";
    private final DisplayCustomPlugin plugin;
    private final GguiService ggui;
    private final PanelRegistration registration;
    private final BukkitTask updateTask;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final Map<Model, ModelThumbnail> thumbnails = new IdentityHashMap<>();

    private static final class Session {
        final Player player;
        final List<Model> models;
        final List<Display> previews = new ArrayList<>();
        Location origin;
        int page, nextPreview, hovered = -1;
        boolean renderFailed;

        Session(Player player, List<Model> models) { this.player = player; this.models = models; }

        Model model(int slot) {
            int index = page * PAGE_SIZE + slot;
            return slot < 0 || index >= models.size() ? null : models.get(index);
        }

        void clearPreviews() {
            previews.forEach(Display::remove);
            previews.clear();
            nextPreview = 0;
        }
    }

    static boolean supportsInstalledApi() {
        try {
            GguiService.class.getMethod("view", Player.class, String.class);
            return true;
        } catch (NoSuchMethodException error) { return false; }
    }

    PlayerModelList(DisplayCustomPlugin plugin) {
        this.plugin = plugin;
        ggui = plugin.getServer().getServicesManager().load(GguiService.class);
        if (ggui == null) throw Messages.failure("error.ui.ggui");
        registration = ggui.register(plugin, layout());
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        updateTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    static PanelBuilder layout() {
        var builder = new PanelBuilder(NAME, "模型选择").size(2.4, 1.50).distance(2.18).permission("displaycustom.ui");
        builder.control("info", Type.GROUP_BOX, -.862, -.025, .615, 1.075, c -> c.text("模型信息"))
            .control("list", Type.LABEL, .30, .48, 1.68, .10, c -> c.text("模型列表"))
            .control("count", Type.LABEL, -.295, -.595, .47, .08, c -> {})
            .control("page", Type.UP_DOWN, .60, -.595, 1.10, .09,
                c -> c.property("min", 1).property("max", Integer.MAX_VALUE).value("1"))
            .control("empty", Type.LABEL, .28, .08, 1.46, .11, c -> c.property("visible", false));
        for (int i = 0; i < INFO_LINES; i++)
            builder.control("info-" + i, Type.LABEL, -.862, .31 - i * .116, .565, .08, c -> {});
        for (int i = 0; i < PAGE_SIZE; i++) {
            builder.control("preview-" + i, Type.BUTTON, cardX(i), cardY(i), PREVIEW_WIDTH, PREVIEW_HEIGHT,
                c -> c.property("visible", false));
            builder.control("use-" + i, Type.BUTTON, cardX(i) + .282, cardY(i), .156, .08,
                c -> c.property("visible", false));
        }
        return builder;
    }

    private static double cardX(int slot) { return -.355 + slot % 3 * .565; }
    private static double cardY(int slot) { return .225 - slot / 3 * .417; }
    static int pageCount(int size) { return Math.max(1, (size + PAGE_SIZE - 1) / PAGE_SIZE); }

    void open(Player player) {
        if (!registration.isRegistered() || !ggui.open(player, registration.id())) throw Messages.failure("error.ui.open");
    }

    @EventHandler
    public void panel(GguiPanelEvent event) {
        if (!registration.id().equals(event.getPanelId())) return;
        Player player = event.getPlayer();
        Session previous = sessions.remove(player.getUniqueId());
        if (previous != null) previous.clearPreviews();
        if (event.isOpening()) {
            var session = new Session(player, plugin.playerModels());
            sessions.put(player.getUniqueId(), session);
            updatePage(session);
        }
    }

    @EventHandler
    public void input(GguiControlEvent event) {
        if (!registration.id().equals(event.getPanelId())) return;
        Session session = sessions.get(event.getPlayer().getUniqueId());
        if (session == null || !session.player.hasPermission("displaycustom.ui")) return;
        String id = event.getControlId();
        if ("page".equals(id) && event.getInput() != GguiControlEvent.Input.RIGHT) {
            int page = Math.clamp(Integer.parseInt(event.getValue()) - 1, 0, pageCount(session.models.size()) - 1);
            if (page != session.page) {
                session.page = page;
                session.clearPreviews();
                updatePage(session);
            } else {
                ggui.updateControl(session.player, registration.id(), "page", new ControlUpdate(null, null, null, Integer.toString(page + 1)));
            }
        } else if (event.getInput() == GguiControlEvent.Input.LEFT) {
            Model model = session.model(slot(id));
            if (model == null) return;
            if (id.startsWith("preview-")) {
                showDetails(session.player, model);
            } else if (id.startsWith("use-")) {
                try {
                    plugin.selectPlayerModel(session.player, model.name());
                    updateButtons(session);
                } catch (IllegalArgumentException error) {
                    session.player.sendMessage(Component.text(plugin.blockError(session.player, error)));
                }
            }
        }
    }

    private static int slot(String id) {
        if (id == null || !(id.startsWith("preview-") || id.startsWith("use-"))) return -1;
        int slot = id.charAt(id.length() - 1) - '0';
        return slot >= 0 && slot < PAGE_SIZE ? slot : -1;
    }

    private String message(Player player, String key, Object... args) {
        return plugin.msg(player, "ui.models." + key, args);
    }

    private void updatePage(Session session) {
        var updates = new HashMap<String, ControlUpdate>();
        Player player = session.player;
        int pages = pageCount(session.models.size());
        updates.put("count", text(message(player, "count", session.models.size())));
        updates.put("page", new ControlUpdate(message(player,"page", "{value}", pages), null, pages > 1,
            Integer.toString(session.page + 1)));
        updates.put("empty", new ControlUpdate(message(player, "empty"), session.models.isEmpty(), null, null));
        for (int i = 0; i < PAGE_SIZE; i++)
            updates.put("preview-" + i, new ControlUpdate(null, session.model(i) != null, null, null));
        buttonUpdates(session, updates);
        session.hovered = -1;
        infoUpdates(session, null, updates);
        ggui.updateControls(player, registration.id(), updates);
    }

    private void updateButtons(Session session) {
        var updates = new HashMap<String, ControlUpdate>();
        buttonUpdates(session, updates);
        ggui.updateControls(session.player, registration.id(), updates);
    }

    private void buttonUpdates(Session session, Map<String, ControlUpdate> updates) {
        String equipped = plugin.selectedPlayerModel(session.player);
        boolean permitted = plugin.canSelectPlayerModel(session.player);
        for (int i = 0; i < PAGE_SIZE; i++) {
            Model model = session.model(i);
            boolean active = model != null && model.name().equals(equipped);
            updates.put("use-" + i, new ControlUpdate(message(session.player, active ? "selected" : "use"),
                model != null, permitted && !active, null));
        }
    }

    private void infoUpdates(Session session, Model model, Map<String, ControlUpdate> updates) {
        Player player = session.player;
        List<String> lines = model == null
            ? List.of(message(player, "hover"), message(player, plugin.canSelectPlayerModel(player) ? "details" : "no-use"))
            : details(player, model);
        for (int i = 0; i < INFO_LINES; i++)
            updates.put("info-" + i, text(i < lines.size() ? lines.get(i) : model == null ? "" : message(player, "details")));
    }

    private List<String> details(Player player, Model model) {
        ModelInfo info = model.info();
        return List.of(displayName(model), message(player, "id", model.name()),
            message(player,"author", metadata(player, info == null ? null : info.author())),
            message(player,"description", metadata(player, info == null ? null : info.description())),
            message(player,"contact", metadata(player, info == null ? null : info.contact())),
            message(player,"copyright", metadata(player, info == null ? null : info.copyright())));
    }

    private void showDetails(Player player, Model model) {
        var body = details(player, model).stream().skip(1)
            .map(line -> DialogBody.plainMessage(Component.text(line), 340)).toList();
        var base = DialogBase.builder(Component.text(displayName(model))).body(new ArrayList<>(body)).build();
        var close = ActionButton.builder(Component.text(message(player, "close"))).build();
        player.showDialog(Dialog.create(factory -> factory.empty().base(base).type(DialogType.notice(close))));
    }

    private String metadata(Player player, String value) {
        return value == null || value.isBlank() ? message(player, "missing") : value;
    }

    private static String displayName(Model model) {
        return model.info() != null && model.info().name() != null && !model.info().name().isBlank()
            ? model.info().name() : model.name();
    }

    private static ControlUpdate text(String caption) { return new ControlUpdate(caption, null, null, null); }

    private void tick() {
        boolean buildPreview = true;
        for (Session session : List.copyOf(sessions.values())) {
            if (!session.player.hasPermission("displaycustom.ui")) {
                ggui.close(session.player, registration.id());
                continue;
            }
            var view = ggui.view(session.player, registration.id()).orElse(null);
            if (view == null) continue;
            int nextHover = slot(view.hoveredControl());
            if (nextHover != session.hovered) {
                session.hovered = nextHover;
                var updates = new HashMap<String, ControlUpdate>();
                infoUpdates(session, session.model(nextHover), updates);
                ggui.updateControls(session.player, registration.id(), updates);
            }
            Location origin = view.origin();
            if (!origin.equals(session.origin)) {
                session.origin = origin;
                session.previews.forEach(display -> display.teleport(origin));
            }
            if (buildPreview && !session.renderFailed && session.nextPreview < PAGE_SIZE
                && session.model(session.nextPreview) != null) {
                buildPreview = false;
                try { renderPreview(session, session.nextPreview++); }
                catch (RuntimeException error) {
                    session.clearPreviews();
                    session.renderFailed = true;
                    plugin.getLogger().log(java.util.logging.Level.WARNING, "Could not render a model list preview", error);
                }
            }
        }
    }

    private void renderPreview(Session session, int slot) {
        Model model = session.model(slot);
        var thumbnail = thumbnails.computeIfAbsent(model, ModelThumbnail::new);
        var card = new Matrix4f().translation((float) cardX(slot), (float) cardY(slot) + .025f, .055f);
        for (var part : thumbnail.parts()) {
            Display display = plugin.createDisplay(session.origin, part.part(), true);
            session.previews.add(display);
            display.setTransformationMatrix(new Matrix4f(card).mul(part.transform()));
            if (display instanceof TextDisplay text) TextDisplays.configure(text, part.text());
            session.player.showEntity(plugin, display);
        }
        TextDisplay caption = session.origin.getWorld().spawn(session.origin, TextDisplay.class, display -> {
            display.setPersistent(false);
            display.setVisibleByDefault(false);
            display.setInvulnerable(true);
            display.setTeleportDuration(1);
            display.setViewRange(1);
            display.setBrightness(new Display.Brightness(15, 15));
            display.setDefaultBackground(false);
            display.setBackgroundColor(Color.fromARGB(0));
            display.setShadowed(true);
            display.setLineWidth(128);
            display.text(Component.text(caption(displayName(model))));
            display.setTransformationMatrix(new Matrix4f(card).translate(0, -.188f, .008f).scale(.118f));
        });
        session.previews.add(caption);
        session.player.showEntity(plugin, caption);
    }

    private static String caption(String value) {
        String text = value.replace('\n', ' ').replace('\t', ' ');
        int end = 0, width = 0;
        while (end < text.length()) {
            int cp = text.codePointAt(end);
            width += cp < 128 ? 6 : 10;
            if (width > 112) return text.substring(0, end) + "…";
            end += Character.charCount(cp);
        }
        return text;
    }

    void reset() {
        for (Session session : List.copyOf(sessions.values())) ggui.close(session.player, registration.id());
        sessions.values().forEach(Session::clearPreviews);
        sessions.clear();
        thumbnails.clear();
    }

    void close() {
        updateTask.cancel();
        reset();
        if (registration.isRegistered()) registration.close();
    }
}
