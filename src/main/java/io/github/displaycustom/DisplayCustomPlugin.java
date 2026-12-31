package io.github.displaycustom;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import io.github.displaycustom.api.DisplayCustomService;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.MainHand;
import io.papermc.paper.event.player.PlayerArmSwingEvent;
import io.papermc.paper.datacomponent.DataComponentTypes;
import com.destroystokyo.paper.event.player.PlayerElytraBoostEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerRiptideEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.joml.Matrix4f;

public final class DisplayCustomPlugin extends JavaPlugin implements CommandExecutor, TabCompleter, Listener {
    private static final String DEFAULT_MODEL = "pelican_bicycle";
    private static final Matrix4f HIDDEN_PART = new Matrix4f().scale(0);
    private final Map<String, Model> models = new TreeMap<>();
    private PlayerModelList playerModelList;
    private final Map<String, Instance> instances = new LinkedHashMap<>();
    private final Map<String, AnimationVariants> unloadedVariants = new HashMap<>();
    private final Map<UUID,String> worn = new HashMap<>();
    private final Map<UUID,DebugPanel> debugPanels = new HashMap<>();
    private Path modelDir;
    private Messages messages;
    private PersistentModels storage;
    private SelfBodyVisibility selfBodyVisibility;
    private ActionMenus actionMenus;
    private CustomBlocks customBlocks;
    private long tick;
    private int placedAnimationInterval;
    private int placedViewDistance;
    private int placedPoseBudget;
    private final Map<Model, Model.PoseSampler> poseSamplers = new IdentityHashMap<>();
    private ExecutorService poseWorker;
    private Future<List<SampledPose>> poseBatch;

    private record HurtPlayback(String name, Model.Animation clip, long start) {}
    private record PoseTimeline(long revision, long start, long actionStart, Model.Animation action,
                                HurtPlayback hurt, List<String> base) {}
    private record PoseJob(Instance instance, Model.PoseSampler sampler, PoseTimeline timeline, Model.PoseInput input,
                           SecondaryMotion.Body body, SecondaryMotion.State previousMotion) {}
    private record SampledPose(PoseJob job, Model.PartPose[] parts, SecondaryMotion.State motion, RuntimeException failure) {}

    private static final class Instance {
        final Model model;
        final Model.PoseSampler sampler;
        final List<Display> entities = new ArrayList<>();
        boolean playing;
        Model.Animation action;
        String actionName;
        String actionTrigger;
        String baseTrigger;
        final AnimationVariants variants = new AnimationVariants();
        EquippedAppearance appearance;
        EquipmentSlot actionHand;
        long actionStart;
        long lastInteractTick = -2;
        EquipmentSlot lastInteractHand;
        double actionSpeed=1;
        double actionPreviousSoundTime=-.000001;
        Double chargeSample;
        String actionState;
        long releaseGraceUntil;
        long removeAt=Long.MAX_VALUE;
        long startTick;
        List<String> animations=List.of();
        double previousSoundTime=-.000001;
        Location origin;
        double speed=1;
        UUID owner;
        UUID deathSubject;
        boolean wasInvisible;
        boolean showModelToOwner=false;
        boolean menuHidden;
        final Object menuIdentity = new Object();
        final Set<String> menuHiddenParts = new HashSet<>();
        final BoundEquipment equipment=new BoundEquipment();
        String activeItemSide;
        EquipmentSlot recentUseHand;
        ItemStack recentUseItem;
        long recentUseUntil;
        HurtPlayback hurt;
        Location previousLocation;
        float headYaw,headPitch;
        String state;
        long blendStart=-100;
        TextDisplay nametag;
        TextDisplay modelIdTag;
        Location modelIdTagLocation;
        Location nametagLocation;
        float nametagTop;
        Boolean nametagSneaking;
        final Map<String,Matrix4f> matrices=new HashMap<>(),blendFrom=new HashMap<>();
        final Matrix4f[] sentMatrices;
        final Model.TextValue[] textValues;
        final Model.MotionState[] motionValues;
        final boolean[] snap;
        long poseRevision;
        long lastPoseRequest = -20;
        SampledPose readyPose, displayedPose;
        SecondaryMotion.State secondaryMotion;
        boolean heldDirty;
        double dormantFinalTime = Double.NaN;
        Instance(Model model, Model.PoseSampler sampler) {
            this.model = model;
            this.sampler = sampler;
            int count = model.parts().size();
            sentMatrices = new Matrix4f[count];
            textValues = new Model.TextValue[count];
            motionValues = new Model.MotionState[count];
            snap = new boolean[count];
        }
        void removeModelIdTag() {
            if (modelIdTag != null) modelIdTag.remove();
            modelIdTag = null;
            modelIdTagLocation = null;
        }
        void remove() {
            entities.forEach(Entity::remove);
            if (nametag != null) { nametag.remove(); nametag = null; }
            removeModelIdTag();
        }
    }

    @Override public void onEnable() {
        saveDefaultConfig();
        ModelLimits.reloadFrom(getConfig());
        reloadPerformance();
        modelDir = getDataFolder().toPath().resolve("models");
        try {
            reloadMessages();
            selfBodyVisibility=new SelfBodyVisibility();
            Files.createDirectories(modelDir);
            try (var manifest = getResource("retired-examples.sha256")) {
                if (manifest != null) {
                    RetiredExamples.archive(modelDir, manifest);
                }
            } catch (IOException e) {
                getLogger().warning(msg(null, "log.archive", e.getMessage()));
            }
            var existingModels = ModelFiles.scan(modelDir);
            for (String name : List.of(DEFAULT_MODEL, "testdoll", "whale_girl", "creeper_girl", "block_example")) {
                if (!existingModels.containsKey(name) && !Files.exists(modelDir.resolve(name + ".json")))
                    saveResource("models/" + name + ".json", false);
            }
            for (String pack : List.of("resourcepacks/display-custom-colors-1.1.zip", "resourcepacks/display-custom-block-items.zip")) {
                if (!Files.exists(getDataFolder().toPath().resolve(pack))) saveResource(pack, false);
            }
            loadModels();
            storage=new PersistentModels(getDataFolder().toPath().resolve("instances.json"));storage.load();
        } catch (IOException | IllegalStateException e) {
            getLogger().severe(messages==null?e.getMessage():msg(null, "log.data", messages.error(null,e)));
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        Objects.requireNonNull(getCommand("dc")).setExecutor(this);
        Objects.requireNonNull(getCommand("dc")).setTabCompleter(this);
        getServer().getPluginManager().registerEvents(this, this);
        actionMenus = new ActionMenus(this);
        getServer().getPluginManager().registerEvents(actionMenus, this);
        customBlocks = new CustomBlocks(this, storage);
        getServer().getPluginManager().registerEvents(customBlocks, this);
        poseWorker = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "DisplayCustom-Pose");
            thread.setDaemon(true);
            thread.setPriority(Thread.NORM_PRIORITY - 1);
            return thread;
        });
        getServer().getScheduler().runTaskTimer(this, this::animate, 1, 1);
        getServer().getScheduler().runTaskTimer(this, customBlocks::tick, 1, 1);
        getServer().getScheduler().runTaskTimer(this, this::renderDebugPanels, 10, 10);
        getServer().getScheduler().runTask(this,()->{restorePlaced();for(Player p:getServer().getOnlinePlayers())restorePlayer(p);});
        getServer().getServicesManager().register(DisplayCustomService.class,new ModelService(),this,org.bukkit.plugin.ServicePriority.Normal);
        getLogger().info(msg(null, "log.enabled", buildDescription(null), models.size(), DEFAULT_MODEL));
    }

    private void reloadPerformance() {
        placedAnimationInterval = Math.clamp(getConfig().getInt("performance.placed-animation-interval-ticks", 1), 1, 20);
        placedViewDistance = Math.clamp(getConfig().getInt("performance.placed-view-distance", 0), 0, 512);
        placedPoseBudget = Math.max(0, getConfig().getInt("performance.placed-pose-parts-per-tick", 4096));
    }

    private String buildDescription(CommandSender sender){
        return msg(sender,"plugin.version",msg(sender,"plugin.name"),getPluginMeta().getVersion(),Model.SUPPORTED_VERSIONS);
    }

    private static Locale locale(CommandSender sender){return sender instanceof Player player?player.locale():null;}
    String msg(CommandSender sender,String key,Object... values){return messages.text(locale(sender),key,values);}
    private void tell(CommandSender sender,String key,Object... values){sender.sendMessage(msg(sender,key,values));}
    private void reloadMessages() throws IOException {
        for(String locale:Messages.builtinLanguages()){
            String resource="lang/"+locale+".properties";
            if(!Files.exists(getDataFolder().toPath().resolve(resource)))saveResource(resource,false);
        }
        messages=new Messages(getDataFolder().toPath().resolve("lang"),
            getConfig().getString("language","zh_cn"),getConfig().getBoolean("use-player-locale",true));
    }

    private record ModelLoadError(String file,Exception cause) {}

    private List<ModelLoadError> loadModels() throws IOException {
        Map<String, Model> next = new TreeMap<>();
        List<ModelLoadError> errors = new ArrayList<>();
        var discovered = ModelFiles.scan(modelDir);
        for (var entry : discovered.entrySet()) {
            String id = entry.getKey();
            List<Path> files = entry.getValue();
            if (files.size() > 1) {
                String paths = String.join(", ", files.stream().map(modelDir::relativize).map(Path::toString).toList());
                errors.add(new ModelLoadError(paths, Messages.failure("error.file.duplicate", id)));
                continue;
            }
            Path file = files.getFirst();
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                if (Files.size(file) > 2 * 1024 * 1024) throw Messages.failure("error.file.size");
                Model m = Model.read(reader);
                if (m == null) throw Messages.failure("error.file.empty");
                if (m.actionMenu() != null) m.actionMenu().validateIconMaterials();
                if (m.equipmentAppearance() != null) for (var rule : m.equipmentAppearance()) {
                    if (rule.item() == null) continue;
                    Material item = Material.matchMaterial(rule.item().material());
                    if (item == null || item.isAir() || !item.isItem())
                        throw Messages.failure("error.file.item", rule.item().material());
                }
                if (m.block() != null) {
                    Material carrier = Material.matchMaterial(m.block().carrier());
                    if (carrier == null || carrier.isAir() || !carrier.isItem()) throw Messages.failure("error.block.definition");
                }
                if (!id.equals(m.name())) throw Messages.failure("error.file.name", id);
                for (var p : m.parts()) {
                    Material material = Material.matchMaterial(p.material());
                    if (material == null || !material.isBlock() || material.isAir()) throw Messages.failure("error.file.block", p.material());
                    if(p.entityType().equals("item")) {
                        Material item = Material.matchMaterial(p.carrier());
                        if(item == null || !item.isItem() || item.isAir())throw Messages.failure("error.file.item", p.carrier());
                    }
                }
                next.put(m.name(), m);
            } catch (Exception e) {
                errors.add(new ModelLoadError(modelDir.relativize(file).toString(),e));
            }
        }
        // Invalid edits keep the previous working definition available.
        models.putAll(next);
        models.keySet().retainAll(discovered.keySet());
        errors.forEach(e -> getLogger().warning(msg(null,"log.load-failed",e.file(),messages.error(null,e.cause()))));
        return errors;
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String action=args.length==0?"help":args[0].toLowerCase(Locale.ROOT);
        String permission = commandPermission(action);
        if (permission == null) { tell(sender, "command.unknown", action); return true; }
        if(!allowed(sender,action)){tell(sender, "command.permission", permission.substring("displaycustom.".length()));return true;}
        try {
            switch (action) {
                case "help" -> {
                    if (args.length > 2) throw Messages.failure("error.command.usage", "help [" + String.join("|", CommandHelp.categories(sender)) + "]");
                    CommandHelp.show(this, sender, args.length == 2 ? args[1].toLowerCase(Locale.ROOT) : null);
                }
                case "version", "about" -> {
                    if (args.length != 1) throw Messages.failure("error.command.usage", action);
                    showAbout(sender, action.equals("about"));
                }
                case "spawn" -> {
                    if (!(sender instanceof Player player)) throw Messages.failure("error.spawn.player");
                    Model model = models.get(args.length > 1 ? args[1] : DEFAULT_MODEL);
                    if (model == null) throw Messages.failure("error.model.available", models.keySet());
                    Location origin = SpawnPlacement.at(player.getLocation(),player.getBodyYaw());
                    String id = spawnPlaced(model,origin,PlayerAnimation.relativeYaw(player.getYaw(),origin.getYaw()),player.getPitch(),true);
                    tell(sender, "command.spawn.ok", model.name(), id, model.parts().size());
                    if (model.parts().stream().anyMatch(p -> p.itemModel() != null)) tell(sender, "command.spawn.resources");
                }
                case "pack" -> {
                    tell(sender, "command.pack");
                }
                case "modelinfo" -> { if(args.length!=2)throw Messages.failure("error.modelinfo.syntax");showModelInfo(sender,requireModel(args[1])); }
                case "menu" -> openActionMenu(sender, args);
                case "ui" -> openPlayerModelList(sender, args);
                case "block" -> customBlocks.command(sender, args);
                case "use" -> {
                    String target=UseRequest.target(args,sender instanceof Player,canUseOthers(sender));
                    Player player=target==null?(Player)sender:getServer().getPlayerExact(target);
                    if(player==null||!player.isOnline())throw Messages.failure("error.player.offline", target);
                    Model model=requireModel(args[1]);
                    bindPlayerModel(player, model, true);
                    tell(sender, "command.bind.ok", player.getName(), model.name());
                    if(!hasHead(model))tell(sender, "command.bind.no-head");
                }
                case "takeoff" -> {
                    if(!(sender instanceof Player player))throw Messages.failure("error.takeoff.player");
                    if(args.length!=1)throw Messages.failure("error.takeoff.syntax");
                    String id=worn.get(player.getUniqueId());if(id==null&&!storage.players.containsKey(player.getUniqueId()))throw Messages.failure("error.bind.absent");if(id!=null)removeInstance(id);storage.players.remove(player.getUniqueId());saveState();tell(sender, "command.takeoff.ok");
                }
                case "showmemodel" -> {
                    if(!(sender instanceof Player player))throw Messages.failure("error.self.player");
                    if(args.length!=1)throw Messages.failure("error.self.syntax");
                    String id=worn.get(player.getUniqueId());
                    if(id==null)throw Messages.failure("error.self.missing");
                    Instance instance=instances.get(id);
                    if(instance==null)throw Messages.failure("error.self.loading");
                    instance.showModelToOwner=!instance.showModelToOwner;
                    applyOwnerVisibility(instance,player);
                    tell(sender,instance.showModelToOwner?"command.self.show":"command.self.hide");
                }
                case "debug" -> {
                    if (args.length != 2) throw Messages.failure("error.debug.syntax");
                    var debug = storage.debug();
                    switch (args[1].toLowerCase(Locale.ROOT)) {
                        case "playerstatus" -> {
                            boolean enabled = !debug.playerStatus();
                            saveDebug(new PersistentModels.Debug(enabled, debug.modelIdTag()));
                            tell(sender, enabled ? "command.debug.on" : "command.debug.off");
                        }
                        case "modelidtag" -> {
                            boolean enabled = !debug.modelIdTag();
                            saveDebug(new PersistentModels.Debug(debug.playerStatus(), enabled));
                            if (!enabled) instances.values().forEach(Instance::removeModelIdTag);
                            tell(sender, enabled ? "command.debug.model-id.on" : "command.debug.model-id.off");
                        }
                        default -> throw Messages.failure("error.debug.syntax");
                    }
                }
                case "list" -> {
                    tell(sender, "command.list.models", String.join(", ", models.keySet()));
                    if (instances.isEmpty()) tell(sender, "command.list.empty");
                    instances.forEach((id, i) -> tell(sender, "command.list.entry", id, i.model.name(), i.owner!=null?msg(sender,"status.bound",i.state==null?msg(sender,"debug.init"):msg(sender,"state."+i.state)):msg(sender,i.playing?"status.playing":"status.still")));
                    storage.placed.forEach((id,p)->{if(!instances.containsKey(id))tell(sender, "command.list.pending", id, p.model());});
                }
                case "reload" -> {
                    reloadConfig();
                    reloadMessages();
                    ModelLimits.reloadFrom(getConfig());
                    reloadPerformance();
                    var errors = loadModels();
                    if (playerModelList != null) playerModelList.reset();
                    poseSamplers.clear();
                    restorePlaced();for(Player player:getServer().getOnlinePlayers())restorePlayer(player);
                    tell(sender, "command.reload.ok", buildDescription(sender), models.size());
                    errors.forEach(e -> tell(sender,"log.load-failed",e.file(),messages.error(locale(sender),e.cause())));
                }
                case "clear" -> {
                    int count = instances.size();
                    customBlocks.clear();
                    new ArrayList<>(instances.keySet()).forEach(this::removeInstance);
                    storage.placed.clear();storage.players.clear();unloadedVariants.clear();saveState();
                    tell(sender, "command.clear.ok", count);
                }
                case "remove", "play", "stop" -> {
                    if (args.length < 2) throw Messages.failure("error.instance.id");
                    if (action.equals("remove") && customBlocks.remove(args[1])) {
                        tell(sender, "command.complete", args[0], args[1]);
                        break;
                    }
                    Instance instance = instances.get(args[1]);
                    if(instance==null&&args[0].equalsIgnoreCase("remove")&&storage.placed.remove(args[1])!=null){removeInstance(args[1]);saveState();tell(sender, "command.remove.saved", args[1]);break;}
                    if (instance == null) throw Messages.failure("error.instance.missing");
                    if(instance.removeAt!=Long.MAX_VALUE&&!args[0].equalsIgnoreCase("remove"))throw Messages.failure("error.instance.death");
                    switch (args[0].toLowerCase(Locale.ROOT)) {
                        case "remove" -> {if(instance.owner!=null)storage.players.remove(instance.owner);storage.placed.remove(args[1]);removeInstance(args[1]);saveState();}
                        case "play" -> {
                            if(instance.owner!=null)throw Messages.failure("error.play.bound");
                            var request=PlaybackRequest.parse(args);
                            playPlaced(args[1],instance,request.animation(),request.speed());
                        }
                        case "stop" -> {
                            if(instance.owner!=null)throw Messages.failure("error.stop.bound");
                            stopPlaced(args[1],instance);
                        }
                    }
                    tell(sender, "command.complete", args[0], args[1]);
                }
                default -> tell(sender, "command.unknown", action);
            }
        } catch (IllegalArgumentException | IOException e) { tell(sender, "command.failed", messages.error(locale(sender),e)); }
        return true;
    }

    private void showAbout(CommandSender sender, boolean about) {
        var meta = getPluginMeta();
        sender.sendMessage(CommandHelp.title(msg(sender, "about.title", msg(sender, "plugin.name"), meta.getVersion())));
        if (about) sender.sendMessage(Component.text(msg(sender, "about.description"), NamedTextColor.WHITE));
        sender.sendMessage(Component.text(msg(sender, "about.platform", meta.getAPIVersion(), getServer().getMinecraftVersion()), NamedTextColor.GRAY));
        sender.sendMessage(Component.text(msg(sender, "about.models", Model.SUPPORTED_VERSIONS), NamedTextColor.GRAY));
        if (about && meta.getWebsite() != null) {
            sender.sendMessage(Component.text(msg(sender, "about.repository", meta.getWebsite()), NamedTextColor.AQUA)
                .clickEvent(ClickEvent.openUrl(meta.getWebsite())));
        }
    }
    private static String commandPermission(String action) {
        return switch(action) {
            case "help", "version", "about", "pack", "modelinfo", "list" -> "displaycustom.info";
            case "use", "takeoff", "showmemodel" -> "displaycustom.use";
            case "debug" -> "displaycustom.admin";
            case "ui", "block", "menu", "spawn", "remove", "play", "stop", "clear", "reload" -> "displaycustom." + action;
            default -> null;
        };
    }
    static boolean allowed(CommandSender sender, String action) {
        String permission = commandPermission(action);
        return permission != null && (sender.hasPermission("displaycustom.admin") || sender.hasPermission(permission));
    }

    private void openPlayerModelList(CommandSender sender, String[] args) {
        if (args.length != 2 || !"playerModelList".equalsIgnoreCase(args[1])) throw Messages.failure("error.ui.syntax");
        if (!(sender instanceof Player player)) throw Messages.failure("error.ui.player");
        var ggui = getServer().getPluginManager().getPlugin("DisplayCustomGGUI");
        if (ggui == null || !ggui.isEnabled() || !PlayerModelList.supportsInstalledApi())
            throw Messages.failure("error.ui.ggui");
        if (playerModelList == null) playerModelList = new PlayerModelList(this);
        playerModelList.open(player);
    }

    List<Model> playerModels() {
        return models.values().stream().filter(model -> model.block() == null).toList();
    }

    boolean canSelectPlayerModel(Player player) { return allowed(player, "ui") && allowed(player, "use"); }

    void selectPlayerModel(Player player, String id) {
        if (!canSelectPlayerModel(player)) throw Messages.failure("error.ui.use");
        Model model = requireModel(id);
        bindPlayerModel(player, model, true);
        tell(player, "command.bind.ok", player.getName(), id);
        if (!hasHead(model)) tell(player, "command.bind.no-head");
    }

    String selectedPlayerModel(Player player) { return storage.players.get(player.getUniqueId()); }
    static boolean canUseOthers(CommandSender sender){return sender.hasPermission("displaycustom.admin")||sender.hasPermission("displaycustom.use.others");}
    private PersistentModels.Placed record(String id,Instance i){
        Location l=i.origin;
        var saved = storage.placed.get(id);
        return new PersistentModels.Placed(id,i.model.name(),l.getWorld().getUID(),l.getX(),l.getY(),l.getZ(),l.getYaw(),l.getPitch(),i.headYaw,i.headPitch,i.animations.isEmpty()?null:i.animations.getFirst(),i.speed,i.playing,saved==null?null:saved.block());
    }
    private void beginBlend(Instance i){i.blendFrom.clear();i.blendFrom.putAll(i.matrices);i.blendStart=tick;}
    void saveState(){try{storage.save();}catch(IOException e){getLogger().severe(msg(null, "log.save", e.getMessage()));throw Messages.failure("error.persist.save");}}
    private void saveDebug(PersistentModels.Debug next) {
        try {
            storage.saveDebug(next);
        } catch (IOException error) {
            getLogger().severe(msg(null, "log.save", error.getMessage()));
            throw Messages.failure("error.debug.save");
        }
    }
    private void restorePlaced(){
        for(var saved:storage.placed.values()){
            World world=getServer().getWorld(saved.world());Model model=models.get(saved.model());
            if(world==null)continue;
            Location location=new Location(world,saved.x(),saved.y(),saved.z(),saved.yaw(),saved.pitch());
            if(!world.isChunkLoaded(location.getBlockX()>>4,location.getBlockZ()>>4))continue;
            try{
                if (saved.block() != null) customBlocks.activate(saved, location);
                if (model == null || instances.containsKey(saved.id())) continue;
                String temporary=spawnModel(model,location,saved.headYaw(),saved.headPitch(),true);Instance i=instances.remove(temporary);instances.put(saved.id(),i);
                var previousVariants=unloadedVariants.remove(saved.id());
                if(previousVariants!=null)i.variants.copyFrom(previousVariants);
                if(saved.playing()&&saved.animation()!=null&&model.animations()!=null&&model.animations().containsKey(saved.animation())){i.animations=List.of(saved.animation());i.speed=saved.speed();i.playing=true;i.startTick=tick;}
            }catch(RuntimeException e){getLogger().warning(msg(null, "log.restore", saved.id(), messages.error(null,e)));}
        }
    }
    private void restorePlayer(Player player){
        String name=storage.players.get(player.getUniqueId());if(name==null||worn.containsKey(player.getUniqueId())||player.isDead()||player.getGameMode()==GameMode.SPECTATOR)return;
        Model model=models.get(name);if(model==null){getLogger().warning(msg(null, "log.player-model", name));return;}
        try { bindPlayerModel(player, model, false); }
        catch(RuntimeException e){getLogger().warning(msg(null, "log.player-restore", messages.error(null,e)));}
    }
    Model requireModel(String name){Model m=models.get(name);if(m==null)throw Messages.failure("error.model.named", name);return m;}

    private void bindPlayerModel(Player player, Model model, boolean persist) {
        if (!player.isOnline() || player.isDead() || player.getGameMode()==GameMode.SPECTATOR)
            throw Messages.failure("error.bind.player-state");
        if (model.block() != null) throw Messages.failure("error.block.entity");
        if (persist && ModelLimits.exceeds(instances.size(), ModelLimits.maxInstances) && !worn.containsKey(player.getUniqueId()))
            throw Messages.failure("error.instance.limit", ModelLimits.maxInstances);
        if (persist) requireEntityBudget(model.parts().size());
        Location origin = SpawnPlacement.at(player.getLocation(), player.getBodyYaw());
        String id = spawnModel(model, origin, PlayerAnimation.relativeYaw(player.getYaw(), origin.getYaw()), player.getPitch());
        String old = worn.get(player.getUniqueId());
        if (old != null) removeInstance(old);
        Instance i = instances.get(id);
        i.owner = player.getUniqueId();
        i.wasInvisible = player.isInvisible();
        i.previousLocation = player.getLocation();
        worn.put(i.owner, id);
        try {
            player.setInvisible(true);
            syncHeldItems(i,player);
            hideEquipment(i,player,true);
            attachNametag(i, player);
            applyOwnerVisibility(i, player);
            follow(i, player);
            update(i, 0, i.playing);
        } catch (RuntimeException error) { removeInstance(id); throw error; }
        if (persist) {
            storage.players.put(player.getUniqueId(), model.name());
            saveState();
        }
    }
    private static boolean hasHead(Model m){return m.parts().stream().anyMatch(p->p.tags()!=null&&p.tags().contains("head"))||m.groups()!=null&&m.groups().stream().anyMatch(g->g.look()!=null||g.tags()!=null&&g.tags().contains("head"));}
    private String text(CommandSender sender,String value){return value==null||value.isBlank()?msg(sender,"info.blank"):value;}
    private void showModelInfo(CommandSender sender,Model m){
        tell(sender,"info.id",m.name(),m.version());
        var info=m.info()==null?new ModelInfo(null,null,null,null,null):m.info();
        tell(sender,"info.meta",text(sender,info.name()),text(sender,info.author()),text(sender,info.description()),text(sender,info.contact()),text(sender,info.copyright()));
        var groups=m.groups()==null?List.<Model.Group>of():m.groups();
        long bones=groups.stream().filter(g->"bone".equals(g.kind())).count();
        tell(sender,"info.parts",m.parts().size(),m.parts().stream().filter(p->p.entityType().equals("block")).count(),m.parts().stream().filter(p->p.entityType().equals("item")).count(),m.parts().stream().filter(p->p.entityType().equals("text")).count(),bones,groups.size()-bones);
        for(String role:List.of("body","head","arm","leg","foot")){
            var nodes=new ArrayList<String>();for(var g:groups)if(g.tags()!=null&&g.tags().contains(role))nodes.add(g.id());for(var p:m.parts())if(p.tags()!=null&&p.tags().contains(role))nodes.add(p.id());
            tell(sender,"info.role",role,nodes.isEmpty()?msg(sender,"info.unset"):String.join(", ",nodes));
        }
        if(m.animations()==null||m.animations().isEmpty())tell(sender,"info.none");
        else m.animations().forEach((name,a)->tell(sender,"info.clip",name,a.duration(),msg(sender,a.loop()?"info.loop":"info.once"),a.tags()==null?List.of():a.tags(),a.tracks().size(),a.tracks().values().stream().mapToInt(List::size).sum(),a.itemUse()==null?"":msg(sender,"info.item-rule",a.itemUse().state(),a.itemUse().items())));
        if (m.animationGroups()!=null) m.animationGroups().forEach((id,group)->tell(sender,"info.animation-group",id,
            msg(sender,"info.animation-group."+group.mode()),group.trigger()==null?msg(sender,"info.unset"):group.trigger(),
            String.join(", ",group.animations())));
        if (m.equipmentAppearance()!=null&&!m.equipmentAppearance().isEmpty())
            tell(sender,"info.equipment-appearance",m.equipmentAppearance().size());
        for(var part:m.parts())if(part.heldItem()!=null)tell(sender,"info.held",part.heldItem(),part.id());
        for(String state:List.of("stand","sit","walk","run","sneak","sneak_walk","climb","jump","fall","swim","fly","sleep"))tell(sender,"info.state",state,Objects.toString(PlayerAnimation.clip(m,state),msg(sender,"info.base")));
        if(m.animations()!=null){
            Map<String,List<String>> tagged=new TreeMap<>();
            m.animations().forEach((name,animation)->{
                if(animation.tags()!=null)for(String tag:animation.tags())
                    tagged.computeIfAbsent(tag,ignored->new ArrayList<>()).add(name);
            });
            tagged.forEach((tag,names)->{
                if(names.size()>1)tell(sender,"info.state-conflict",tag,String.join(", ",names),names.getFirst());
            });
        }
        for(var bone:groups)if("bone".equals(bone.kind())){
            long descendants=m.parts().stream().filter(p->under(groups,p.group(),bone.id())).count();
            long tracks=m.animations()==null?0:m.animations().values().stream().filter(a->a.tracks().containsKey(bone.id())).count();
            tell(sender,"info.bone",bone.id(),Objects.toString(bone.group(),msg(sender,"info.root")),bone.length()==null?1:bone.length(),descendants,tracks);
        }
    }
    private static boolean under(List<Model.Group> groups,String parent,String target){
        while(parent!=null){if(parent.equals(target))return true;String id=parent;parent=groups.stream().filter(g->g.id().equals(id)).findFirst().orElseThrow().group();}return false;
    }
    /** Creates the floating player-name tag above the model; height follows the animated geometry. */
    private void attachNametag(Instance i,Player player){
        i.nametagTop = i.model.topHeight(i.matrices);
        i.nametagLocation = null;
        if(i.nametag!=null&&i.nametag.isValid())return;
        i.nametag=i.origin.getWorld().spawn(i.origin,TextDisplay.class,d->{
            d.text(Component.text(player.getName()));
            d.setBillboard(Display.Billboard.CENTER);
            d.setShadowed(true);
            d.setSeeThrough(true);
            d.setDefaultBackground(false);
            d.setBackgroundColor(org.bukkit.Color.fromARGB(0x66000000));
            d.setPersistent(false);d.setInvulnerable(true);
            d.setViewRange(1);d.setTeleportDuration(1);
        });
    }
    /** Moves the nametag to the current model top after follow() updated the origin. */
    private void updateNametag(Instance i){
        if(i.nametag==null)return;
        if(!i.nametag.isValid()){i.nametag=null;return;}
        Player owner=getServer().getPlayer(i.owner);
        if(owner==null)return;
        boolean sneaking=owner.isSneaking();
        if(i.nametagSneaking==null||i.nametagSneaking!=sneaking||tick%10==0){
            for(Player viewer:getServer().getOnlinePlayers()){
                boolean show=!i.menuHidden&&!sneaking&&(!viewer.getUniqueId().equals(i.owner)||i.showModelToOwner);
                if(show)viewer.showEntity(this,i.nametag);else viewer.hideEntity(this,i.nametag);
            }
            i.nametagSneaking=sneaking;
        }
        var at=i.origin.clone().add(0,i.nametagTop+0.3,0);
        if(at.equals(i.nametagLocation))return;
        if(i.nametag.teleport(at))i.nametagLocation=at;
        else if(i.nametag.teleport(i.origin))i.nametagLocation=i.origin;
    }
    private void updateModelIdTag(String id, Instance instance) {
        if (instance.entities.isEmpty() || instance.menuHidden || instance.matrices.isEmpty()) {
            instance.removeModelIdTag();
            return;
        }
        boolean create = instance.modelIdTag == null || !instance.modelIdTag.isValid();
        if (create) instance.nametagTop = instance.model.topHeight(instance.matrices, instance.origin.getPitch());
        double height = instance.nametagTop + (instance.nametag == null ? .2 : .58);
        if (!Double.isFinite(height)) return;
        Location target = instance.origin.clone().add(0, height, 0);
        target.setYaw(0);
        target.setPitch(0);
        if (create) {
            instance.modelIdTag = target.getWorld().spawn(target, TextDisplay.class, tag -> {
                tag.text(Component.text(id, net.kyori.adventure.text.format.NamedTextColor.YELLOW));
                tag.setBillboard(Display.Billboard.CENTER);
                tag.setShadowed(true);
                tag.setDefaultBackground(false);
                tag.setBackgroundColor(Color.fromARGB(0x66000000));
                tag.setPersistent(false);
                tag.setInvulnerable(true);
                tag.setViewRange(1);
                tag.setTeleportDuration(1);
                tag.setTransformationMatrix(new Matrix4f().scale(.65f));
            });
            instance.modelIdTagLocation = target;
            Player owner = instance.owner == null ? null : getServer().getPlayer(instance.owner);
            if (owner != null && !instance.showModelToOwner) owner.hideEntity(this, instance.modelIdTag);
        } else if (!target.equals(instance.modelIdTagLocation) && instance.modelIdTag.teleport(target)) {
            instance.modelIdTagLocation = target;
        }
    }

    void removeInstance(String id){
        boolean saved = storage != null && storage.placed.containsKey(id);
        if (!saved) unloadedVariants.remove(id);
        Instance i=instances.remove(id);if(i==null)return;i.remove();
        if (saved && i.model.animationGroups()!=null && !i.model.animationGroups().isEmpty())
            unloadedVariants.put(id,i.variants);
        if(i.owner==null)return;worn.remove(i.owner,id);
        restoreWearer(i);
    }
    private void restoreWearer(Instance i){
        Player player=getServer().getPlayer(i.owner);if(player==null)return;
        player.setInvisible(i.wasInvisible||player.hasPotionEffect(PotionEffectType.INVISIBILITY));
        selfBodyVisibility.restore(player);
        i.equipment.restore(player,getServer().getOnlinePlayers());
    }
    /** Per-player self status panel: anchored to the player's body, visible to everyone except the owner. */
    private void renderDebugPanels(){
        if(!storage.debug().playerStatus()){
            if(debugPanels.isEmpty())return;
            new ArrayList<>(debugPanels.keySet()).forEach(this::removeDebugPanel);
            return;
        }
        for(Player self:getServer().getOnlinePlayers()){
            UUID uuid=self.getUniqueId();
            DebugPanel panel=debugPanels.get(uuid);
            if(panel==null||!panel.textDisplay.isValid()){
                if(panel!=null)panel.remove();
                panel=createDebugPanel(self);debugPanels.put(uuid,panel);
            }
            // Anchor at the player's body (feet + fixed height), left of body facing; not head height.
            var body=self.getLocation();
            var dir=flatDirection(body);
            var left=dir.clone().crossProduct(new org.bukkit.util.Vector(0,1,0)).normalize();
            var anchor=body.clone().add(left.multiply(2.2)).add(0,0.6,0);
            var face=anchor.clone().setDirection(dir);
            panel.textDisplay.teleport(face);
            updateDebugText(self, panel);
            // Hand items sit on their own column left of the panel: main hand above, off hand below, labeled.
            var items=anchor.clone().add(left.multiply(1.0)).add(0,0.8,0);
            updateHandItem(panel.mainHand,self.getInventory().getItemInMainHand(),items.clone().add(0,0.35,0));
            updateHandItem(panel.offHand,self.getInventory().getItemInOffHand(),items.clone().add(0,-0.75,0));
            panel.mainLabel.teleport(items.clone().add(0,1.05,0));
            panel.offLabel.teleport(items.clone().add(0,-0.05,0));
        }
        // Remove panels for players who left the server.
        for(UUID uuid:new ArrayList<>(debugPanels.keySet())){
            Player p=getServer().getPlayer(uuid);
            if(p==null||!p.isOnline())removeDebugPanel(uuid);
        }
    }
    /** Creates the panel entities and hides them from the owner only; everyone else can see. */
    private DebugPanel createDebugPanel(Player self){
        var body=self.getLocation();
        var dir=flatDirection(body);
        var left=dir.clone().crossProduct(new org.bukkit.util.Vector(0,1,0)).normalize();
        var anchor=body.clone().add(left.multiply(2.2)).add(0,0.6,0);
        TextDisplay text=self.getWorld().spawn(anchor,TextDisplay.class,d->{
            d.setBillboard(Display.Billboard.FIXED);
            d.setSeeThrough(false);
            d.setDefaultBackground(false);
            d.setBackgroundColor(org.bukkit.Color.fromARGB(0x88101020));
            d.setShadowed(false);
            d.setAlignment(TextDisplay.TextAlignment.LEFT);
            d.setPersistent(false);d.setInvulnerable(true);
            d.setViewRange(1);d.setTeleportDuration(1);
        });
        ItemDisplay main=self.getWorld().spawn(anchor.clone().add(left.multiply(1.0)).add(0,1.15,0),ItemDisplay.class,d->{
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setBillboard(Display.Billboard.FIXED);
            d.setPersistent(false);d.setInvulnerable(true);
            d.setViewRange(1);d.setTeleportDuration(1);
        });
        ItemDisplay off=self.getWorld().spawn(anchor.clone().add(left.multiply(1.0)).add(0,0.05,0),ItemDisplay.class,d->{
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setBillboard(Display.Billboard.FIXED);
            d.setPersistent(false);d.setInvulnerable(true);
            d.setViewRange(1);d.setTeleportDuration(1);
        });
        TextDisplay mainLabel=self.getWorld().spawn(anchor.clone().add(left.multiply(1.0)).add(0,1.45,0),TextDisplay.class,d->{
            d.text(Component.text(msg(self,"debug.main"),net.kyori.adventure.text.format.NamedTextColor.YELLOW));
            d.setBillboard(Display.Billboard.CENTER);
            d.setDefaultBackground(false);
            d.setBackgroundColor(org.bukkit.Color.fromARGB(0x66101020));
            d.setShadowed(true);
            d.setPersistent(false);d.setInvulnerable(true);
            d.setViewRange(1);d.setTeleportDuration(1);
        });
        TextDisplay offLabel=self.getWorld().spawn(anchor.clone().add(left.multiply(1.0)).add(0,0.35,0),TextDisplay.class,d->{
            d.text(Component.text(msg(self,"debug.off"),net.kyori.adventure.text.format.NamedTextColor.YELLOW));
            d.setBillboard(Display.Billboard.CENTER);
            d.setDefaultBackground(false);
            d.setBackgroundColor(org.bukkit.Color.fromARGB(0x66101020));
            d.setShadowed(true);
            d.setPersistent(false);d.setInvulnerable(true);
            d.setViewRange(1);d.setTeleportDuration(1);
        });
        self.hideEntity(this,text);self.hideEntity(this,main);self.hideEntity(this,off);self.hideEntity(this,mainLabel);self.hideEntity(this,offLabel);
        return new DebugPanel(text,main,off,mainLabel,offLabel);
    }
    private void updateDebugText(Player player, DebugPanel panel){
        if(!panel.textDisplay.isValid())return;
        Component status=selfStatusText(player);
        if(!status.equals(panel.lastStatus)){
            panel.textDisplay.text(status);
            panel.lastStatus=status;
        }
    }

    private Component selfStatusText(Player self){
        var text=Component.text();
        text.append(Component.text(msg(self,"debug.title"),net.kyori.adventure.text.format.NamedTextColor.AQUA));
        String id=worn.get(self.getUniqueId());
        Instance i=id==null?null:instances.get(id);
        if(i==null&&self.isDead()){
            UUID subject=self.getUniqueId();
            i=instances.values().stream().filter(instance->subject.equals(instance.deathSubject)).findFirst().orElse(null);
        }
        String state=i==null?msg(self,"debug.none"):i.deathSubject!=null?msg(self,"debug.dead"):i.state==null?msg(self,"debug.init"):msg(self,"state."+i.state);
        text.append(Component.text(msg(self,"debug.state",state)));
        if(i==null){
            text.append(Component.text(msg(self,"debug.unbound")));
        }else{
            text.append(Component.text(msg(self,"debug.model",i.model.name())));
            text.append(Component.text(msg(self,"debug.entities",i.entities.size())));
            String base=(i.playing||i.deathSubject!=null)&&!i.animations.isEmpty()
                ?String.join(", ",i.animations):msg(self,"info.base");
            if(i.action!=null&&!i.action.runsInParallel()){
                text.append(Component.text(msg(self,"debug.exclusive",i.actionName)));
            }else{
                text.append(Component.text(msg(self,"debug.base",base)));
                if(i.action!=null)text.append(Component.text(msg(self,"debug.parallel",i.actionName)));
            }
            if(i.hurt!=null)text.append(Component.text(msg(self,"debug.hurt",i.hurt.name())));
        }
        return text.build();
    }
    private static org.bukkit.util.Vector flatDirection(org.bukkit.Location eye){
        var dir=eye.getDirection();dir.setY(0);
        if(dir.lengthSquared()<1e-6)dir=new org.bukkit.util.Vector(0,0,1);
        return dir.normalize();
    }
    /** Syncs one hand display: swaps the stack when it changed and follows the anchor. */
    private void updateHandItem(ItemDisplay display,ItemStack stack,org.bukkit.Location at){
        var current=display.getItemStack();
        boolean empty=stack==null||stack.getType().isAir();
        boolean same=empty?current==null:stack.isSimilar(current);
        if(!same)display.setItemStack(empty?null:stack);
        display.teleport(at);
    }
    private void removeDebugPanel(UUID uuid){
        DebugPanel panel=debugPanels.remove(uuid);
        if(panel!=null)panel.remove();
    }
    private static final class DebugPanel {
        final TextDisplay textDisplay;final ItemDisplay mainHand;final ItemDisplay offHand;
        final TextDisplay mainLabel;final TextDisplay offLabel;
        Component lastStatus;
        DebugPanel(TextDisplay text,ItemDisplay main,ItemDisplay off,TextDisplay mainLabel,TextDisplay offLabel){this.textDisplay=text;this.mainHand=main;this.offHand=off;this.mainLabel=mainLabel;this.offLabel=offLabel;}
        void remove(){textDisplay.remove();mainHand.remove();offHand.remove();mainLabel.remove();offLabel.remove();}
    }
    /** Refuses model creation when the server-wide display-entity budget would be exceeded. */
    private void requireEntityBudget(int additionalParts){
        int used=instances.values().stream().mapToInt(i->i.entities.size()).sum();
        if(ModelLimits.exceeds(used+additionalParts,ModelLimits.maxTotalEntities))throw Messages.failure("error.entity.limit", ModelLimits.maxTotalEntities, used, additionalParts);
    }
    /** The owner sees the vanilla body by default and can toggle the custom model. */
    private void applyOwnerVisibility(Instance i,Player player){
        selfBodyVisibility.update(player,!i.menuHidden&&i.showModelToOwner||i.wasInvisible||player.hasPotionEffect(PotionEffectType.INVISIBILITY));
        if(i.showModelToOwner)for(Display entity:i.entities)player.showEntity(this,entity);
        else for(Display entity:i.entities)player.hideEntity(this,entity);
        if (i.modelIdTag != null) {
            if (i.showModelToOwner) player.showEntity(this, i.modelIdTag);
            else player.hideEntity(this, i.modelIdTag);
        }
        if(i.nametag!=null){if(!i.menuHidden&&i.showModelToOwner&&!player.isSneaking())player.showEntity(this,i.nametag);else player.hideEntity(this,i.nametag);}
    }
    /** Restores body visibility after unbinding; keeps an existing invisibility potion effect hidden. */
    private void follow(Instance i,Player player){
        Location now=player.getLocation();
        Location previousOrigin=i.origin;
        boolean same=i.previousLocation!=null&&now.getWorld().equals(i.previousLocation.getWorld());
        double dx=same?now.getX()-i.previousLocation.getX():0,dz=same?now.getZ()-i.previousLocation.getZ():0;
        boolean moving=PlayerAnimation.isMovingHorizontally(dx,dz);
        var snapshot=new PlayerAnimation.State(player.isSleeping(),player.isInsideVehicle(),player.isFlying()||player.isGliding(),player.isSwimming(),player.isOnGround(),player.getVelocity().getY()>.02,player.isSneaking(),moving,player.isSprinting(),player.isClimbing());
        String state=PlayerAnimation.state(snapshot),clip=PlayerAnimation.clip(i.model,state);
        if(!Objects.equals(clip,i.baseTrigger)){
            boolean bedTransition="sleep".equals(i.state)||"sleep".equals(state);
            if(bedTransition)i.blendFrom.clear();else beginBlend(i);
            i.baseTrigger=clip;
            i.blendStart=tick;i.animations=clip==null?List.of():List.of(chooseAnimation(i,clip));i.startTick=tick;i.previousSoundTime=-.000001;
        }
        i.state=state;i.playing=clip!=null;i.speed=1;
        float bodyYaw = PlayerAnimation.bodyYaw(state, player.getBodyYaw(), now.getYaw(), dx, dz);
        i.origin = SpawnPlacement.at(now, bodyYaw);
        i.headYaw = PlayerAnimation.relativeYaw(now.getYaw(), bodyYaw);
        i.headPitch = now.getPitch();
        if(snapshot.sleeping()){
            Location bedLocation=player.getBedLocation();
            if(bedLocation.getBlock().getBlockData() instanceof org.bukkit.block.data.type.Bed bed){
                i.origin=SpawnPlacement.sleeping(bedLocation,bed.getFacing(),bed.getPart()==org.bukkit.block.data.type.Bed.Part.HEAD);
                i.headYaw=0;i.headPitch=0;
            }
        }
        if(!i.origin.equals(previousOrigin))
            for(Display entity:i.entities)if(!entity.teleport(i.origin))throw Messages.failure("error.follow");
        i.previousLocation=now;
    }
    @EventHandler public void onQuit(PlayerQuitEvent event){String id=worn.get(event.getPlayer().getUniqueId());if(id!=null)removeInstance(id);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void onPlayerDamage(EntityDamageEvent event){
        if(!(event.getEntity() instanceof Player player)||event.getFinalDamage()<=0)return;
        Instance instance=wornBy(player);
        if(instance==null)return;
        String name=PlayerAnimation.clip(instance.model,"hurt");
        if(name!=null){
            String selected=chooseAnimation(instance,name);
            instance.hurt=new HurtPlayback(selected,withParallel(clip(instance,selected),true),tick);
        }
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void onDeath(PlayerDeathEvent event){
        Player player=event.getEntity();
        String id=worn.get(player.getUniqueId());
        if(id==null)return;
        Instance instance=instances.get(id);
        var death=clip(instance,"death");
        if(death==null||death.isHurt()){removeInstance(id);return;}
        String selected=chooseAnimation(instance,"death");
        death=clip(instance,selected);
        worn.remove(instance.owner,id);
        restoreWearer(instance);
        instance.deathSubject=player.getUniqueId();
        instance.owner=null;
        instance.action=null;
        instance.hurt=null;
        instance.blendFrom.clear();
        if(instance.nametag!=null){instance.nametag.remove();instance.nametag=null;}
        for(Display display:instance.entities)player.showEntity(this,display);
        for(int n=0;n<instance.model.parts().size();n++)if(instance.model.parts().get(n).heldItem()!=null)
            ((ItemDisplay)instance.entities.get(n)).setItemStack(new ItemStack(Material.AIR));
        instance.animations=List.of(selected);
        instance.startTick=tick;
        instance.speed=1;
        instance.playing=true;
        instance.previousSoundTime=-.000001;
        instance.headYaw=0;instance.headPitch=0;
        instance.removeAt=tick+Math.max(1,(long)Math.ceil(death.duration()*20.0))+2;
        update(instance,0,true);
    }

    private static Model.Animation clip(Instance instance,String name){
        return instance==null||name==null||instance.model.animations()==null?null:instance.model.animations().get(name);
    }
    private static String chooseAnimation(Instance instance,String requested) {
        return instance.variants.choose(instance.model.animationGroups(),requested,ThreadLocalRandom.current()::nextInt);
    }
    private static Model.Animation withParallel(Model.Animation clip,boolean parallel) {
        if (clip.runsInParallel()==parallel) return clip;
        return new Model.Animation(clip.duration(),clip.loop(),clip.tracks(),clip.sounds(),clip.interpolation(),clip.tags(),clip.itemUse(),parallel);
    }
    private Instance wornBy(Player player){return instances.get(worn.get(player.getUniqueId()));}
    private void startAction(Instance instance,Player player,String name,EquipmentSlot hand,String state){
        if ("manual".equals(instance.actionState)) return;
        var action=clip(instance,name);
        if(action==null||hand==null||"sleep".equals(instance.state))return;
        if(state.equals(instance.actionState)&&name.equals(instance.actionTrigger)&&hand==instance.actionHand
            && (!"use".equals(state)||instance.actionStart==tick))return;
        String selected=chooseAnimation(instance,name);
        var selectedClip=clip(instance,selected);
        if(selectedClip.parallel()==null)selectedClip=withParallel(selectedClip,action.runsInParallel());
        boolean left=(player.getMainHand()==MainHand.LEFT)==(hand==EquipmentSlot.HAND);
        instance.action=left?ItemAction.mirrored(selectedClip):selectedClip;
        instance.actionName=selected;
        instance.actionTrigger=name;
        instance.actionHand=hand;
        instance.actionStart=tick;
        instance.actionState=state;
        instance.actionSpeed=1;
    }
    private static String actionFor(Instance instance,String state,ItemStack stack){
        var match=matchItemAction(instance,state,stack);
        return match==null?null:match.name();
    }
    private static ItemAction.Match matchItemAction(Instance instance,String state,ItemStack stack){
        if(instance==null||stack==null||stack.getType().isAir())return null;
        return ItemAction.bestMatch(instance.model,state,stack.getType().name(),itemModel(stack));
    }
    static String itemModel(ItemStack stack) {
        var meta=stack.hasItemMeta()?stack.getItemMeta():null;
        var key=meta==null?null:meta.getItemModel();
        return key==null?null:key.toString();
    }
    private void useItem(Player player,EquipmentSlot hand,ItemStack stack,boolean released){
        Instance instance=wornBy(player);
        if(instance==null||hand==null)return;
        useItem(instance,player,hand,stack,released,actionFor(instance,"use",stack));
    }
    private void useItem(Instance instance,Player player,EquipmentSlot hand,ItemStack stack,boolean released,String name){
        if(name!=null) {
            startAction(instance,player,name,hand,"use");
            if(released)instance.releaseGraceUntil=tick+2;
        }
        if(instance.appearance!=null&&stack!=null&&!stack.getType().isAir()){
            instance.recentUseHand=hand;
            instance.recentUseItem=stack.clone();
            instance.recentUseUntil=tick+(name!=null&&"use".equals(instance.actionState)
                ? Math.max(1,(long)Math.ceil(instance.action.duration()*20.0)) : 6);
        }
    }
    private void updateAction(Instance instance,Player player){
        if ("manual".equals(instance.actionState)) return;
        boolean sleeping="sleep".equals(instance.state);
        instance.chargeSample=null;
        ItemStack activeItem=player.hasActiveItem()?player.getActiveItem():null;
        String charge=actionFor(instance,"charge",activeItem);
        KineticCharge timing=null;
        if(charge!=null){
            var weapon=activeItem.getData(DataComponentTypes.KINETIC_WEAPON);
            if(weapon!=null){
                timing=KineticCharge.from(weapon);
                int elapsed=player.getActiveItemUsedTime();
                if(timing.expired(elapsed))charge=null;
            }
        }
        if(!sleeping){
            if(charge!=null&&tick>instance.releaseGraceUntil){
                startAction(instance,player,charge,player.getActiveItemHand(),"charge");
                if(timing!=null&&instance.action!=null&&"kinetic".equals(clip(instance,charge).itemUse().timing()))
                    instance.chargeSample=timing.sample(player.getActiveItemUsedTime(),instance.action.duration());
                return;
            }
            if(instance.action!=null&&"use".equals(instance.actionState)&&(tick-instance.actionStart)/20.0<instance.action.duration())return;
            var main=matchItemAction(instance,"hold",player.getInventory().getItemInMainHand());
            var off=matchItemAction(instance,"hold",player.getInventory().getItemInOffHand());
            if(off!=null&&(main==null||off.rank()>main.rank())){
                startAction(instance,player,off.name(),EquipmentSlot.OFF_HAND,"hold");return;
            }
            if(main!=null){
                startAction(instance,player,main.name(),EquipmentSlot.HAND,"hold");return;
            }
        }
        if(instance.action!=null){
            beginBlend(instance);
            instance.action=null;
            instance.actionState=null;
        }
    }
    private void gesture(Player player,EquipmentSlot hand,ItemStack stack,ItemAction.Gesture event){
        var instance=wornBy(player);
        if(instance==null||hand==null||player.hasActiveItem()||"manual".equals(instance.actionState))return;
        boolean empty=stack==null||stack.getType().isAir();
        boolean interact=event==ItemAction.Gesture.INTERACT;
        // A successful right-click can also send an arm-swing packet.
        if(!interact&&instance.lastInteractHand==hand&&tick-instance.lastInteractTick<=1)return;
        if(interact&&empty&&hand==EquipmentSlot.OFF_HAND&&instance.lastInteractTick==tick)return;
        String name=ItemAction.gesture(instance.model,event,empty?"AIR":stack.getType().name(),empty?null:itemModel(stack));
        if(interact&&name!=null){
            instance.lastInteractTick=tick;
            instance.lastInteractHand=hand;
        }
        // Repeated mining packets should not continually rewind the wind-up.
        if(!interact&&name!=null&&name.equals(instance.actionTrigger)&&"use".equals(instance.actionState)
                &&hand==instance.actionHand&&tick-instance.actionStart<4
                &&(empty||stack.getType().name().endsWith("_PICKAXE")
                   ||clip(instance,name).itemUse().items().contains(event.selector)))return;
        useItem(instance,player,hand,stack,false,name);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void onItemSwing(PlayerArmSwingEvent event){
        Player player=event.getPlayer();
        if(player.hasActiveItem())return;
        var stack=player.getInventory().getItem(event.getHand());
        var material=stack.getType();
        if(material==Material.FISHING_ROD||material==Material.BOW||material==Material.CROSSBOW||material==Material.SHIELD)return;
        gesture(player,event.getHand(),stack,ItemAction.Gesture.SWING);
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void onToolInteract(PlayerInteractEvent event){
        if(event.getHand()==null)return;
        if(event.getAction()==org.bukkit.event.block.Action.LEFT_CLICK_BLOCK){
            if(event.useInteractedBlock()!=Event.Result.DENY && (event.getItem()==null||event.getMaterial().isAir()))
                gesture(event.getPlayer(),event.getHand(),event.getItem(),ItemAction.Gesture.SWING);
            return;
        }
        if(!event.getAction().isRightClick())return;
        if(event.useItemInHand()==Event.Result.DENY
            &&(!event.getMaterial().isAir()||event.useInteractedBlock()==Event.Result.DENY))return;
        Material material=event.getMaterial();
        if(material==Material.BOW||material==Material.CROSSBOW||material==Material.TRIDENT||
            material==Material.FISHING_ROD||material==Material.SHIELD||material==Material.FIREWORK_ROCKET&&event.getPlayer().isGliding())return;
        gesture(event.getPlayer(),event.getHand(),event.getItem(),ItemAction.Gesture.INTERACT);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void onEntityInteract(PlayerInteractEntityEvent event){
        var player=event.getPlayer();
        var stack=player.getInventory().getItem(event.getHand());
        var instance=wornBy(player);
        if(instance==null)return;
        // Entity interactions must not fire attacks or projectile-release clips.
        String name=ItemAction.gesture(instance.model,ItemAction.Gesture.INTERACT,"AIR",null);
        if(name==null||instance.lastInteractTick==tick)return;
        instance.lastInteractHand=event.getHand();
        instance.lastInteractTick=tick;
        useItem(instance,player,event.getHand(),stack,false,name);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void onEntityInteractAt(PlayerInteractAtEntityEvent event){
        onEntityInteract(event);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void onFishing(PlayerFishEvent event){
        if(event.getState()==PlayerFishEvent.State.FISHING){
            Player player=event.getPlayer();
            if(event.getHand()!=null)useItem(player,event.getHand(),player.getInventory().getItem(event.getHand()),false);
        }
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void onShot(EntityShootBowEvent event){
        if(event.getEntity() instanceof Player player&&event.getBow()!=null){
            useItem(player,event.getHand(),event.getBow(),true);
        }
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void onFlightBoost(PlayerElytraBoostEvent event){
        var wings=event.getPlayer().getInventory().getChestplate();
        useItem(event.getPlayer(),event.getHand(),wings,false);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void onTridentThrow(ProjectileLaunchEvent event){
        if(event.getEntity() instanceof Trident trident&&trident.getShooter() instanceof Player player)releaseTrident(player,trident.getItem());
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void onRiptide(PlayerRiptideEvent event){
        releaseTrident(event.getPlayer(),event.getItem());
    }
    private void releaseTrident(Player player,ItemStack stack){
        Instance instance=wornBy(player);
        if(instance==null)return;
        EquipmentSlot hand=player.hasActiveItem()?player.getActiveItemHand():instance.actionHand;
        if(hand==null)hand=player.getInventory().getItemInMainHand().getType()==Material.TRIDENT?EquipmentSlot.HAND:EquipmentSlot.OFF_HAND;
        useItem(player,hand,stack,true);
    }
    @EventHandler public void onJoin(PlayerJoinEvent event){
        getServer().getScheduler().runTask(this,()->restorePlayer(event.getPlayer()));
    }
    @EventHandler public void onRespawn(PlayerRespawnEvent event){getServer().getScheduler().runTask(this,()->restorePlayer(event.getPlayer()));}
    @EventHandler public void onChunkLoad(ChunkLoadEvent event){getServer().getScheduler().runTask(this,this::restorePlaced);}
    @EventHandler public void onWorldLoad(WorldLoadEvent event){getServer().getScheduler().runTask(this,this::restorePlaced);}
    private ItemStack customItem(Model.Part part) {
        ItemStack item = new ItemStack(Objects.requireNonNull(Material.matchMaterial(part.carrier())));
        if(part.itemModel()!=null)item.editMeta(meta -> Palette.applyModel(meta,part.itemModel()));
        return item;
    }
    private String spawnPlaced(Model model, Location origin, float headYaw, float headPitch, boolean persistent) {
        if (ModelLimits.exceeds(instances.size(),ModelLimits.maxInstances))
            throw Messages.failure("error.instance.limit",ModelLimits.maxInstances);
        requireEntityBudget(model.parts().size());
        String id=spawnModel(model,origin,headYaw,headPitch,true);
        if(persistent){storage.placed.put(id,record(id,instances.get(id)));saveState();}
        return id;
    }

    String addCustomBlock(Model model, Location origin, PersistentModels.BlockPlacement placement) {
        if (ModelLimits.exceeds(instances.size(), ModelLimits.maxInstances))
            throw Messages.failure("error.instance.limit", ModelLimits.maxInstances);
        requireEntityBudget(model.parts().size());
        String id = spawnModel(model, origin, 0, 0, true);
        storage.placed.put(id, new PersistentModels.Placed(id, model.name(), origin.getWorld().getUID(),
            origin.getX(), origin.getY(), origin.getZ(), origin.getYaw(), origin.getPitch(), 0, 0, null, 1, false, placement));
        try { saveState(); }
        catch (RuntimeException error) {
            storage.placed.remove(id);
            removeInstance(id);
            throw error;
        }
        return id;
    }

    void moveBlockDisplays(String id, Location target) {
        moveBlockDisplays(id, target, true);
    }

    void moveBlockDisplays(String id, Location target, boolean discontinuous) {
        Instance instance = instances.get(id);
        if (instance == null && !discontinuous) return;
        if (instance != null) {
            instance.origin = target.clone();
            if (discontinuous) {
                instance.poseRevision++;
                instance.readyPose = null;
                instance.secondaryMotion = null;
            }
            boolean moved = true;
            for (Display display : instance.entities) moved &= display.teleport(target);
            if (moved) return;
            removeInstance(id);
        }
        restorePlaced();
    }

    void playCustomBlock(String id, String animation, double speed) {
        var saved = storage.placed.get(id);
        if (saved == null || saved.block() == null) throw Messages.failure("error.block.missing");
        var instance = instances.get(id);
        if (instance != null) {
            playPlaced(id, instance, animation, speed);
            return;
        }
        var model = requireModel(saved.model());
        if (!Double.isFinite(speed) || speed < .05 || speed > 20) throw Messages.failure("error.play.speed");
        if (!model.playableAnimations().containsKey(animation))
            throw Messages.failure("error.animation.missing", model.name());
        AnimationVariants choice = new AnimationVariants();
        var previous = unloadedVariants.get(id);
        if (previous != null) choice.copyFrom(previous);
        String selected = choice.choose(model.animationGroups(), animation, ThreadLocalRandom.current()::nextInt);
        storage.placed.put(id, new PersistentModels.Placed(id, saved.model(), saved.world(), saved.x(), saved.y(), saved.z(),
            saved.yaw(), saved.pitch(), 0, 0, selected, speed, true, saved.block()));
        try {
            saveState();
            if (model.animationGroups()!=null && !model.animationGroups().isEmpty()) unloadedVariants.put(id,choice);
        }
        catch (RuntimeException error) {
            storage.placed.put(id, saved);
            throw error;
        }
    }

    private void playPlaced(String id,Instance instance,String animation,double speed) {
        if(!Double.isFinite(speed)||speed<.05||speed>20)throw Messages.failure("error.play.speed");
        animation=chooseAnimation(instance,animation);
        var selected=clip(instance,animation);
        if(selected==null)throw Messages.failure("error.animation.missing",instance.model.name());
        if(selected.runsInParallel()&&instance.playing){
            instance.action=selected;instance.actionName=animation;instance.actionState="manual";
            instance.actionStart=tick;instance.actionSpeed=speed;instance.actionPreviousSoundTime=-.000001;
            return;
        }
        beginBlend(instance);
        instance.action=null;instance.actionState=null;instance.animations=List.of(animation);
        instance.dormantFinalTime = Double.NaN;
        instance.speed=speed;instance.playing=true;instance.startTick=tick;instance.previousSoundTime=-.000001;
        persistPlacedIfSaved(id,instance);
    }

    private void stopPlaced(String id,Instance instance) {
        instance.playing=false;instance.action=null;instance.actionState=null;instance.blendFrom.clear();
        instance.dormantFinalTime = Double.NaN;
        if (!instance.entities.isEmpty()) update(instance,0,false);
        persistPlacedIfSaved(id,instance);
    }

    private void persistPlacedIfSaved(String id,Instance instance){
        if(storage.placed.containsKey(id)){storage.placed.put(id,record(id,instance));saveState();}
    }

    private void openActionMenu(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) throw Messages.failure("error.menu.player");
        if (args.length > 3) throw Messages.failure("error.menu.syntax");
        String id = worn.get(player.getUniqueId());
        String mode = null;
        if (args.length > 1) {
            if ("dialog".equalsIgnoreCase(args[1]) || "chest".equalsIgnoreCase(args[1])) {
                if (args.length != 2) throw Messages.failure("error.menu.syntax");
                mode = args[1].toLowerCase(Locale.ROOT);
            } else {
                id = args[1];
                if (args.length == 3) mode = args[2].toLowerCase(Locale.ROOT);
            }
        }
        if (mode != null && !Set.of("dialog", "chest").contains(mode)) throw Messages.failure("error.menu.syntax");
        Instance instance = instances.get(id);
        if (instance == null) throw Messages.failure("error.menu.target");
        var target = new ActionMenus.Target(id, instance.model, instance.menuIdentity);
        if (!canUseMenu(player, target)) throw Messages.failure("error.menu.target");
        if (instance.model.actionMenu() == null) throw Messages.failure("error.menu.missing");
        actionMenus.open(player, target, mode);
    }

    boolean canUseMenu(Player player, ActionMenus.Target target) {
        Instance instance = instances.get(target.id());
        return allowed(player, "menu") && instance != null && instance.menuIdentity == target.identity()
            && instance.removeAt == Long.MAX_VALUE
            && (instance.owner == null ? allowed(player, "play") : instance.owner.equals(player.getUniqueId()));
    }

    Component menuMessage(Player player, String key, Object... values) {
        return Component.text(msg(player, key, values));
    }

    String blockError(Player player, IllegalArgumentException error) {
        return messages.error(locale(player), error);
    }

    boolean menuState(ActionMenus.Target target, ModelActionMenu.Condition condition) {
        if (condition == null) return false;
        var instance = instances.get(target.id());
        if (instance == null) return false;
        if (condition.modelVisible() != null && condition.modelVisible() == instance.menuHidden) return false;
        if (condition.animation() != null) {
            var group = instance.model.animationGroups() == null ? null : instance.model.animationGroups().get(condition.animation());
            var names = group == null ? List.of(condition.animation()) : group.animations();
            if (!(instance.action != null && names.contains(instance.actionName))
                && !(instance.playing && instance.animations.stream().anyMatch(names::contains))) return false;
        }
        if (condition.visible() == null) return true;
        if (instance.menuHidden) return false;
        var targets = new HashSet<>(menuParts(instance.model, condition.visible()));
        return instance.model.parts().stream().anyMatch(part -> targets.contains(part.id())
            && instance.model.motion(part, null, 0, false).visible() && !instance.menuHiddenParts.contains(part.id())
            && (instance.appearance == null || !instance.appearance.hidden(part.id())));
    }

    void runMenuEvents(Player player, ActionMenus.Target target, List<ModelActionMenu.Event> events) {
        if (!canUseMenu(player, target)) return;
        Instance instance = instances.get(target.id());
        boolean previouslyHidden = instance.menuHidden;
        boolean visibilityChanged = false;
        try {
            for (var event : events) {
                switch (event.type()) {
                    case "play" -> {
                        double speed = event.speed() == null ? 1 : event.speed();
                        if (instance.owner == null) playPlaced(target.id(), instance, event.animation(), speed);
                        else {
                            beginBlend(instance);
                            instance.actionName = chooseAnimation(instance, event.animation());
                            instance.action = clip(instance, instance.actionName);
                            instance.actionState = "manual";
                            instance.actionHand = null;
                            instance.actionStart = tick;
                            instance.actionSpeed = speed;
                            instance.actionPreviousSoundTime = -.000001;
                            instance.chargeSample = null;
                            instance.poseRevision++;
                        }
                    }
                    case "stop" -> {
                        if (instance.owner == null) stopPlaced(target.id(), instance);
                        else if ("manual".equals(instance.actionState)) {
                            beginBlend(instance);
                            instance.action = null;
                            instance.actionState = null;
                        }
                    }
                    case "outfit" -> {
                        setMenuParts(instance, event.hide(), true);
                        setMenuParts(instance, event.show(), false);
                        visibilityChanged = true;
                    }
                    default -> {
                        if (event.target() == null)
                            instance.menuHidden = "toggle".equals(event.type()) ? !instance.menuHidden : "hide".equals(event.type());
                        else {
                            var parts = menuParts(instance.model, event.target());
                            boolean hide = "hide".equals(event.type())
                                || "toggle".equals(event.type()) && !instance.menuHiddenParts.containsAll(parts);
                            if (hide) instance.menuHiddenParts.addAll(parts);
                            else instance.menuHiddenParts.removeAll(parts);
                        }
                        visibilityChanged = true;
                    }
                }
            }
        } catch (IllegalArgumentException error) {
            tell(player, "command.failed", messages.error(locale(player), error));
        }
        if (visibilityChanged && instance.displayedPose != null) applyPose(instance, instance.displayedPose);
        if (instance.owner != null && previouslyHidden != instance.menuHidden) {
            if (instance.menuHidden) restoreWearer(instance);
            else {
                player.setInvisible(true);
                hideEquipment(instance,player,true);
            }
            applyOwnerVisibility(instance, player);
            instance.nametagSneaking = null;
            updateNametag(instance);
        }
    }

    private static void setMenuParts(Instance instance, List<String> targets, boolean hide) {
        if (targets == null) return;
        for (String target : targets) {
            var parts = menuParts(instance.model, target);
            if (hide) instance.menuHiddenParts.addAll(parts);
            else instance.menuHiddenParts.removeAll(parts);
        }
    }

    static List<String> menuParts(Model model, String target) {
        var groups = model.groups() == null ? List.<Model.Group>of() : model.groups();
        return model.parts().stream().filter(part -> part.id().equals(target) || under(groups, part.group(), target))
            .map(Model.Part::id).toList();
    }

    private final class ModelService implements DisplayCustomService {
        private void requirePrimaryThread(){
            if(!isEnabled()||!Bukkit.isPrimaryThread())throw new IllegalStateException("DisplayCustom API requires the enabled plugin on the primary server thread.");
        }

        @Override public Set<String> modelIds(){
            requirePrimaryThread();
            return Set.copyOf(models.keySet());
        }

        @Override public Set<String> blockModelIds() {
            requirePrimaryThread();
            return Set.copyOf(customBlockModelIds());
        }

        @Override public Optional<String> playerModel(Player player) {
            requirePrimaryThread();
            Instance instance = wornBy(player);
            return Optional.ofNullable(instance == null ? storage.players.get(player.getUniqueId()) : instance.model.name());
        }

        @Override public void bindPlayer(Player player, String modelId) {
            requirePrimaryThread();
            bindPlayerModel(player, requireModel(modelId), true);
        }

        @Override public boolean unbindPlayer(Player player) {
            requirePrimaryThread();
            UUID uuid = player.getUniqueId();
            String previous = storage.players.remove(uuid);
            String id = worn.get(uuid);
            if (previous == null && id == null) return false;
            try { saveState(); }
            catch (RuntimeException error) {
                if (previous != null) storage.players.put(uuid, previous);
                throw error;
            }
            if (id != null) removeInstance(id);
            return true;
        }

        @Override public io.github.displaycustom.api.CustomBlock setBlock(String modelId, Location location) {
            requirePrimaryThread();
            return customBlocks.place(modelId, location, null);
        }

        @Override public io.github.displaycustom.api.CustomBlock moveBlock(String instanceId, Location location) {
            requirePrimaryThread();
            return customBlocks.move(instanceId, location);
        }

        @Override public Optional<io.github.displaycustom.api.CustomBlock> blockAt(Location location) {
            requirePrimaryThread();
            return customBlocks.at(location);
        }

        @Override public Optional<io.github.displaycustom.api.CustomBlock> block(String instanceId) {
            requirePrimaryThread();
            return customBlocks.find(instanceId);
        }

        @Override public List<io.github.displaycustom.api.CustomBlock> placedBlocks() {
            requirePrimaryThread();
            return customBlocks.list();
        }

        @Override public ItemStack blockItem(String modelId, int amount, String components) {
            requirePrimaryThread();
            return customBlocks.item(modelId, amount, components);
        }

        @Override public void playBlock(String instanceId, String animationName, double speed) {
            requirePrimaryThread();
            playCustomBlock(instanceId, animationName, speed);
        }

        @Override public boolean removeBlock(String instanceId) {
            requirePrimaryThread();
            return customBlocks.remove(instanceId);
        }

        @Override public Set<String> animationNames(String modelId){
            requirePrimaryThread();
            return Set.copyOf(requireModel(Objects.requireNonNull(modelId,"modelId")).playableAnimations().keySet());
        }

        @Override public String spawn(String modelId, Location location, boolean persistent){
            requirePrimaryThread();
            if(location==null||!location.isWorldLoaded()||!Double.isFinite(location.getX())
                ||!Double.isFinite(location.getY())||!Double.isFinite(location.getZ())||!Float.isFinite(location.getYaw()))
                throw Messages.failure("error.api.location");
            var origin=SpawnPlacement.at(location);
            return spawnPlaced(requireModel(Objects.requireNonNull(modelId,"modelId")),origin,0,0,persistent);
        }

        private Instance placed(String id){
            Instance instance=instances.get(id);
            if(instance==null||instance.owner!=null)throw Messages.failure("error.instance.missing");
            if(instance.removeAt!=Long.MAX_VALUE)throw Messages.failure("error.instance.death");
            return instance;
        }

        @Override public void play(String instanceId,String animationName,double speed){
            requirePrimaryThread();
            playPlaced(instanceId,placed(instanceId),animationName,speed);
        }

        @Override public void stop(String instanceId){
            requirePrimaryThread();
            stopPlaced(instanceId,placed(instanceId));
        }

        @Override public boolean remove(String instanceId){
            requirePrimaryThread();
            if (customBlocks.remove(instanceId)) return true;
            Instance instance=instances.get(instanceId);
            if(instance!=null&&(instance.owner!=null||instance.deathSubject!=null))return false;
            boolean saved=storage.placed.remove(instanceId)!=null;
            if(instance!=null||saved)removeInstance(instanceId);
            if(saved)saveState();
            return saved||instance!=null;
        }
    }

    private String spawnModel(Model model, Location origin, float headYaw,float headPitch) {
        return spawnModel(model, origin, headYaw, headPitch, false);
    }

    private String spawnModel(Model model, Location origin, float headYaw, float headPitch, boolean canSleep) {
        String id;
        do { id = UUID.randomUUID().toString().substring(0, 8); } while (instances.containsKey(id)||storage!=null&&storage.placed.containsKey(id));
        Instance instance = new Instance(model, poseSamplers.computeIfAbsent(model, Model.PoseSampler::new));
        if (model.equipmentAppearance() != null && !model.equipmentAppearance().isEmpty())
            instance.appearance = new EquippedAppearance(model);
        if (model.actionMenu() != null) setMenuParts(instance, model.actionMenu().initiallyHidden(), true);
        instance.startTick = tick; instance.origin=origin.clone();instance.headYaw=headYaw;instance.headPitch=headPitch;
        try {
            if (!canSleep || placedViewDistance == 0 || hasViewer(origin, placedViewDistance)) {
                createDisplays(instance);
                update(instance,0,false);
            }
            instances.put(id, instance);
        } catch (RuntimeException e) { instance.remove(); throw e; }
        return id;
    }

    private void createDisplays(Instance instance) {
        for (var part : instance.model.parts()) instance.entities.add(createDisplay(instance.origin, part, false));
    }

    Display createDisplay(Location origin, Model.Part part, boolean preview) {
        return switch (part.entityType()) {
            case "block" -> origin.getWorld().spawn(origin, BlockDisplay.class, d -> {
                    d.setBlock(Objects.requireNonNull(Material.matchMaterial(part.material())).createBlockData());
                    configureDisplay(d, part, preview);
                });
            case "item" -> {
                ItemStack item = customItem(part);
                yield origin.getWorld().spawn(origin, ItemDisplay.class, d -> {
                    d.setItemDisplayTransform(part.heldItem()==null?ItemDisplay.ItemDisplayTransform.NONE:HeldItemVisuals.context(part.heldItem().equals("left")));
                    d.setItemStack(part.heldItem()==null?item:new ItemStack(Material.AIR));
                    configureDisplay(d, part, preview);
                });
            }
            default -> origin.getWorld().spawn(origin, TextDisplay.class, d -> configureDisplay(d, part, preview));
        };
    }
    private void configureDisplay(Display display, Model.Part part, boolean preview) {
        display.setPersistent(false); display.setInvulnerable(true);
        if (preview) display.setVisibleByDefault(false);
        if (part.isEmissive() || preview) display.setBrightness(new Display.Brightness(15, 15));
        display.setInterpolationDuration(1); display.setViewRange(1);
        display.setTeleportDuration(1);
    }
    private void animate() {
        tick++;
        collectPoseBatch();
        List<PoseJob> jobs = poseBatch == null ? new ArrayList<>() : null;
        // Wake whole models, spreading simultaneous arrivals across ticks.
        int visibilityBudget = Model.MAX_PARTS;
        for(var entry:new ArrayList<>(instances.entrySet())) {
            String instanceId = entry.getKey();
            Instance i = entry.getValue();
            if(tick>=i.removeAt){removeInstance(entry.getKey());continue;}
            try {
            if(i.owner!=null){
                Player player=getServer().getPlayer(i.owner);
                if(player==null||!player.isOnline()||player.isDead()||player.getGameMode()==GameMode.SPECTATOR){removeInstance(entry.getKey());continue;}
                if(!validDisplays(i)){
                    // Displays can unload during a world change. Recreate without altering visibility ownership.
                    var origin=SpawnPlacement.at(player.getLocation(),player.getBodyYaw());
                    String replacement=spawnModel(i.model,origin,PlayerAnimation.relativeYaw(player.getYaw(),origin.getYaw()),player.getPitch());
                    Instance next=instances.get(replacement);next.owner=i.owner;next.wasInvisible=i.wasInvisible;next.showModelToOwner=i.showModelToOwner;next.previousLocation=player.getLocation();
                    next.hurt=i.hurt;
                    next.variants.copyFrom(i.variants);
                    next.baseTrigger=i.baseTrigger;
                    next.animations=i.animations;
                    next.startTick=i.startTick;
                    next.previousSoundTime=i.previousSoundTime;
                    next.state=i.state;
                    next.menuHidden = i.menuHidden;
                    next.menuHiddenParts.clear();
                    next.menuHiddenParts.addAll(i.menuHiddenParts);
                    applyPose(next, next.displayedPose);
                    i.remove();instances.remove(entry.getKey());worn.put(next.owner,replacement);i=next;
                    instanceId = replacement;
                    attachNametag(i,player);
                    applyOwnerVisibility(i,player);
                }
                follow(i,player);
                updateAction(i,player);
                syncHeldItems(i,player);
                if (!i.menuHidden) {
                    selfBodyVisibility.update(player,i.showModelToOwner||i.wasInvisible||player.hasPotionEffect(PotionEffectType.INVISIBILITY));
                    hideEquipment(i,player,tick%10==0);
                }
            }else{
                if (visibilityBudget > 0 && i.removeAt == Long.MAX_VALUE
                    && (placedViewDistance > 0 || i.entities.isEmpty())
                    && Math.floorMod(tick + System.identityHashCode(i), 5) == 0) {
                    if (updatePlacedVisibility(i)) visibilityBudget -= i.model.parts().size();
                }
                if (!i.entities.isEmpty() && !validDisplays(i)) { removeInstance(entry.getKey()); continue; }
            }
            boolean rendered = !i.entities.isEmpty();
            if("manual".equals(i.actionState)&&i.action!=null){
                double elapsed=(tick-i.actionStart)/20.0*i.actionSpeed;
                for(var trigger:rendered ? i.model.soundsBetween(List.of(i.actionName),i.actionPreviousSoundTime,elapsed) : List.<Model.Trigger>of()){
                    var event=trigger.event();
                    i.origin.getWorld().playSound(i.origin,event.sound(),SoundCategory.RECORDS,event.volume(),event.pitch());
                }
                i.actionPreviousSoundTime=elapsed;
                if(!i.action.loop()&&elapsed>=i.action.duration()){beginBlend(i);i.action=null;i.actionState=null;}
            }
            if(i.hurt!=null){
                double elapsed=(tick-i.hurt.start())/20.0;
                double previous=elapsed<=.05?-.000001:elapsed-.05;
                for(var trigger:i.model.soundsBetween(List.of(i.hurt.name()),previous,elapsed)){
                    var event=trigger.event();
                    i.origin.getWorld().playSound(i.origin,event.sound(),SoundCategory.RECORDS,event.volume(),event.pitch());
                }
                if(elapsed>=i.hurt.clip().duration())i.hurt=null;
            }
            boolean animated = i.playing || i.action != null || i.hurt != null || !i.blendFrom.isEmpty();
            double seconds = animated ? (tick - i.startTick) / 20.0 * i.speed : 0;
            if (animated) {
                var baseSounds=rendered&&i.playing&&(i.action==null||i.action.runsInParallel())
                    ?i.model.soundsBetween(i.animations,i.previousSoundTime,seconds):List.<Model.Trigger>of();
                for(var trigger:baseSounds){
                    var event=trigger.event();
                    i.origin.getWorld().playSound(i.origin,event.sound(),SoundCategory.RECORDS,event.volume(),event.pitch());
                }
                i.previousSoundTime=seconds;
            }
            if (rendered && (animated || i.owner != null || needsPlacedPhysics(i))) {
                boolean finishedBase = !animated && i.owner == null && !Double.isNaN(i.dormantFinalTime);
                updatePose(i, finishedBase ? i.dormantFinalTime : seconds, animated || finishedBase, jobs);
            }
            else if (!rendered && i.playing && finished(i, seconds)) {
                i.dormantFinalTime = seconds;
                i.playing = false;
            }
            if (i.owner != null) updateNametag(i);
            }catch(RuntimeException error){
                String id=i.owner==null?entry.getKey():worn.getOrDefault(i.owner,entry.getKey());removeInstance(id);getLogger().warning(msg(null, "log.instance-cleanup", id, messages.error(null,error)));
                continue;
            }
            if (storage.debug().modelIdTag()) {
                try { updateModelIdTag(instanceId, i); }
                catch (RuntimeException error) {
                    i.removeModelIdTag();
                    if (tick % 20 == 0) getLogger().warning(messages.error(null, error));
                }
            }
        }
        if (jobs != null && !jobs.isEmpty()) submitPoseBatch(jobs);
        if(storage.debug().playerStatus())for(var entry:debugPanels.entrySet()){
            Player player=getServer().getPlayer(entry.getKey());
            if(player!=null&&player.isOnline())updateDebugText(player,entry.getValue());
        }
    }

    private static boolean needsPlacedPhysics(Instance instance) {
        if (!instance.sampler.hasPhysics) return false;
        var motion = instance.secondaryMotion;
        if (motion == null || motion.moving() || instance.readyPose != null) return true;
        var origin = instance.origin;
        return !motion.body().samePlacement(origin.getWorld().getUID(), origin.getX(), origin.getY(),
            origin.getZ(), origin.getYaw(), false);
    }

    private void submitPoseBatch(List<PoseJob> candidates) {
        List<PoseJob> selected = candidates;
        if (placedPoseBudget > 0) {
            selected = new ArrayList<>(candidates.size());
            var placed = new ArrayList<PoseJob>();
            for (PoseJob job : candidates) {
                Instance i = job.instance;
                if (i.owner != null || i.removeAt != Long.MAX_VALUE) selected.add(job);
                else placed.add(job);
            }
            // Oldest request first so busy scenes give every placed model a turn.
            placed.sort(Comparator.comparingLong(job -> job.instance.lastPoseRequest));
            int remaining = placedPoseBudget;
            for (PoseJob job : placed) {
                if (remaining <= 0) break;
                selected.add(job);
                remaining -= job.instance.model.parts().size();
            }
        }
        for (PoseJob request : selected) request.instance.lastPoseRequest = tick;
        List<PoseJob> batch = selected;
        poseBatch = poseWorker.submit(() -> samplePoseBatch(batch));
    }

    private boolean hasViewer(Location origin, int distance) {
        double rangeSquared = (double) distance * distance;
        for (Player player : getServer().getOnlinePlayers()) {
            if (player.getWorld().equals(origin.getWorld()) && player.getLocation().distanceSquared(origin) <= rangeSquared) return true;
        }
        return false;
    }

    private boolean updatePlacedVisibility(Instance i) {
        if (i.entities.isEmpty()) {
            if (placedViewDistance > 0 && !hasViewer(i.origin, placedViewDistance)) return false;
            if (!i.origin.getWorld().isChunkLoaded(i.origin.getBlockX() >> 4, i.origin.getBlockZ() >> 4)) return false;
            // After a dormant interval, render at the current time or retain a completed one-shot pose.
            double elapsed = (tick - i.startTick) / 20.0 * i.speed;
            boolean animated = i.playing || i.action != null;
            boolean completed = !Double.isNaN(i.dormantFinalTime);
            createDisplays(i);
            update(i, animated ? elapsed : completed ? i.dormantFinalTime : 0, animated || completed);
            return true;
        }
        if (hasViewer(i.origin, placedViewDistance + 16)) return false;
        i.remove();
        i.entities.clear();
        i.matrices.clear();
        i.blendFrom.clear();
        Arrays.fill(i.sentMatrices, null);
        Arrays.fill(i.motionValues, null);
        Arrays.fill(i.textValues, null);
        Arrays.fill(i.snap, false);
        i.poseRevision++;
        i.displayedPose = null;
        i.readyPose = null;
        i.secondaryMotion = null;
        return true;
    }

    private boolean validDisplays(Instance instance) {
        int size = instance.entities.size();
        if (!instance.entities.getFirst().isValid()) return false;
        // Check a different slice each tick, keeping full-model scans out of the hot path.
        int slice = Math.floorMod(tick + System.identityHashCode(instance), 20);
        for (int index = 1 + (size - 1) * slice / 20; index < 1 + (size - 1) * (slice + 1) / 20; index++) {
            if (!instance.entities.get(index).isValid()) return false;
        }
        return true;
    }

    private void collectPoseBatch() {
        if (poseBatch == null || !poseBatch.isDone()) return;
        try {
            for (SampledPose pose : poseBatch.get()) {
                Instance instance = pose.job.instance;
                if (instance.poseRevision == pose.job.timeline.revision) instance.readyPose = pose;
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException error) {
            getLogger().log(java.util.logging.Level.WARNING, "Display Custom pose worker failed", error.getCause());
        } finally {
            poseBatch = null;
        }
    }

    private static List<SampledPose> samplePoseBatch(List<PoseJob> jobs) {
        var poses = new IdentityHashMap<Model.PoseSampler, Map<Model.PoseInput, Model.PartPose[]>>();
        var results = new ArrayList<SampledPose>(jobs.size());
        for (PoseJob job : jobs) {
            if (Thread.currentThread().isInterrupted()) break;
            try {
                if (job.body != null) {
                    var pose = job.sampler.sample(job.input, job.body, job.previousMotion);
                    results.add(new SampledPose(job, pose.parts(), pose.state(), null));
                } else {
                    var shared = poses.computeIfAbsent(job.sampler, ignored -> new HashMap<>());
                    var parts = shared.computeIfAbsent(job.input, job.sampler::sample);
                    results.add(new SampledPose(job, parts, null, null));
                }
            } catch (RuntimeException error) {
                results.add(new SampledPose(job, null, null, error));
            }
        }
        return results;
    }

    private PoseJob poseJob(Instance i, double seconds, boolean animated) {
        var base = animated ? i.animations : List.<String>of();
        double actionTime=i.chargeSample!=null&&"charge".equals(i.actionState)
            ?i.chargeSample:(tick-i.actionStart)/20.0*i.actionSpeed;
        if("use".equals(i.actionState)&&i.action!=null&&i.action.loop())actionTime=Math.min(actionTime,Math.nextDown((double)i.action.duration()));
        var action=Model.Layer.of(i.action,actionTime);
        var hurt=i.hurt==null?null:new Model.Layer(i.hurt.clip(),(tick-i.hurt.start())/20.0);
        var timeline = new PoseTimeline(i.poseRevision, i.startTick, i.actionStart, i.action, i.hurt, base);
        var origin = i.origin;
        var body = i.sampler.hasPhysics ? new SecondaryMotion.Body(tick, origin.getWorld().getUID(), origin.getX(),
            origin.getY(), origin.getZ(), origin.getYaw(), "sleep".equals(i.state)) : null;
        return new PoseJob(i, i.sampler, timeline, i.sampler.input(base, seconds, i.headYaw, i.headPitch, action, hurt),
            body, i.secondaryMotion);
    }

    private void updatePose(Instance i, double seconds, boolean animated, List<PoseJob> jobs) {
        PoseJob next = poseJob(i, seconds, animated);
        SampledPose ready = i.readyPose;
        i.readyPose = null;
        if (ready != null && ready.job.timeline.equals(next.timeline)
            && (next.body == null || !next.body.discontinuousFrom(ready.job.body))) {
            if (ready.failure != null) throw ready.failure;
            applyPose(i, ready);
            if (i.owner == null && i.playing && finished(i, ready.job.input.seconds())) {
                i.dormantFinalTime = ready.job.input.seconds();
                i.playing = false;
                if (i.action == null && i.hurt == null && i.blendFrom.isEmpty()) return;
            }
            if (next.body != null) next = poseJob(i, seconds, animated);
        }
        boolean same = i.displayedPose != null && i.displayedPose.job.input.equals(next.input);
        if (same && (i.heldDirty || !i.blendFrom.isEmpty())) applyPose(i, i.displayedPose);
        boolean needsPhysics = next.body != null && (i.secondaryMotion == null || i.secondaryMotion.moving()
            || !next.body.samePlacement(i.secondaryMotion.body()));
        if (jobs == null || same && !needsPhysics) return;
        // Rate-limit placed models only; always queue a changed timeline and the final pose.
        if (i.owner == null && i.displayedPose != null && i.displayedPose.job.timeline.equals(next.timeline)
            && tick - i.lastPoseRequest < placedAnimationInterval && !finished(i, seconds)) return;
        jobs.add(next);
    }

    private static boolean finished(Instance instance, double seconds) {
        if (instance.animations.isEmpty()) return false;
        for (String name : instance.animations) {
            var clip = instance.model.animations().get(name);
            if (clip.loop() || seconds < clip.duration()) return false;
        }
        return true;
    }

    private void update(Instance i, double seconds, boolean animated) {
        i.poseRevision++;
        i.readyPose = null;
        i.secondaryMotion = null;
        PoseJob job = poseJob(i, seconds, animated);
        applyPose(i, new SampledPose(job, job.sampler.sample(job.input), null, null));
        if (i.owner != null) updateNametag(i);
    }

    private void applyPose(Instance i, SampledPose pose) {
        boolean blending = !i.blendFrom.isEmpty() && tick - i.blendStart < 3;
        for (int n = 0; n < i.entities.size(); n++) {
            var entity = i.entities.get(n);
            var part = i.model.parts().get(n);
            var value = pose.parts[n];
            var state = value.motion();
            if (state.visible() && (i.menuHidden || i.menuHiddenParts.contains(part.id()) || i.appearance != null && i.appearance.hidden(part.id())))
                state = new Model.MotionState(false, state.step(), state.stepSegments());
            boolean snap = state.snapFrom(i.motionValues[n]);
            i.motionValues[n] = state;
            Matrix4f matrix = value.matrix();
            if (blending && !snap && !value.overlaid()) {
                Matrix4f from = i.blendFrom.get(part.id());
                if (from != null) matrix = PoseBlend.blend(from, matrix, (tick - i.blendStart + 1) / 4f);
            }
            ItemStack held = part.heldItem() == null ? null : ((ItemDisplay)entity).getItemStack();
            if (state.visible() && (held == null || !held.getType().isAir())) i.matrices.put(part.id(), matrix);
            else i.matrices.remove(part.id());
            if (!state.visible()) {
                matrix = HIDDEN_PART;
            } else if (held != null && !held.getType().isAir() && part.heldItem().equals(i.activeItemSide)
                    && !held.isDataOverridden(DataComponentTypes.ITEM_MODEL)
                    && (i.appearance == null || i.appearance.item(part.heldItem()) == null)) {
                matrix = new Matrix4f(matrix);
                HeldItemVisuals.applyUsePose(matrix, held.getType(), part.heldItem().equals("left"));
            }
            if (!matrix.equals(i.sentMatrices[n])) {
                if (snap != i.snap[n]) {
                    entity.setInterpolationDuration(snap ? 0 : 1);
                    i.snap[n] = snap;
                }
                entity.setTransformationMatrix(matrix);
                entity.setInterpolationDelay(0);
            }
            i.sentMatrices[n] = matrix;
            if (entity instanceof TextDisplay text && !value.text().equals(i.textValues[n])) {
                TextDisplays.configure(text, value.text());
                i.textValues[n] = value.text();
            }
        }
        if (!blending) i.blendFrom.clear();
        if (i.owner != null || storage.debug().modelIdTag()) i.nametagTop = i.model.topHeight(i.matrices, i.origin.getPitch());
        i.displayedPose = pose;
        i.secondaryMotion = pose.motion;
        i.heldDirty = false;
    }
    private void hideEquipment(Instance instance,Player player,boolean refresh){
        instance.equipment.hide(player,getServer().getOnlinePlayers(),refresh,
            instance.appearance!=null&&instance.appearance.replacesChest());
    }

    private void syncHeldItems(Instance instance,Player player){
        boolean leftMain=player.getMainHand()==MainHand.LEFT;
        String activeSide=player.hasActiveItem()
            ? ((player.getActiveItemHand()==EquipmentSlot.HAND)==leftMain?"left":"right") : null;
        if (!Objects.equals(activeSide, instance.activeItemSide)) instance.heldDirty = true;
        instance.activeItemSide = activeSide;
        if (instance.appearance != null) {
            String using = activeSide;
            if (using == null && instance.recentUseHand != null && tick < instance.recentUseUntil) {
                var current = player.getInventory().getItem(instance.recentUseHand);
                if (current.getType()==instance.recentUseItem.getType()
                    && Objects.equals(itemModel(current),itemModel(instance.recentUseItem)))
                    using = (instance.recentUseHand==EquipmentSlot.HAND)==leftMain ? "left" : "right";
            }
            instance.heldDirty |= instance.appearance.update(player, leftMain, using);
        }
        for(int index : instance.sampler.heldSlots){
            var part=instance.model.parts().get(index);
            if(part.heldItem()==null)continue;
            boolean main=part.heldItem().equals("left")==leftMain;
            ItemStack stack=player.getInventory().getItem(main?EquipmentSlot.HAND:EquipmentSlot.OFF_HAND);
            if (instance.appearance != null && instance.appearance.item(part.heldItem()) != null)
                stack=instance.appearance.item(part.heldItem());
            ItemDisplay display=(ItemDisplay)instance.entities.get(index);
            if(!display.getItemStack().equals(stack)){
                display.setItemStack(stack.clone());
                instance.heldDirty = true;
            }
        }
    }
    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onChunkUnload(ChunkUnloadEvent event) {
        customBlocks.followMovementBases();
        for(var entry:new ArrayList<>(instances.entrySet())) {
            Instance i = entry.getValue();if(i.owner!=null)continue;
            if (i.origin.getWorld().equals(event.getWorld()) && (i.origin.getBlockX() >> 4) == event.getChunk().getX()
                    && (i.origin.getBlockZ() >> 4) == event.getChunk().getZ()) {
                removeInstance(entry.getKey());
            }
        }
    }
    @Override public void onDisable() {
        if (playerModelList != null) playerModelList.close();
        if (customBlocks != null) customBlocks.close();
        if (poseBatch != null) poseBatch.cancel(true);
        if (poseWorker != null) poseWorker.shutdownNow();
        poseBatch = null;
        poseSamplers.clear();
        getServer().getServicesManager().unregisterAll(this);
        new ArrayList<>(instances.keySet()).forEach(this::removeInstance);
        debugPanels.values().forEach(DebugPanel::remove);debugPanels.clear();
    }
    @Override public List<String> onTabComplete(CommandSender s, Command c, String alias, String[] a) {
        if (a.length >= 2 && "block".equalsIgnoreCase(a[0])) {
            return allowed(s, "block") ? customBlocks.complete(a) : List.of();
        }
        if (a.length == 2 && "ui".equalsIgnoreCase(a[0]))
            return allowed(s,"ui") && "playermodellist".startsWith(a[1].toLowerCase(Locale.ROOT)) ? List.of("playerModelList") : List.of();
        Collection<String> choices = a.length == 1 ? CommandHelp.COMMANDS
            : a.length == 2 ? (a[0].equalsIgnoreCase("debug") ? List.of("playerstatus", "modelIDTag") : List.of("spawn", "modelinfo", "use").contains(a[0].toLowerCase(Locale.ROOT)) ? models.keySet() : List.of("play", "stop", "remove").contains(a[0].toLowerCase(Locale.ROOT)) ? instances.keySet() : List.of()) : List.of();
        if (a.length == 2 && a[0].equalsIgnoreCase("help")) choices = CommandHelp.categories(s);
        if(a.length == 3 && a[0].equalsIgnoreCase("play")) {
            var instance = instances.get(a[1]);
            if(instance != null)choices = instance.model.playableAnimations().keySet();
        }
        if(a.length==4 && a[0].equalsIgnoreCase("play"))choices=List.of("0.5","1","2");
        if (a.length >= 2 && a.length <= 3 && a[0].equalsIgnoreCase("menu")) {
            var menuChoices = new ArrayList<>(List.of("chest", "dialog"));
            if (a.length == 2 && s instanceof Player player && allowed(player, "play")) {
                instances.forEach((id, instance) -> {
                    if (instance.owner == null && instance.model.actionMenu() != null && instance.removeAt == Long.MAX_VALUE)
                        menuChoices.add(id);
                });
            }
            choices = menuChoices;
        }
        if(a.length==3&&a[0].equalsIgnoreCase("use")&&canUseOthers(s))choices=getServer().getOnlinePlayers().stream().filter(p->!(s instanceof Player viewer)||viewer.canSee(p)).map(Player::getName).toList();
        String prefix = a.length > 0 ? a[a.length - 1].toLowerCase(Locale.ROOT) : "";
        if(a.length>1&&!allowed(s,a[0].toLowerCase(Locale.ROOT)))return List.of();
        return choices.stream().filter(v -> v.toLowerCase(Locale.ROOT).startsWith(prefix)).filter(v->a.length!=1||allowed(s,v)).toList();
    }

    List<String> customBlockModelIds() {
        return models.values().stream().filter(model -> model.block() != null).map(Model::name).toList();
    }
}
