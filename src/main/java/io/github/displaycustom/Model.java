package io.github.displaycustom;

import com.google.gson.*;
import java.io.Reader;
import java.util.*;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Display Custom model JSON. */
public record Model(int version, String name, List<Part> parts, Map<String, Animation> animations, List<Group> groups, Playback playback, ModelInfo info, ModelActionMenu actionMenu, BlockDefinition block, List<EquipmentAppearance> equipmentAppearance, Map<String, AnimationVariants.Group> animationGroups) {
    public static final int MIN_VERSION = 1;
    public static final int MAX_VERSION = 15;
    public static final String SUPPORTED_VERSIONS = MIN_VERSION + "–" + MAX_VERSION;
    public Model(int version,String name,List<Part> parts,Map<String,Animation> animations,List<Group> groups,Playback playback,ModelInfo info,ModelActionMenu actionMenu,BlockDefinition block){this(version,name,parts,animations,groups,playback,info,actionMenu,block,null,null);}

    Map<String, Animation> playableAnimations() {
        if (animationGroups == null || animationGroups.isEmpty()) return animations == null ? Map.of() : animations;
        Map<String, Animation> playable = new LinkedHashMap<>(animations);
        animationGroups.forEach((id, group) -> playable.putIfAbsent(id, animations.get(group.animations().getFirst())));
        return playable;
    }
    public Model(int version,String name,List<Part> parts,Map<String,Animation> animations,List<Group> groups,Playback playback,ModelInfo info,ModelActionMenu actionMenu){this(version,name,parts,animations,groups,playback,info,actionMenu,null);}
    public Model(int version,String name,List<Part> parts,Map<String,Animation> animations,List<Group> groups,Playback playback,ModelInfo info){this(version,name,parts,animations,groups,playback,info,null);}
    public Model(int version,String name,List<Part> parts,Map<String,Animation> animations,List<Group> groups,Playback playback){this(version,name,parts,animations,groups,playback,null);}
    public Model(int version, String name, List<Part> parts) { this(version,name,parts,null,null,null); }
    public Model(int version,String name,List<Part> parts,Map<String,Animation> animations){this(version,name,parts,animations,null,null);}
    public record BlockDefinition(Boolean collision, Integer breakTicks, Double blastResistance, String itemMaterial,
                                  String itemModel, String interactAnimation, String movementBase, Boolean sulfurPhysics) {
        public BlockDefinition(Boolean collision, Integer breakTicks, Double blastResistance, String itemMaterial,
                               String itemModel, String interactAnimation) {
            this(collision, breakTicks, blastResistance, itemMaterial, itemModel, interactAnimation, null, null);
        }
        public BlockDefinition(Boolean collision, Integer breakTicks, Double blastResistance, String itemMaterial,
                               String itemModel, String interactAnimation, String movementBase) {
            this(collision, breakTicks, blastResistance, itemMaterial, itemModel, interactAnimation, movementBase, null);
        }
        public boolean hasSulfurPhysics() { return Boolean.TRUE.equals(sulfurPhysics); }
        public boolean collidable() { return collision == null || collision; }
        public int miningTicks() { return breakTicks == null ? 20 : breakTicks; }
        public double resistance() { return blastResistance == null ? 6 : blastResistance; }
        public String carrier() { return itemMaterial == null ? "PAPER" : itemMaterial; }
        public String icon() { return itemModel == null ? "display_custom:block_items/default" : itemModel; }

        void validate(Map<String, Animation> clips) {
            if (miningTicks() < 0 || miningTicks() > 12000 || !Double.isFinite(resistance()) || resistance() < 0
                || !carrier().matches("[A-Z0-9_]+") || !icon().matches("display_custom:[a-z0-9_-]+(?:/[a-z0-9_-]+)*")
                || interactAnimation != null && (clips == null || !clips.containsKey(interactAnimation))
                || movementBase != null && !Set.of("shulker","sulfur_cube").contains(movementBase)
                || sulfurPhysics != null && !"sulfur_cube".equals(movementBase)) {
                throw Messages.failure("error.block.definition");
            }
        }
    }
    public record Group(String id,float[] position,float[] rotation,float[] scale,String group,String kind,float[] pivot,Float length,List<String> tags,Physics physics,Look look,Collider collider) {
        public Group(String id,float[] p,float[] r,float[] s,String group,String kind,float[] pivot,Float length,List<String> tags,Physics physics,Look look){this(id,p,r,s,group,kind,pivot,length,tags,physics,look,null);}
        public Group(String id,float[] p,float[] r,float[] s,String group,String kind,float[] pivot,Float length,List<String> tags,Physics physics){this(id,p,r,s,group,kind,pivot,length,tags,physics,null);}
        public Group(String id,float[] p,float[] r,float[] s,String group,String kind,float[] pivot,Float length,List<String> tags){this(id,p,r,s,group,kind,pivot,length,tags,null);}
        public Group(String id,float[] p,float[] r,float[] s,String group,String kind,float[] pivot,Float length){this(id,p,r,s,group,kind,pivot,length,null);}
        public Group(String id,float[] p,float[] r,float[] s){this(id,p,r,s,null,null,null,null);}
    }
    public record Look(float yawScale, float pitchScale, float maxYaw, float maxUp, float maxDown, float lift) {
        private boolean valid() {
            return yawScale >= 0 && yawScale <= 1 && pitchScale >= 0 && pitchScale <= 1
                && maxYaw >= 0 && maxYaw <= 180 && maxUp >= 0 && maxUp <= 90
                && maxDown >= 0 && maxDown <= 90 && lift >= 0 && lift <= 4;
        }

        private void apply(Matrix4f local, float headYaw, float headPitch, float animatedPitch) {
            float yaw = Math.clamp(-headYaw * yawScale, -maxYaw, maxYaw);
            float up = Math.clamp(maxUp + animatedPitch, 0, maxUp);
            float down = Math.clamp(maxDown - animatedPitch, 0, maxDown);
            float pitch = (float) Math.toRadians(Math.clamp(headPitch * pitchScale, -up, down));
            if (lift != 0) local.translate(0, lift * Math.abs((float) Math.sin(pitch)), 0);
            local.rotateY((float) Math.toRadians(yaw)).rotateX(pitch);
        }
    }
    public record Collider(float[] center, float[] size) {}
    public record Contact(List<String> targets, List<float[]> points, float margin, float turnResponse) {}
    public record Physics(float frequency, float damping, float response, float maxAngle, Contact contact, float fallResponse, float gravity, float frontDrape) {
        public Physics(float frequency, float damping, float response, float maxAngle, Contact contact, float fallResponse) {
            this(frequency, damping, response, maxAngle, contact, fallResponse, 0, 0);
        }
        public Physics(float frequency, float damping, float response, float maxAngle) {
            this(frequency, damping, response, maxAngle, null);
        }
        public Physics(float frequency, float damping, float response, float maxAngle, Contact contact) {
            this(frequency, damping, response, maxAngle, contact, 0);
        }
        private boolean valid() {
            return frequency >= .5f && frequency <= 6 && damping >= .2f && damping <= 2
                && response >= .1f && response <= 45 && maxAngle >= 1 && maxAngle <= 45
                && fallResponse >= 0 && fallResponse <= 45 && gravity >= 0 && gravity <= 1 && frontDrape >= 0 && frontDrape <= 1;
        }
    }
    public record Playback(List<String> animations) {}
    public record SoundEvent(float time,String sound,float volume,float pitch) {}
    public record Trigger(String animation,SoundEvent event,double at) {}
    public record Part(String id, String material, float[] position, float[] rotation,
                       float[] scale, float[] swing, float phase, String itemModel,
                       String type, String itemMaterial, String text, String group, TextStyle textStyle,List<String> tags,String heldItem,Boolean emissive) {
        public Part(String id,String material,float[] p,float[] r,float[] s,float[] swing,float phase,String itemModel,String type,String itemMaterial,String text,String group,TextStyle textStyle,List<String> tags,String heldItem){this(id,material,p,r,s,swing,phase,itemModel,type,itemMaterial,text,group,textStyle,tags,heldItem,null);}
        public Part(String id,String material,float[] p,float[] r,float[] s,float[] swing,float phase,String itemModel,String type,String itemMaterial,String text,String group,TextStyle textStyle,List<String> tags){this(id,material,p,r,s,swing,phase,itemModel,type,itemMaterial,text,group,textStyle,tags,null);}
        public Part(String id,String material,float[] p,float[] r,float[] s,float[] swing,float phase,String itemModel,String type,String itemMaterial,String text,String group,TextStyle textStyle){this(id,material,p,r,s,swing,phase,itemModel,type,itemMaterial,text,group,textStyle,null);}
        public Part {
            if(swing == null) swing=new float[]{0,0,0};
            if(material == null)material="IRON_BLOCK";
        }
        public Part(String id,String material,float[] position,float[] rotation,float[] scale,float[] swing,float phase) {
            this(id,material,position,rotation,scale,swing,phase,null,null,null,null,null,null);
        }
        public Part(String id,String material,float[] position,float[] rotation,float[] scale,float[] swing,float phase,String itemModel) {
            this(id,material,position,rotation,scale,swing,phase,itemModel,null,null,null,null,null);
        }
        public Part(String id,String material,float[] position,float[] rotation,float[] scale,float[] swing,float phase,String itemModel,String type,String itemMaterial,String text){this(id,material,position,rotation,scale,swing,phase,itemModel,type,itemMaterial,text,null,null);}
        public Part(String id,String material,float[] position,float[] rotation,float[] scale,float[] swing,float phase,String itemModel,String type,String itemMaterial,String text,String group){this(id,material,position,rotation,scale,swing,phase,itemModel,type,itemMaterial,text,group,null);}
        public TextStyle appearance(){return textStyle==null?TextStyle.DEFAULT:textStyle;}
        public String entityType(){return type==null ? itemModel==null ? "block" : "item" : type;}
        public String carrier(){return itemMaterial==null ? "PAPER" : itemMaterial;}
        public boolean isEmissive(){return Boolean.TRUE.equals(emissive);}
    }
    public record Keyframe(float time,float[] position,float[] rotation,float[] scale,String text,TextStyle textStyle,Boolean visible,String interpolation) {
        public Keyframe(float t,float[] p,float[] r,float[] s,String text,TextStyle style){this(t,p,r,s,text,style,null,null);}
        public Keyframe(float t,float[] p,float[] r,float[] s){this(t,p,r,s,null,null,null,null);}
    }
    public record TextValue(String text,TextStyle style) {}
    public record ItemUse(String state,List<String> items,String timing) {
        public ItemUse(String state,List<String> items){this(state,items,null);}
    }
    public record Animation(float duration,boolean loop,Map<String,List<Keyframe>> tracks,List<SoundEvent> sounds,String interpolation,List<String> tags,ItemUse itemUse,Boolean parallel) {
        public Animation(float d,boolean l,Map<String,List<Keyframe>> t,List<SoundEvent> s,String interpolation,List<String> tags,ItemUse itemUse){this(d,l,t,s,interpolation,tags,itemUse,null);}
        public Animation(float d,boolean l,Map<String,List<Keyframe>> t,List<SoundEvent> s,String interpolation,List<String> tags){this(d,l,t,s,interpolation,tags,null);}
        public Animation(float d,boolean l,Map<String,List<Keyframe>> t,List<SoundEvent> s,String interpolation){this(d,l,t,s,interpolation,null);}
        public Animation(float d,boolean l,Map<String,List<Keyframe>> t,List<SoundEvent> s){this(d,l,t,s,null);}
        public Animation(float duration,boolean loop,Map<String,List<Keyframe>> tracks){this(duration,loop,tracks,null);}
        public boolean isHurt(){return tags!=null&&tags.contains("hurt");}
        public boolean runsInParallel(){return parallel!=null?parallel:itemUse!=null||isHurt();}
    }

    public static Model read(Reader reader) {
        JsonElement element=JsonParser.parseReader(reader);
        if(!element.isJsonObject())throw Messages.failure("error.model.object");
        JsonObject root=element.getAsJsonObject();
        validateBlockJson(root.get("block"));
        ModelInfo.validateJson(root.get("info"));
        for(String field:List.of("parts","groups"))if(root.has(field)&&root.get(field).isJsonArray())for(var node:root.getAsJsonArray(field))if(node.isJsonObject())ModelInfo.validateTagsJson(node.getAsJsonObject().get("tags"));
        if (root.has("groups") && root.get("groups").isJsonArray()) {
            for (var entry : root.getAsJsonArray("groups")) {
                if (entry.isJsonObject()) {
                    var group = entry.getAsJsonObject();
                    validateNumericGroupJson(group.get("physics"), "error.model.physics", "frequency", "damping", "response", "maxAngle");
                    validateNumericGroupJson(group.get("look"), "error.model.look", "yawScale", "pitchScale", "maxYaw", "maxUp", "maxDown", "lift");
                    validateCollisionJson(group);
                }
            }
        }
        if(root.has("animations")&&root.get("animations").isJsonObject())for(var clip:root.getAsJsonObject("animations").entrySet())if(clip.getValue().isJsonObject())ModelInfo.validateTagsJson(clip.getValue().getAsJsonObject().get("tags"));
        // Migrate 0.2 colors in memory; never rewrite the user's source file.
        if(root.has("parts") && root.get("parts").isJsonArray()) for(JsonElement entry:root.getAsJsonArray("parts")) {
            if(entry.isJsonObject()) {
                var p=entry.getAsJsonObject();
                for(String field:List.of("type","itemMaterial","text"))if(p.has(field) && !p.get(field).isJsonNull() && (!p.get(field).isJsonPrimitive() || !p.get(field).getAsJsonPrimitive().isString()))throw Messages.failure("error.model.string", field);
                TextStyle.validateJson(p.get("textStyle"));
                var emissive = p.get("emissive");
                if (emissive != null && !emissive.isJsonNull()
                    && (!emissive.isJsonPrimitive() || !emissive.getAsJsonPrimitive().isBoolean()))
                    throw Messages.failure("error.model.emissive-value");
                if(p.has("color") && !p.get("color").isJsonNull())p.addProperty("itemModel",Palette.key(p.get("color").getAsString()));
                p.remove("color");
            }
        }
        if(root.has("animations") && root.get("animations").isJsonObject())for(var clip:root.getAsJsonObject("animations").entrySet()) {
            if(clip.getValue().isJsonObject() && clip.getValue().getAsJsonObject().has("sounds") && clip.getValue().getAsJsonObject().get("sounds").isJsonArray())
                for(var event:clip.getValue().getAsJsonObject().getAsJsonArray("sounds"))if(event.isJsonObject()) {
                    var sound=event.getAsJsonObject();
                    if(!sound.has("time") || !sound.get("time").isJsonPrimitive() || !sound.getAsJsonPrimitive("time").isNumber())throw Messages.failure("error.model.sound-time");
                    if(!sound.has("sound") || !sound.get("sound").isJsonPrimitive() || !sound.getAsJsonPrimitive("sound").isString())throw Messages.failure("error.model.sound-key");
                    for(String field:List.of("volume","pitch"))if(sound.has(field) && (!sound.get(field).isJsonPrimitive() || !sound.getAsJsonPrimitive(field).isNumber()))throw Messages.failure("error.model.sound-values");
                    if(!sound.has("volume"))sound.addProperty("volume",1);
                    if(!sound.has("pitch"))sound.addProperty("pitch",1);
                }
        }
        if(root.has("animations")&&root.get("animations").isJsonObject())for(var entry:root.getAsJsonObject("animations").entrySet())if(entry.getValue().isJsonObject()){
            var clipObject=entry.getValue().getAsJsonObject();validateInterpolationJson(clipObject.get("interpolation"));
            var parallel=clipObject.get("parallel");
            if(parallel!=null&&!parallel.isJsonNull()&&(!parallel.isJsonPrimitive()||!parallel.getAsJsonPrimitive().isBoolean()))throw Messages.failure("error.model.parallel-boolean");
            var tracks=clipObject.get("tracks");
            if(tracks!=null&&tracks.isJsonObject())for(var track:tracks.getAsJsonObject().entrySet())if(track.getValue().isJsonArray())for(var f:track.getValue().getAsJsonArray())if(f.isJsonObject()){
                var frame=f.getAsJsonObject();validateInterpolationJson(frame.get("interpolation"));if(frame.has("visible")&&!frame.get("visible").isJsonNull()&&(!frame.get("visible").isJsonPrimitive()||!frame.getAsJsonPrimitive("visible").isBoolean()))throw Messages.failure("error.model.visible-boolean");TextStyle.validateJson(frame.get("textStyle"));
                if(frame.has("text")&&!frame.get("text").isJsonNull()&&(!frame.get("text").isJsonPrimitive()||!frame.getAsJsonPrimitive("text").isString()))throw Messages.failure("error.model.frame-text-type");
            }
        }
        return new Gson().fromJson(root,Model.class).validate();
    }

    private static void validateBlockJson(JsonElement value) {
        if (value == null || value.isJsonNull()) return;
        if (!value.isJsonObject()) throw Messages.failure("error.block.definition");
        var fields = value.getAsJsonObject();
        for (String key : List.of("collision", "breakTicks", "blastResistance", "itemMaterial", "itemModel", "interactAnimation", "movementBase", "sulfurPhysics")) {
            var field = fields.get(key);
            if (field == null || field.isJsonNull()) continue;
            if (!field.isJsonPrimitive()) throw Messages.failure("error.block.definition");
            var primitive = field.getAsJsonPrimitive();
            boolean valid = switch (key) {
                case "collision", "sulfurPhysics" -> primitive.isBoolean();
                case "breakTicks", "blastResistance" -> primitive.isNumber();
                default -> primitive.isString();
            };
            if (!valid) throw Messages.failure("error.block.definition");
        }
    }
    private static void validateNumericGroupJson(JsonElement value, String errorKey, String... names) {
        if (value == null || value.isJsonNull()) return;
        if (!value.isJsonObject()) throw Messages.failure(errorKey);
        var fields = value.getAsJsonObject();
        for (String name : names) {
            var field = fields.get(name);
            if (field == null || !field.isJsonPrimitive() || !field.getAsJsonPrimitive().isNumber())
                throw Messages.failure(errorKey);
        }
    }

    private static void validateCollisionJson(JsonObject group) {
        var collider = group.get("collider");
        if (collider != null && !collider.isJsonNull()) {
            if (!collider.isJsonObject()) throw Messages.failure("error.model.collider");
            validateVectorJson(collider.getAsJsonObject().get("center"), "error.model.collider");
            validateVectorJson(collider.getAsJsonObject().get("size"), "error.model.collider");
        }
        var physics = group.get("physics");
        if (physics == null || physics.isJsonNull()) return;
        var fallResponse = physics.getAsJsonObject().get("fallResponse");
        if (fallResponse != null && (!fallResponse.isJsonPrimitive() || !fallResponse.getAsJsonPrimitive().isNumber()))
            throw Messages.failure("error.model.physics");
        var drape = physics.getAsJsonObject().get("frontDrape");
        if (drape != null && (!drape.isJsonPrimitive() || !drape.getAsJsonPrimitive().isNumber()))
            throw Messages.failure("error.model.physics");
        var gravity = physics.getAsJsonObject().get("gravity");
        if (gravity != null && (!gravity.isJsonPrimitive() || !gravity.getAsJsonPrimitive().isNumber()))
            throw Messages.failure("error.model.physics");
        var contact = physics.getAsJsonObject().get("contact");
        if (contact == null || contact.isJsonNull()) return;
        String error = "error.model.contact";
        validateNumericGroupJson(contact, error, "margin", "turnResponse");
        var targets = contact.getAsJsonObject().get("targets");
        var points = contact.getAsJsonObject().get("points");
        if (targets == null || !targets.isJsonArray() || points == null || !points.isJsonArray()) throw Messages.failure(error);
        for (var target : targets.getAsJsonArray())
            if (!target.isJsonPrimitive() || !target.getAsJsonPrimitive().isString()) throw Messages.failure(error);
        for (var point : points.getAsJsonArray()) validateVectorJson(point, error);
    }

    private static void validateVectorJson(JsonElement value, String error) {
        if (value == null || !value.isJsonArray() || value.getAsJsonArray().size() != 3) throw Messages.failure(error);
        for (var entry : value.getAsJsonArray())
            if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isNumber()) throw Messages.failure(error);
    }
    public Model validate() {
        if(version<MIN_VERSION || version>MAX_VERSION)
            throw Messages.failure("error.model.version", version, SUPPORTED_VERSIONS);
        if (block != null) {
            if (version < 13) throw Messages.failure("error.block.version");
            if (block.movementBase != null && version < 15) throw Messages.failure("error.block.definition");
        }
        if(info!=null){if(version<7)throw Messages.failure("error.model.info-version");info.validate();}
        if(version<3 && (groups!=null || playback!=null || parts!=null&&parts.stream().anyMatch(p->p!=null&&p.group!=null) || animations!=null&&animations.values().stream().anyMatch(a->a!=null&&a.sounds!=null)))throw Messages.failure("error.model.group-version");
        if(name==null || !name.matches("[a-z0-9_-]{1,48}"))throw Messages.failure("error.model.name");
        if(parts==null || parts.isEmpty())throw Messages.failure("error.model.parts-empty");
        Set<String> ids=new HashSet<>();
        Set<String> heldHands=new HashSet<>();
        for(Part p:parts) {
            if(p!=null)ModelInfo.validateNodeTags(p.tags,version);
            if(p==null || p.id==null || !p.id.matches("[a-zA-Z0-9_-]{1,48}") || Set.of("__proto__","prototype","constructor").contains(p.id) || !ids.add(p.id))throw Messages.failure("error.model.part-id");
            if(version==1 && (p.type!=null || p.itemMaterial!=null || p.text!=null))throw Messages.failure("error.model.part-version");
            if (p.isEmissive() && version < 11) throw Messages.failure("error.model.emissive-version");
            if(p.textStyle!=null && (version<4 || !p.entityType().equals("text")))throw Messages.failure("error.model.text-style-version");
            if(p.material==null || !p.material.matches("[A-Z_]+"))throw Messages.failure("error.model.material");
            if(!Set.of("block","item","text").contains(p.entityType()))throw Messages.failure("error.model.type");
            if(p.heldItem!=null&&(version<8||!p.entityType().equals("item")||p.itemModel!=null||
                !Set.of("left","right").contains(p.heldItem)||!heldHands.add(p.heldItem)))
                throw Messages.failure("error.model.held-item");
            if(p.itemModel!=null && !p.entityType().equals("item"))throw Messages.failure("error.model.item-model-type");
            if(p.itemMaterial!=null && (!p.entityType().equals("item") || !p.itemMaterial.matches("[A-Z0-9_]+")))throw Messages.failure("error.model.item-material");
            if(p.entityType().equals("text")) {
                if(p.text==null || p.text.length()>1024 || p.text.split("\\n",-1).length>16)throw Messages.failure("error.model.text-size");
            } else if(p.text!=null)throw Messages.failure("error.model.text-type");
            if(p.itemModel!=null && !p.itemModel.matches("[a-z0-9_-]+:[a-z0-9_-]+(?:/[a-z0-9_-]+)*"))throw Messages.failure("error.model.item-model-key");
            if(p.itemModel!=null && !Palette.validReference(p.itemModel))throw Messages.failure("error.model.palette-key", p.itemModel);
            validateTRS(p.position,p.rotation,p.scale);
            vector(p.swing,-180,180,"swing");
            if(!Float.isFinite(p.phase) || Math.abs(p.phase)>360)throw Messages.failure("error.model.phase");
        }
        Map<String, Group> nodes = new HashMap<>();
        if(groups!=null) {
            for(Group g:groups){
                if(g!=null)ModelInfo.validateNodeTags(g.tags,version);
                if(g==null || g.id==null || !g.id.matches("[a-zA-Z0-9_-]{1,48}") || Set.of("__proto__","prototype","constructor").contains(g.id) || !ids.add(g.id))throw Messages.failure("error.model.group-id");
                if(version<5 && (g.group!=null||g.kind!=null||g.pivot!=null||g.length!=null))throw Messages.failure("error.model.bone-version");
                if(g.kind!=null&&!Set.of("group","bone").contains(g.kind))throw Messages.failure("error.model.node-type");
                if(g.pivot!=null)vector(g.pivot,block==null?-32:-Float.MAX_VALUE,block==null?32:Float.MAX_VALUE,"pivot");
                if(g.length!=null&&(!Float.isFinite(g.length)||g.length<.01||g.length>32))throw Messages.failure("error.model.bone-length");
                if(g.physics!=null && (version<10 || !g.physics.valid()))throw Messages.failure("error.model.physics");
                if(g.look!=null && (version<15 || !g.look.valid()))throw Messages.failure("error.model.look");
                if (g.collider != null) {
                    if (version < 15) throw Messages.failure("error.model.collider");
                    vector(g.collider.center, -32, 32, "collider.center");
                    vector(g.collider.size, .01f, 32, "collider.size");
                }
                if (g.physics != null && g.physics.contact != null && version < 15) throw Messages.failure("error.model.contact");
                nodes.put(g.id, g);validateTRS(g.position,g.rotation,g.scale);
            }
        }
        var checkedGroups = new HashSet<String>();
        var chain = new HashSet<String>();
        for (String id : nodes.keySet()) {
            for (String current = id; current != null && !checkedGroups.contains(current);) {
                if (!chain.add(current)) throw Messages.failure("error.model.cycle");
                Group group = nodes.get(current);
                if (group == null) throw Messages.failure("error.model.parent");
                current = group.group;
            }
            checkedGroups.addAll(chain);
            chain.clear();
        }
        if (groups != null && groups.stream().anyMatch(g -> g.collider != null || g.physics != null && g.physics.contact != null)) validateBoneCollision(nodes);
        for(Part p:parts)if(p.group!=null&&!nodes.containsKey(p.group))throw Messages.failure("error.model.part-group");
        if(playback!=null){
            if(playback.animations==null || new HashSet<>(playback.animations).size()!=playback.animations.size())throw Messages.failure("error.model.playlist");
            for(String n:playback.animations)if(animations==null||!animations.containsKey(n))throw Messages.failure("error.model.playlist-clip");
        }
        if(animations!=null) {
            Set<String> itemRules=new HashSet<>();
            if(animations.isEmpty())throw Messages.failure("error.model.clips-empty");
            for(var e:animations.entrySet()) {
                if(!e.getKey().matches("[a-z][a-z0-9_-]{0,47}") || Set.of("constructor","prototype","__proto__").contains(e.getKey()))throw Messages.failure("error.model.clip-id");
                Animation a=e.getValue();
                if(a!=null)ModelInfo.validateTags(a.tags,ModelInfo.STATES,ModelInfo.STATES.size(),version);
                if(a==null || !Float.isFinite(a.duration) || a.duration<.1f || a.duration>120 || a.tracks==null)throw Messages.failure("error.model.clip-shape");
                if(a.parallel!=null&&version<9)throw Messages.failure("error.model.parallel-version");
                if(a.isHurt()&&(version<9||a.loop||!a.runsInParallel()||a.tags.size()!=1||a.itemUse!=null))
                    throw Messages.failure("error.model.hurt");
                if(a.itemUse!=null){
                    var rule=a.itemUse;
                    if(version<8||rule.state==null||!Set.of("hold","charge","use").contains(rule.state)||
                        rule.items==null||rule.items.isEmpty())throw Messages.failure("error.model.item-rule");
                    if(rule.timing!=null&&(version<9||!"charge".equals(rule.state)||!"kinetic".equals(rule.timing)||a.loop))
                        throw Messages.failure("error.model.kinetic");
                    for(String selector:rule.items)if(!ItemAction.validSelector(selector)||!itemRules.add(rule.state+":"+selector))
                        throw Messages.failure("error.model.selector", selector);
                }
                if(a.sounds!=null){
                    for(SoundEvent event:a.sounds)if(event==null || !Float.isFinite(event.time) || event.time<0 || event.time>a.duration || event.sound==null || !event.sound.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || !Float.isFinite(event.volume) || event.volume<0 || event.volume>4 || !Float.isFinite(event.pitch) || event.pitch<.5 || event.pitch>2)throw Messages.failure("error.model.sound");
                }
                if(a.interpolation!=null&&(version<6||!List.of("linear","step").contains(a.interpolation)))throw Messages.failure("error.model.interpolation-version");
                for(var track:a.tracks.entrySet()) {
                    if(!ids.contains(track.getKey()))throw Messages.failure("error.model.track-target", track.getKey());
                    List<Keyframe> frames=track.getValue();
                    if(frames==null || frames.isEmpty())throw Messages.failure("error.model.track-empty");
                    float previous=-1;
                    for(Keyframe f:frames) {
                        if(f==null || !Float.isFinite(f.time) || f.time<0 || f.time>a.duration || f.time<=previous)throw Messages.failure("error.model.frame-time");
                        if((f.visible!=null||f.interpolation!=null)&&version<6)throw Messages.failure("error.model.frame-version");
                        if(f.interpolation!=null&&!List.of("linear","step").contains(f.interpolation))throw Messages.failure("error.model.frame-interpolation");
                        previous=f.time;validateTRS(f.position,f.rotation,f.scale);
                        if(f.text!=null||f.textStyle!=null){
                            Part target=parts.stream().filter(p->p.id.equals(track.getKey())).findFirst().orElse(null);
                            if(version<5||target==null||!target.entityType().equals("text"))throw Messages.failure("error.model.frame-text-version");
                            if(f.text!=null&&(f.text.length()>1024||f.text.split("\\n",-1).length>16))throw Messages.failure("error.model.frame-text");
                        }
                    }
                }
            }
        }
        if (version < 14 && (equipmentAppearance != null || animationGroups != null))
            throw Messages.failure("error.model.appearance-version");
        if (equipmentAppearance != null) {
            if (equipmentAppearance.stream().anyMatch(Objects::isNull))
                throw Messages.failure("error.model.equipment-appearance");
            for (var rule : equipmentAppearance) rule.validate(ids, heldHands);
        }
        if (animationGroups != null) AnimationVariants.validate(animationGroups, animations);
        if (block != null) block.validate(playableAnimations());
        if (actionMenu != null) {
            if (version < 12) throw Messages.failure("error.menu.version");
            actionMenu.validate(ids, playableAnimations());
        }
        return this;
    }
    private static void validateInterpolationJson(JsonElement v){
        if(v!=null&&!v.isJsonNull()&&(!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isString()||!List.of("linear","step").contains(v.getAsString())))throw Messages.failure("error.model.interpolation");
    }
    public record MotionState(boolean visible,boolean step,String stepSegments) {
        public boolean snapFrom(MotionState previous){return previous==null?step:visible!=previous.visible||!stepSegments.equals(previous.stepSegments);}
    }
    private static final MotionState DEFAULT_MOTION = new MotionState(true,false,"");
    public static MotionState frameState(String id,Animation clip,double seconds,boolean wrap){
        if(clip==null)return DEFAULT_MOTION;
        var frames=clip.tracks.get(id);
        if(frames==null)return DEFAULT_MOTION;
        double time=clip.loop&&wrap?((seconds%clip.duration)+clip.duration)%clip.duration:Math.max(0,Math.min(clip.duration,seconds));
        boolean visible=true;String interpolation=clip.interpolation;int index=-1;
        for(var f:frames){if(f.time>time+1e-7)break;index++;if(f.visible!=null)visible=f.visible;interpolation=f.interpolation==null?clip.interpolation:f.interpolation;}
        boolean step="step".equals(interpolation);return !visible||step?new MotionState(visible,step,step?id+":"+index+";":""):DEFAULT_MOTION;
    }
    public MotionState motion(Part part,Animation clip,double seconds,boolean wrap){
        return motion(part,clip,seconds,wrap,null,0);
    }
    record Layer(Animation clip,double seconds) {
        static Layer of(Animation clip,double seconds){return clip==null?null:new Layer(clip,seconds);}
        boolean appliesTo(String id){return !clip.runsInParallel()||clip.tracks.containsKey(id);}

        @Override public boolean equals(Object other) {
            return other instanceof Layer layer && clip == layer.clip && Double.compare(seconds, layer.seconds) == 0;
        }

        @Override public int hashCode() {
            return 31 * System.identityHashCode(clip) + Double.hashCode(seconds);
        }
    }
    private static Layer overlay(String id,Layer action,Layer reaction){
        if(reaction!=null&&reaction.appliesTo(id))return reaction;
        return action!=null&&action.appliesTo(id)?action:null;
    }
    MotionState motion(Part part,Animation clip,double seconds,boolean wrap,Animation action,double actionTime){
        return motion(part,clip,seconds,wrap,Layer.of(action,actionTime),null);
    }
    MotionState motion(Part part,Animation clip,double seconds,boolean wrap,Layer action,Layer reaction){
        var state=layeredState(part.id,clip,seconds,wrap,action,reaction);boolean visible=state.visible&&!ModelInfo.hidden(part.tags),step=state.step;String segments=state.stepSegments,parent=part.group;
        while(parent!=null){var id=parent;var g=groups.stream().filter(n->n.id.equals(id)).findFirst().orElseThrow();state=layeredState(g.id,clip,seconds,wrap,action,reaction);visible&=state.visible&&!ModelInfo.hidden(g.tags);step|=state.step;segments+=state.stepSegments;parent=g.group;}
        return new MotionState(visible,step,segments);
    }
    private static MotionState layeredState(String id,Animation clip,double seconds,boolean wrap,Layer action,Layer reaction){
        var layer=overlay(id,action,reaction);
        return layer!=null?frameState(id,layer.clip,layer.seconds,true):frameState(id,clip,seconds,wrap);
    }
    TextValue layeredText(Part part,Animation clip,double seconds,Layer action,Layer reaction){
        var layer=overlay(part.id,action,reaction);
        return layer!=null?sampleText(part,layer.clip,layer.seconds,true):sampleText(part,clip,seconds,true);
    }
    private void validateTRS(float[] p,float[] r,float[] s) {
        float positionLimit = block == null ? 32 : Float.MAX_VALUE;
        vector(p,-positionLimit,positionLimit,"position");
        vector(r,-360,360,"rotation");
        vector(s,.01f,block==null?16:Float.MAX_VALUE,"scale");
    }
    private static void vector(float[] v,float min,float max,String field) {
        if(v==null || v.length!=3)throw Messages.failure("error.model.vector", field);
        for(float n:v)if(!Float.isFinite(n) || n<min || n>max)throw Messages.failure("error.model.range", field);
    }
    private static float[] lerp(float[] a,float[] b,float t) {
        return new float[]{a[0]+(b[0]-a[0])*t,a[1]+(b[1]-a[1])*t,a[2]+(b[2]-a[2])*t};
    }
    public static Keyframe sample(Part p,Animation a,double seconds,boolean wrap) {
        return sample(a.tracks.get(p.id),a,seconds,wrap,new Keyframe(0,p.position,p.rotation,p.scale));
    }
    private static Keyframe sample(List<Keyframe> frames,Animation a,double seconds,boolean wrap,Keyframe fallback) {
        if(frames==null || frames.isEmpty())return fallback;
        double time=a.loop && wrap ? ((seconds%a.duration)+a.duration)%a.duration : Math.max(0,Math.min(a.duration,seconds));
        if(time<=frames.getFirst().time)return frames.getFirst();
        if(time>=frames.getLast().time)return frames.getLast();
        for(int i=1;i<frames.size();i++) {
            Keyframe right=frames.get(i),left=frames.get(i-1);
            if(right.time>time) {
                if("step".equals(left.interpolation==null?a.interpolation:left.interpolation))return left;
                float t=(float)((time-left.time)/(right.time-left.time));
                return new Keyframe((float)time,lerp(left.position,right.position,t),lerp(left.rotation,right.rotation,t),lerp(left.scale,right.scale,t));
            }
        }
        return frames.getLast();
    }
    public static Matrix4f matrix(Part p,Animation clip,double seconds,boolean wrap) {
        var value=sample(p,clip,seconds,wrap);
        return matrix(p,value.position,value.rotation,value.scale);
    }
    public static Matrix4f matrix(Part p,double seconds,boolean animated) {
        double wave=animated?Math.sin(seconds*Math.PI*2*.8+Math.toRadians(p.phase)):0;
        float[] pos=p.position.clone(),rotation=p.rotation.clone();
        if(animated)pos[1]+=(float)Math.sin(seconds*Math.PI*2*.8)*.03f;
        for(int i=0;i<3;i++)rotation[i]+=(float)wave*p.swing[i];
        return matrix(p,pos,rotation,p.scale);
    }
    public List<String> defaultAnimations(){
        if(playback!=null && !playback.animations.isEmpty())return playback.animations;
        return animations==null||animations.isEmpty()?List.of():List.of(animations.keySet().iterator().next());
    }
    private static Keyframe layered(String id,float[] pos,float[] rotation,float[] scale,Map<String,Animation> clips,List<String> names,double seconds,boolean wrap,Layer action,Layer reaction){
        Keyframe value=new Keyframe(0,pos,rotation,scale);
        var layer=overlay(id,action,reaction);
        if(layer!=null)return sample(layer.clip.tracks.get(id),layer.clip,layer.seconds,true,value);
        for(String name:names){Animation clip=clips.get(name);if(clip.tracks.containsKey(id))value=sample(clip.tracks.get(id),clip,seconds,wrap,value);}
        return value;
    }
    private void validateBoneCollision(Map<String, Group> nodes) {
        for (Group group : groups) {
            if (group.collider != null) {
                for (Group ancestor = group; ancestor != null; ancestor = nodes.get(ancestor.group))
                    if (ancestor.physics != null) throw Messages.failure("error.model.collider");
            }
            Contact contact = group.physics == null ? null : group.physics.contact;
            if (contact == null) continue;
            if (!(contact.margin >= 0 && contact.margin <= 1 && contact.turnResponse >= 0 && contact.turnResponse <= 45)
                || contact.targets == null || contact.targets.isEmpty()
                || new HashSet<>(contact.targets).size() != contact.targets.size()
                || contact.points == null || contact.points.isEmpty())
                throw Messages.failure("error.model.contact");
            for (String target : contact.targets) {
                Group node = nodes.get(target);
                if (node == null || node.collider == null) throw Messages.failure("error.model.contact");
            }
            for (float[] point : contact.points) vector(point, -32, 32, "physics.contact.points");
        }
    }

    public Matrix4f matrix(Part p,List<String> names,double seconds,boolean wrap){
        return matrix(p,names,seconds,wrap,0,0);
    }
    public Matrix4f matrix(Part p,List<String> names,double seconds,boolean wrap,float headYaw,float headPitch){
        return matrix(p,names,seconds,wrap,headYaw,headPitch,null,0);
    }
    Matrix4f matrix(Part p,List<String> names,double seconds,boolean wrap,float headYaw,float headPitch,Animation action,double actionTime){
        return matrix(p,names,seconds,wrap,headYaw,headPitch,Layer.of(action,actionTime),null);
    }
    Matrix4f matrix(Part p,List<String> names,double seconds,boolean wrap,float headYaw,float headPitch,Layer action,Layer reaction){
        if (hasBoneContact()) {
            var sampler = new PoseSampler(this);
            return sampler.new Frame(sampler.input(names, seconds, headYaw, headPitch, action, reaction),
                null, null, wrap).part(p, sampler.groupIndexes.getOrDefault(p.group, -1), headRoot(p.tags, p.group)).matrix;
        }
        var value=layered(p.id,p.position,p.rotation,p.scale,animations==null?Map.of():animations,names,seconds,wrap,action,reaction);
        Matrix4f local=matrix(p,value.position,value.rotation,value.scale);
        if(headRoot(p.tags,p.group))local=new Matrix4f().translation(value.position[0],value.position[1],value.position[2]).rotateY((float)Math.toRadians(-headYaw)).rotateX((float)Math.toRadians(headPitch)).translate(-value.position[0],-value.position[1],-value.position[2]).mul(local);
        if (p.group != null) return groupMatrix(p.group, names, seconds, wrap, headYaw, headPitch, action, reaction).mul(local);
        return local;
    }
    private boolean hasBoneContact() {
        return groups != null && groups.stream().anyMatch(g -> g.physics != null && g.physics.contact != null);
    }
    private boolean headRoot(List<String> tags,String parent){
        if(tags==null||!tags.contains("head"))return false;
        while(parent!=null){String id=parent;var g=groups.stream().filter(n->n.id.equals(id)).findFirst().orElseThrow();if(g.look!=null||g.tags!=null&&g.tags.contains("head"))return false;parent=g.group;}
        return true;
    }
    boolean affectedBy(Part part,Animation action){
        if(action==null)return false;
        if(!action.runsInParallel())return true;
        if(action.tracks.containsKey(part.id))return true;
        for(String parent=part.group;parent!=null;){
            String id=parent;
            if(action.tracks.containsKey(id))return true;
            parent=groups.stream().filter(group->group.id.equals(id)).findFirst().orElseThrow().group;
        }
        return false;
    }
    private Matrix4f groupMatrix(String id, List<String> names, double seconds, boolean wrap,
                                 float headYaw, float headPitch, Layer action, Layer reaction) {
        var nodes = new HashMap<String, Group>();
        groups.forEach(group -> nodes.put(group.id, group));
        var locals = new ArrayDeque<Matrix4f>();
        var seen = new HashSet<String>();
        for (Group g = nodes.get(id); g != null; g = nodes.get(g.group)) {
            if (!seen.add(g.id)) throw Messages.failure("error.model.cycle");
            var value = layered(g.id, g.position, g.rotation, g.scale, animations == null ? Map.of() : animations,
                names, seconds, wrap, action, reaction);
            float[] pivot = g.pivot == null ? new float[]{0, 0, 0} : g.pivot;
            var local = new Matrix4f().translation(value.position[0], value.position[1], value.position[2])
                .translate(pivot[0], pivot[1], pivot[2]);
            if (g.look != null) {
                g.look.apply(local, headYaw, headPitch, value.rotation[0] - g.rotation[0]);
                headYaw = 0;
                headPitch = 0;
            } else if ((headYaw != 0 || headPitch != 0) && headRoot(g.tags, g.group)) {
                local.rotateY((float) Math.toRadians(-headYaw)).rotateX((float) Math.toRadians(headPitch));
            }
            local.mul(transform(new float[]{0, 0, 0}, value.rotation, value.scale)).translate(-pivot[0], -pivot[1], -pivot[2]);
            locals.push(local);
        }
        var matrix = new Matrix4f();
        for (var local : locals) matrix.mul(local);
        return matrix;
    }
    record PoseInput(List<String> names, double seconds, float headYaw, float headPitch, Layer action, Layer reaction) {}
    record PartPose(Matrix4f matrix, MotionState motion, TextValue text, boolean overlaid) {}
    record PhysicalPose(PartPose[] parts, SecondaryMotion.State state) {}

    /** Samples a validated model using only model data. Matrices returned by the sampler are read-only to callers. */
    static final class PoseSampler {
        private final Model model;
        private final Map<String, Integer> groupIndexes = new HashMap<>();
        private final int[] groupParents;
        private final int[] partParents;
        private final boolean[] groupHeads;
        private final boolean[] partHeads;
        private final boolean hasHead;
        private final boolean hasLook;
        final boolean hasPhysics;
        private final int[][] contactTargets;
        private final PartPose[] defaultPose;
        final int[] heldSlots;

        PoseSampler(Model model) {
            this.model = model;
            int groupCount = model.groups == null ? 0 : model.groups.size();
            groupParents = new int[groupCount];
            groupHeads = new boolean[groupCount];
            boolean head = false;
            boolean look = false;
            boolean physics = false;
            for (int index = 0; index < groupCount; index++) groupIndexes.put(model.groups.get(index).id, index);
            contactTargets = model.hasBoneContact() ? new int[groupCount][] : null;
            for (int index = 0; index < groupCount; index++) {
                Group group = model.groups.get(index);
                groupParents[index] = groupIndexes.getOrDefault(group.group, -1);
                groupHeads[index] = model.headRoot(group.tags, group.group);
                look |= group.look != null && groupParents[index] >= 0;
                head |= groupHeads[index] || group.look != null;
                physics |= group.physics != null;
                if (group.physics != null && group.physics.contact != null) {
                    contactTargets[index] = group.physics.contact.targets.stream().mapToInt(groupIndexes::get).toArray();
                }
            }
            partParents = new int[model.parts.size()];
            partHeads = new boolean[model.parts.size()];
            var held = new ArrayList<Integer>();
            for (int index = 0; index < model.parts.size(); index++) {
                Part part = model.parts.get(index);
                partParents[index] = groupIndexes.getOrDefault(part.group, -1);
                partHeads[index] = model.headRoot(part.tags, part.group);
                head |= partHeads[index];
                if (part.heldItem != null) held.add(index);
            }
            hasHead = head;
            hasLook = look;
            hasPhysics = physics;
            heldSlots = held.stream().mapToInt(Integer::intValue).toArray();
            defaultPose = new Frame(new PoseInput(List.of(), 0, 0, 0, null, null)).sample();
        }

        PartPose[] sample(PoseInput input) {
            if (input.names.isEmpty() && input.action == null && input.reaction == null
                && (!hasHead || input.headYaw == 0 && input.headPitch == 0)) return defaultPose;
            return new Frame(input).sample();
        }

        PhysicalPose sample(PoseInput input, SecondaryMotion.Body body, SecondaryMotion.State previous) {
            var frame = new Frame(input, body, previous);
            var parts = frame.sample();
            return new PhysicalPose(parts, new SecondaryMotion.State(body, frame.joints, frame.inMotion));
        }

        PoseInput input(List<String> names, double seconds, float headYaw, float headPitch, Layer action, Layer reaction) {
            return new PoseInput(names, seconds, hasHead ? headYaw : 0, hasHead ? headPitch : 0, action, reaction);
        }

        private final class Frame {
            private final PoseInput input;
            private final boolean wrap;
            private final Animation active;
            private final Map<String, Animation> clips;
            private final PartPose[] groupPoses = new PartPose[groupParents.length];
            private final Matrix4f[] neutralLocals;
            private final Matrix4f[] neutralGroups;
            private final float yaw;
            private final float pitch;
            private final SecondaryMotion.Body body;
            private final SecondaryMotion.State previous;
            private final SecondaryMotion.Joint[] joints;
            private final Matrix4f[] inverseColliders;
            private final double bodyCos, bodySin, elapsed;
            private boolean inMotion;

            Frame(PoseInput input) {
                this(input, null, null);
            }

            Frame(PoseInput input, SecondaryMotion.Body body, SecondaryMotion.State previous) {
                this(input, body, previous, true);
            }

            Frame(PoseInput input, SecondaryMotion.Body body, SecondaryMotion.State previous, boolean wrap) {
                this.input = input;
                this.wrap = wrap;
                clips = model.animations == null ? Map.of() : model.animations;
                active = input.names.isEmpty() ? null : clips.get(input.names.getFirst());
                yaw = (float) Math.toRadians(-input.headYaw);
                pitch = (float) Math.toRadians(input.headPitch);
                boolean needNeutral = hasLook && (yaw != 0 || pitch != 0);
                neutralLocals = needNeutral ? new Matrix4f[groupParents.length] : null;
                neutralGroups = needNeutral ? new Matrix4f[groupParents.length] : null;
                this.body = body;
                this.previous = previous;
                joints = body == null ? null : new SecondaryMotion.Joint[groupParents.length];
                inverseColliders = contactTargets == null ? null : new Matrix4f[groupParents.length];
                double bodyYaw = body == null ? 0 : Math.toRadians(body.yaw());
                bodyCos = Math.cos(bodyYaw);
                bodySin = Math.sin(bodyYaw);
                long ticks = body != null && previous != null && body.continuousFrom(previous.body())
                    ? body.tick() - previous.body().tick() : 0;
                elapsed = ticks <= 5 ? ticks / 20.0 : previous.moving() ? 0 : .05;
            }

            PartPose[] sample() {
                PartPose[] result = new PartPose[model.parts.size()];
                for (int index = 0; index < result.length; index++) {
                    result[index] = part(model.parts.get(index), partParents[index], partHeads[index]);
                }
                return result;
            }

            private PartPose part(Part part, int parent, boolean head) {
                var value = layered(part.id, part.position, part.rotation, part.scale, clips,
                    input.names, input.seconds, wrap, input.action, input.reaction);
                Matrix4f local = matrix(part, value.position, value.rotation, value.scale);
                if (head && (yaw != 0 || pitch != 0)) {
                    var p = value.position;
                    local = new Matrix4f().translation(p[0], p[1], p[2]).rotateY(yaw).rotateX(pitch)
                        .translate(-p[0], -p[1], -p[2]).mul(local);
                }
                TextValue text = part.entityType().equals("text")
                    ? model.layeredText(part, active, input.seconds, input.action, input.reaction) : null;
                return compose(part.id, local, parent, text, ModelInfo.hidden(part.tags), false);
            }

            private PartPose group(int index) {
                var cached = groupPoses[index];
                if (cached != null) return cached;
                int parent = groupParents[index];
                if (parent >= 0 && groupPoses[parent] == null) {
                    var ancestors = new ArrayDeque<Integer>();
                    for (int next = parent; next >= 0 && groupPoses[next] == null; next = groupParents[next])
                        ancestors.push(next);
                    for (int ancestor : ancestors) if (groupPoses[ancestor] == null) sampleGroup(ancestor);
                }
                return sampleGroup(index);
            }

            private PartPose sampleGroup(int index) {
                Group group = model.groups.get(index);
                var value = layered(group.id, group.position, group.rotation, group.scale, clips,
                    input.names, input.seconds, wrap, input.action, input.reaction);
                var p = value.position;
                var local = new Matrix4f().translation(p[0], p[1], p[2]);
                var pivot = group.pivot;
                if (pivot != null) local.translate(pivot[0], pivot[1], pivot[2]);
                var neutral = neutralLocals == null ? null : new Matrix4f(local);
                boolean independent = group.look != null;
                if (independent) group.look.apply(local, input.headYaw, input.headPitch, value.rotation[0] - group.rotation[0]);
                else if (groupHeads[index]) local.rotateY(yaw).rotateX(pitch);
                float rad = (float)(Math.PI / 180);
                var r = value.rotation;
                var s = value.scale;
                var authored = neutral == null ? local : new Matrix4f();
                authored.rotateXYZ(r[0] * rad, r[1] * rad, r[2] * rad);
                // Correct the rest direction before swing and contact, keeping the hinge fixed.
                if (group.physics != null && (group.physics.gravity > 0 || group.physics.frontDrape > 0)) {
                    var base = new Matrix4f(local);
                    if (authored != local) base.mul(authored);
                    var parent = parentMatrix(index, independent);
                    if (parent != null) base.mulLocal(parent);
                    float weight = group.physics.gravity;
                    float pitchWeight = weight;
                    if (group.physics.frontDrape > 0) {
                        // Use the first link under the gaze node to identify the shoulder side.
                        int link = index, root = groupParents[index];
                        while (root >= 0 && model.groups.get(root).look == null) {
                            link = root;
                            root = groupParents[root];
                        }
                        if (root >= 0) {
                            var gaze = group(root).matrix;
                            double side = Math.min(0, gaze.m02() * Math.signum(model.groups.get(link).position[0])) / .65;
                            pitchWeight += group.physics.frontDrape * Math.clamp((gaze.m21() - .4) / .32, 0, 1)
                                * Math.max(0, 1 - side * side);
                        }
                    }
                    authored.rotateX(Math.min(1, pitchWeight) * (float)Math.atan2(base.m21(), base.m11()))
                            .rotateZ(weight * (float)Math.atan2(-base.m01(), Math.hypot(base.m11(), base.m21())));
                }
                if (group.physics != null && (body != null || group.physics.contact != null)) {
                    var joint = joint(index, group.physics, local, authored, independent, s, pivot);
                    if (joint.x() != 0 || joint.z() != 0) authored.rotateX(joint.x() * rad).rotateZ(joint.z() * rad);
                }
                authored.scale(s[0], s[1], s[2]);
                if (pivot != null) authored.translate(-pivot[0], -pivot[1], -pivot[2]);
                if (neutral != null) {
                    neutralLocals[index] = neutral.mul(authored);
                    local.mul(authored);
                }
                return groupPoses[index] = compose(group.id, local, groupParents[index], null, ModelInfo.hidden(group.tags), independent);
            }

            // An independent descendant inherits authored and physical transforms without ancestor gaze.
            private Matrix4f neutralGroup(int index) {
                var cached = neutralGroups[index];
                if (cached != null) return cached;
                group(index);
                var chain = new ArrayDeque<Integer>();
                int next = index;
                while (next >= 0 && neutralGroups[next] == null) {
                    chain.push(next);
                    next = groupParents[next];
                }
                Matrix4f matrix = next < 0 ? null : neutralGroups[next];
                for (int node : chain) {
                    var local = neutralLocals[node];
                    matrix = neutralGroups[node] = matrix == null ? local : new Matrix4f(matrix).mul(local);
                }
                return matrix;
            }

            private Matrix4f parentMatrix(int index, boolean independent) {
                int parent = groupParents[index];
                if (parent < 0) return null;
                return independent && neutralGroups != null ? neutralGroup(parent) : group(parent).matrix;
            }

            private SecondaryMotion.Joint joint(int index, Physics settings, Matrix4f local, Matrix4f authored,
                                                boolean independent, float[] scale, float[] pivot) {
                var parent = parentMatrix(index, independent);
                var base = local;
                if (settings.contact != null) {
                    base = new Matrix4f(local);
                    if (authored != local) base.mul(authored);
                    if (parent != null) base.mulLocal(parent);
                }
                var anchor = base.getTranslation(new Vector3f());
                if (base == local && parent != null) parent.transformPosition(anchor);
                double worldX = body == null ? 0 : body.x() + bodyCos * anchor.x - bodySin * anchor.z;
                double worldY = body == null || settings.fallResponse == 0 ? 0 : body.y() + anchor.y;
                double worldZ = body == null ? 0 : body.z() + bodySin * anchor.x + bodyCos * anchor.z;
                double heading = body == null || settings.contact == null || settings.contact.turnResponse == 0 ? 0
                    : Math.toRadians(body.yaw()) - Math.atan2(base.m20(), base.m22());
                var prior = elapsed == 0 ? null : previous.joints()[index];
                var desired = SecondaryMotion.step(settings, prior, elapsed, worldX, worldY, worldZ, bodyCos, bodySin, heading);
                var result = desired;
                if (settings.contact != null) {
                    int[] targets = contactTargets[index];
                    var boxes = new BoneCollision.Box[targets.length];
                    for (int i = 0; i < targets.length; i++) {
                        int target = targets[i];
                        Matrix4f inverse = inverseColliders[target];
                        if (inverse == null) inverseColliders[target] = inverse = new Matrix4f(group(target).matrix).invertAffine();
                        if (!inverse.isFinite()) continue;
                        var collider = model.groups.get(target).collider;
                        boxes[i] = new BoneCollision.Box(new Matrix4f(inverse).mul(base), collider.center, collider.size);
                    }
                    result = new BoneCollision(settings.contact, boxes, scale, pivot).resolve(desired, prior, settings.maxAngle);
                }
                if (joints != null) {
                    joints[index] = result;
                    inMotion |= result.moving() && (result == desired || prior == null
                        || result.x() != prior.x() || result.z() != prior.z());
                }
                return result;
            }

            private PartPose compose(String id, Matrix4f local, int parentIndex, TextValue text, boolean hidden, boolean independent) {
                var motion = layeredState(id, active, input.seconds, wrap, input.action, input.reaction);
                if (hidden && motion.visible) motion = new MotionState(false, motion.step, motion.stepSegments);
                boolean overlaid = overlay(id, input.action, input.reaction) != null;
                if (parentIndex < 0) return new PartPose(local, motion, text, overlaid);
                PartPose parent = group(parentIndex);
                // The destination may be the local matrix; the cached parent must stay unchanged.
                (independent && neutralGroups != null ? neutralGroup(parentIndex) : parent.matrix).mul(local, local);
                if (parent.motion != DEFAULT_MOTION) {
                    motion = new MotionState(motion.visible && parent.motion.visible, motion.step || parent.motion.step,
                        motion.stepSegments + parent.motion.stepSegments);
                }
                return new PartPose(local, motion, text, overlaid || parent.overlaid);
            }
        }
    }
    public static TextValue sampleText(Part part,Animation clip,double seconds,boolean wrap){
        String text=part.text;TextStyle style=part.appearance(),previousStyle=style;float previousTime=0;
        double time=clip==null?0:clip.loop&&wrap?((seconds%clip.duration)+clip.duration)%clip.duration:Math.max(0,Math.min(clip.duration,seconds));
        var frames=clip==null?List.<Keyframe>of():clip.tracks.getOrDefault(part.id,List.of());
        for(var f:frames)if(f.text!=null&&f.time<=time+1e-7)text=f.text;
        for(var f:frames)if(f.textStyle!=null){
            if(f.time<=time+1e-7){style=f.textStyle;previousStyle=style;previousTime=f.time;continue;}
            double ratio=frameState(part.id,clip,seconds,wrap).step?0:f.time==previousTime?1:Math.max(0,(time-previousTime)/(f.time-previousTime));style=TextStyle.interpolate(previousStyle,f.textStyle,ratio);break;
        }
        return new TextValue(text,style);
    }
    public List<Trigger> soundsBetween(List<String> names,double previous,double current){
        if(current<previous || animations==null)return List.of();
        List<Trigger> result=null;
        for(String name:names){Animation clip=animations.get(name);if(clip.sounds==null)continue;
            for(SoundEvent e:clip.sounds){
                if(clip.loop){
                    long first=Math.max(0,(long)Math.floor((previous-e.time+1e-7)/clip.duration)+1),last=(long)Math.floor((current-e.time+1e-7)/clip.duration);
                    for(long cycle=first;cycle<=last;cycle++){
                        if(result==null)result=new ArrayList<>();
                        result.add(new Trigger(name,e,cycle*clip.duration+e.time));
                    }
                }else if(e.time>previous+1e-7 && e.time<=current+1e-7){
                    if(result==null)result=new ArrayList<>();
                    result.add(new Trigger(name,e,e.time));
                }
            }
        }
        if(result==null)return List.of();
        result.sort(Comparator.comparingDouble(Trigger::at));return result;
    }
    private static Matrix4f transform(float[] pos,float[] rotation,float[] scale){
        float rad=(float)(Math.PI/180);
        return new Matrix4f().translation(pos[0],pos[1],pos[2]).rotateXYZ(rotation[0]*rad,rotation[1]*rad,rotation[2]*rad).scale(scale[0],scale[1],scale[2]);
    }
    private static Matrix4f matrix(Part p,float[] pos,float[] rotation,float[] scale) {
        float rad=(float)(Math.PI/180);
        var matrix=new Matrix4f().translation(pos[0],pos[1],pos[2])
            .rotateXYZ(rotation[0]*rad,rotation[1]*rad,rotation[2]*rad).scale(scale[0],scale[1],scale[2]);
        return p.entityType().equals("block")?matrix.translate(-.5f,-.5f,-.5f):matrix;
    }
    /** Item bounds assume the centered unit geometry used by our character resource packs. */
    public float topHeight(List<String> names,double seconds,boolean wrap,float headYaw,float headPitch) {
        Map<String,Matrix4f> rendered=new HashMap<>();
        if (hasBoneContact()) {
            var sampler = new PoseSampler(this);
            var poses = sampler.new Frame(sampler.input(names, seconds, headYaw, headPitch, null, null), null, null, wrap).sample();
            for (int i = 0; i < poses.length; i++) {
                if (poses[i].motion.visible) rendered.put(parts.get(i).id, poses[i].matrix);
            }
            return topHeight(rendered);
        }
        var clip=names.isEmpty()?null:animations.get(names.getFirst());
        for(Part p:parts)if(motion(p,clip,seconds,wrap).visible())rendered.put(p.id(),matrix(p,names,seconds,wrap,headYaw,headPitch));
        return topHeight(rendered);
    }
    /** Uses the displayed matrices, including blend and visibility, rather than re-sampling the target pose. */
    public float topHeight(Map<String,Matrix4f> rendered) {
        return topHeight(rendered, 0);
    }

    float topHeight(Map<String,Matrix4f> rendered, float pitch) {
        double radians = Math.toRadians(pitch);
        float cos = pitch == 0 ? 1 : (float)Math.cos(radians);
        float sin = pitch == 0 ? 0 : (float)Math.sin(radians);
        float top=0;
        for(Part p:parts){
            var m=rendered.get(p.id());if(m==null)continue;
            float originY = cos * m.m31() - sin * m.m32();
            if(p.entityType().equals("text")){top=Math.max(top,originY);continue;}
            float x = cos * m.m01() - sin * m.m02();
            float y = cos * m.m11() - sin * m.m12();
            float z = cos * m.m21() - sin * m.m22();
            float offset = p.entityType().equals("block")
                ? Math.max(0, x) + Math.max(0, y) + Math.max(0, z)
                : (Math.abs(x) + Math.abs(y) + Math.abs(z)) * .5f;
            top = Math.max(top, originY + offset);
        }
        return top;
    }
}
