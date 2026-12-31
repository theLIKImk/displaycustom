package io.github.displaycustom;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Desired state survives unloaded chunks, missing model files and offline players. */
final class PersistentModels {
    record BlockPlacement(boolean collision, int breakTicks, double blastResistance, String components, String movementBase,
                          Boolean sulfurPhysics, Boolean nativeSupport) {
        BlockPlacement(boolean collision, int breakTicks, double blastResistance, String components, String movementBase, Boolean sulfurPhysics) {
            this(collision, breakTicks, blastResistance, components, movementBase, sulfurPhysics, null);
        }
        BlockPlacement(boolean collision, int breakTicks, double blastResistance, String components) {
            this(collision, breakTicks, blastResistance, components, null, null);
        }
        BlockPlacement(boolean collision, int breakTicks, double blastResistance, String components, String movementBase) {
            this(collision, breakTicks, blastResistance, components, movementBase, null);
        }
        boolean barrier() { return collision && movementBase == null; }
        boolean nativeShulker() { return collision && "shulker".equals(movementBase); }
        boolean legacyShulkerSupport() { return nativeShulker() && !Boolean.TRUE.equals(nativeSupport); }
        boolean hasSulfurPhysics() { return Boolean.TRUE.equals(sulfurPhysics); }
        boolean followsMob() { return nativeShulker() || hasSulfurPhysics(); }
    }
    record Placed(String id,String model,UUID world,double x,double y,double z,float yaw,float pitch,float headYaw,float headPitch,String animation,double speed,boolean playing,BlockPlacement block) {
        Placed(String id,String model,UUID world,double x,double y,double z,float yaw,float pitch,float headYaw,float headPitch,String animation,double speed,boolean playing) {
            this(id,model,world,x,y,z,yaw,pitch,headYaw,headPitch,animation,speed,playing,null);
        }
        Placed withNativeSupport() {
            if (!block.legacyShulkerSupport()) return this;
            var migrated = new BlockPlacement(block.collision(), block.breakTicks(), block.blastResistance(),
                block.components(), block.movementBase(), block.sulfurPhysics(), true);
            return new Placed(id,model,world,x,y,z,yaw,pitch,headYaw,headPitch,animation,speed,playing,migrated);
        }
    }
    record Debug(boolean playerStatus, boolean modelIdTag) {}
    record Data(int version,Map<String,Placed> placed,Map<UUID,String> players, Debug debug) {}
    final Map<String,Placed> placed=new LinkedHashMap<>();
    final Map<UUID,String> players=new LinkedHashMap<>();
    private Debug debug = new Debug(false, false);
    private final Path path;
    PersistentModels(Path path){this.path=path;}
    void load() throws IOException {
        if(!Files.exists(path))return;
        try(Reader r=Files.newBufferedReader(path,StandardCharsets.UTF_8)){
            Data data=new Gson().fromJson(r,Data.class);
            if(data==null||data.version()!=1||data.placed()==null||data.players()==null)throw new IOException(Messages.failure("error.persist.format"));
            for(var e:data.placed().entrySet()){
                var p=e.getValue();
                if(p==null||!e.getKey().matches("[a-f0-9]{8}")||!e.getKey().equals(p.id())||p.world()==null||p.model()==null||!p.model().matches("[a-z0-9_-]{1,48}")||!Double.isFinite(p.x())||!Double.isFinite(p.y())||!Double.isFinite(p.z())||!Float.isFinite(p.yaw())||!Float.isFinite(p.pitch())||!Float.isFinite(p.headYaw())||!Float.isFinite(p.headPitch())||!Double.isFinite(p.speed())||p.speed()<.05||p.speed()>20)throw new IOException(Messages.failure("error.persist.instance",e.getKey()));
                if (p.block() != null && (p.block().breakTicks() < 0 || p.block().breakTicks() > 12000
                    || !Double.isFinite(p.block().blastResistance()) || p.block().blastResistance() < 0
                    || p.block().components() != null && p.block().components().length() > 8192
                    || p.block().movementBase() != null && !Set.of("shulker","sulfur_cube").contains(p.block().movementBase())
                    || p.block().sulfurPhysics() != null && !"sulfur_cube".equals(p.block().movementBase())))
                    throw new IOException(Messages.failure("error.persist.instance", e.getKey()));
            }
            for(var e:data.players().entrySet())if(e.getKey()==null||e.getValue()==null||!e.getValue().matches("[a-z0-9_-]{1,48}"))throw new IOException(Messages.failure("error.persist.binding"));
            placed.putAll(data.placed());players.putAll(data.players());
            if (data.debug() != null) debug = data.debug();
        }catch(JsonParseException|IllegalArgumentException e){throw new IOException(Messages.failure("error.persist.read").initCause(e));}
    }
    void save() throws IOException {
        save(debug);
    }
    Debug debug() { return debug; }
    void saveDebug(Debug next) throws IOException {
        save(next);
        debug = next;
    }
    private void save(Debug next) throws IOException {
        Files.createDirectories(path.getParent());Path tmp=Files.createTempFile(path.getParent(),"models-", ".tmp");
        try {
            try(Writer w=Files.newBufferedWriter(tmp,StandardCharsets.UTF_8)){new GsonBuilder().setPrettyPrinting().create().toJson(new Data(1,placed,players,next),w);}
            try{Files.move(tmp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException e){Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(tmp);}
    }
}
