package handmadeguns.client.animation;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import com.google.gson.JsonObject;
import handmadeguns.animation.*;
import handmadeguns.client.render.*;
import handmadeguns.items.guns.HMGItem_Unified_Guns;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.common.MinecraftForge;
import org.lwjgl.input.Keyboard;
import java.lang.ref.WeakReference;
import java.util.*;

/** Client-thread registry. Neither shared item renderers nor definitions own playback cursors. */
public final class AnimationClient {
    public static final KeyBinding INSPECT = new KeyBinding("Inspect HMG animation", Keyboard.KEY_NONE, "HandmadeGuns");
    private static final Map<ItemStack, List<Entry>> INSTANCES = new WeakHashMap<ItemStack, List<Entry>>();
    private static final Map<ItemStack, Integer> LEGACY_RELOAD_EVENTS = new WeakHashMap<ItemStack, Integer>();
    private static final Map<EntityLiving, Entry> NPC_INSTANCES = new WeakHashMap<EntityLiving, Entry>();
    private static final ThreadLocal<Scope> ACTIVE = new ThreadLocal<Scope>();
    private static Object world;
    private static ItemStack held;
    private static ItemStack heldIdentity;
    private static int heldSlot = -1;
    private static long ticks;
    private static double seconds;

    public static void clearPlayback() { INSTANCES.clear(); LEGACY_RELOAD_EVENTS.clear(); NPC_INSTANCES.clear(); }

    /** Receives one server-authorized reload presentation event on the client thread. */
    public static boolean reloadStarted(int eventId, int slot, int itemId, boolean empty,
                                        ReloadAnimationBridge.Stage stage) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.thePlayer.inventory.currentItem != slot) return false;
        ItemStack stack = mc.thePlayer.getHeldItem();
        if (stack == null || Item.getIdFromItem(stack.getItem()) != itemId) return false;
        IItemRenderer.ItemRenderType context = IItemRenderer.ItemRenderType.EQUIPPED_FIRST_PERSON;
        IItemRenderer itemRenderer = MinecraftForgeClient.getItemRenderer(stack, context);
        if (!(itemRenderer instanceof HMGRenderItemGun_U_NEW)) return false;
        ReloadAnimationBridge.StartEvent event = new ReloadAnimationBridge.StartEvent(eventId, slot, itemId, empty, stage);
        if (!ReloadAnimationBridge.matches(event, mc.thePlayer.inventory.currentItem,
                Item.getIdFromItem(stack.getItem()))) return false;
        AnimationDefinition definition = ((HMGRenderItemGun_U_NEW)itemRenderer).partsRender_gun.animationDefinition;
        if (definition == null) {
            Integer previous = LEGACY_RELOAD_EVENTS.get(stack);
            if (previous != null && previous == eventId) return false;
            LEGACY_RELOAD_EVENTS.put(stack, eventId);
            if (!(stack.getItem() instanceof HMGItem_Unified_Guns)) return false;
            HMGItem_Unified_Guns gun = (HMGItem_Unified_Guns)stack.getItem();
            gun.checkTags(stack);
            NBTTagCompound tag = stack.getTagCompound();
            // The server has already accepted this reload. Reconcile only the legacy
            // client presentation timer that the original renderer consumes.
            tag.setBoolean("IsReloading", true);
            tag.setBoolean("WaitReloading", false);
            tag.setInteger("RloadTime", 0);
            tag.setInteger("CockingTime", 0);
            return true;
        }
        Entry entry = entry(stack, mc.thePlayer, context, 0, definition);
        ReloadAnimationBridge.Request request = entry.reloadBridge.accept(
                event,
                mc.thePlayer.inventory.currentItem, Item.getIdFromItem(stack.getItem()), definition.clips.keySet());
        if (request == null) return false;
        entry.reloadRequest = request;
        entry.reloadPlaybackEndedAt = Double.NaN;
        return true;
    }

    @SubscribeEvent public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (world != mc.theWorld) {
            world = mc.theWorld; clearPlayback(); ticks = 0; seconds = 0; held = null;
        }
        if (mc.theWorld != null && !mc.isGamePaused()) ticks++;
        ItemStack next = mc.thePlayer == null ? null : mc.thePlayer.getHeldItem();
        updateHeld(mc, next);
        if (ticks % 40 == 0) {
            for (List<Entry> entries : INSTANCES.values()) {
                Iterator<Entry> iterator = entries.iterator();
                while (iterator.hasNext()) {
                    Entry entry = iterator.next();
                    if (seconds - entry.lastSeen > 2 || (entry.hasOwner && entry.owner.get() == null)) iterator.remove();
                }
            }
        }
    }

    @SubscribeEvent public void frame(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START && world != null && !Minecraft.getMinecraft().isGamePaused())
            seconds = Math.max(seconds, (ticks + event.renderTickTime) / 20.0);
    }

    @SubscribeEvent public void key(InputEvent.KeyInputEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!INSPECT.isPressed() || mc.currentScreen != null || mc.thePlayer == null) return;
        ItemStack stack = mc.thePlayer.getHeldItem();
        if (stack == null || !(stack.getItem() instanceof HMGItem_Unified_Guns)) return;
        IItemRenderer renderer = MinecraftForgeClient.getItemRenderer(stack, IItemRenderer.ItemRenderType.EQUIPPED_FIRST_PERSON);
        if (!(renderer instanceof HMGRenderItemGun_U_NEW)) return;
        AnimationDefinition definition = ((HMGRenderItemGun_U_NEW)renderer).partsRender_gun.animationDefinition;
        if (definition == null) return;
        String clip = ((HMGItem_Unified_Guns)stack.getItem()).remain_Bullet(stack) == 0
                && definition.clips.containsKey("inspect_empty") ? "inspect_empty" : "inspect";
        request(stack, mc.thePlayer, IItemRenderer.ItemRenderType.EQUIPPED_FIRST_PERSON, clip, AnimationController.Layer.ACTION);
    }

    /** Queues a custom presentation clip; the next root render performs the final priority/state check. */
    public static boolean request(ItemStack stack, Entity owner, IItemRenderer.ItemRenderType context,
                                  String clip, AnimationController.Layer layer) {
        return request(stack, owner, context, clip, layer, false);
    }

    /** Explicit retrigger for discrete actions; ordinary state requests are idempotent. */
    public static boolean request(ItemStack stack, Entity owner, IItemRenderer.ItemRenderType context,
                                  String clip, AnimationController.Layer layer, boolean restart) {
        IItemRenderer renderer = MinecraftForgeClient.getItemRenderer(stack, context);
        if (!(renderer instanceof HMGRenderItemGun_U_NEW)) return false;
        AnimationDefinition definition = ((HMGRenderItemGun_U_NEW)renderer).partsRender_gun.animationDefinition;
        if (definition == null || !definition.clips.containsKey(clip)) return false;
        NBTTagCompound tag = stack.getTagCompound();
        if (tag != null && (tag.getBoolean("IsReloading") || tag.getInteger("CockingTime") > 0)) return false;
        Entry entry = entry(stack, owner, context, 0, definition);
        // Defer until the render scope has the real legacy baseline and event recipient.
        entry.request = clip; entry.requestLayer = layer; entry.requestRestart = restart;
        return true;
    }

    public static Scope begin(PartsRender_Gun renderer, ItemStack stack, IItemRenderer.ItemRenderType type,
                              Object[] data, boolean under, boolean placed) {
        Object owner = data != null && data.length > 0 ? data[0] : null;
        if (data != null) for (Object value : data) if (value instanceof Entity) { owner = value; break; }
        // Inventory/attachment preview scopes are isolated from held/world scopes, including preview copies.
        if (type == IItemRenderer.ItemRenderType.INVENTORY) owner = data != null && data.length > 0 ? data[0] : null;
        ItemStack identity = stack;
        ItemStack stateStack = stack;
        int flags = placed ? 2 : 0;
        Scope parent = ACTIVE.get();
        if (under && parent != null) {
            // Installed under-gun stacks are decoded from NBT each pass. Use the parent instance + slot path.
            identity = parent.identity; owner = parent.owner; type = parent.context;
            flags = (parent.entry == null ? 0 : parent.entry.flags) * 4 + 1;
        }
        if (type == IItemRenderer.ItemRenderType.EQUIPPED_FIRST_PERSON && owner == Minecraft.getMinecraft().thePlayer
                && flags == 0) {
            ItemStack live = Minecraft.getMinecraft().thePlayer == null ? null : Minecraft.getMinecraft().thePlayer.getHeldItem();
            // ItemRenderer draws its cached itemToRender. Its NBT can trail the selected
            // hotbar stack even though both represent the same equipped gun, so playback
            // state must come from the live slot while retaining the stable render identity.
            if (live != null && stack != null && live.getItem() == stack.getItem()) stateStack = live;
        }
        Entry entry = null;
        if (renderer.animationDefinition != null) {
            if (flags == 0 && isNpcEquipment(owner, type)) {
                EntityLiving npc = (EntityLiving)owner;
                entry = NPC_INSTANCES.get(npc);
                if (entry == null || entry.definition != renderer.animationDefinition || entry.npcGun != stack.getItem()) {
                    entry = new Entry(npc, type, flags, renderer.animationDefinition);
                    entry.npcGun = stack.getItem();
                    NPC_INSTANCES.put(npc, entry);
                }
                entry.lastSeen = seconds;
            } else {
                entry = entry(identity, owner, type, flags, renderer.animationDefinition);
            }
        }
        Scope scope = new Scope(parent, renderer, identity, stack, stateStack, owner, type, entry);
        ACTIVE.set(scope);
        return scope;
    }

    public static boolean scoped(PartsRender_Gun renderer) { return ACTIVE.get() != null && ACTIVE.get().renderer == renderer; }

    public static boolean scopedFor(PartsRender_Gun renderer, ItemStack stack) {
        return scoped(renderer) && ACTIVE.get().stack == stack;
    }

    /** One render snapshot: an accepted imported ACTION outranks asynchronously replicated gameplay state. */
    public static boolean reloadState(PartsRender_Gun renderer, boolean fallback) {
        Scope scope = ACTIVE.get();
        if (scope == null || scope.renderer != renderer || scope.entry == null) return fallback;
        validateReloadIdentity(scope);
        scope.entry.settleReloadCompletion();
        return scope.entry.reloadBridge.presentationReload(authoritativeReload(scope, fallback));
    }

    public static boolean ownsReload(PartsRender_Gun renderer) {
        Scope scope = ACTIVE.get();
        if (scope == null || scope.renderer != renderer || scope.entry == null) return false;
        validateReloadIdentity(scope);
        scope.entry.settleReloadCompletion();
        return scope.entry.reloadBridge.ownsAction();
    }

    /** Stable preview identity while the GUI supplies a fresh, presentation-only NBT copy each frame. */
    public static Scope beginPreview(PartsRender_Gun renderer, ItemStack identity, ItemStack preview, Object gui) {
        Entry entry = renderer.animationDefinition == null ? null : entry(identity, gui,
                IItemRenderer.ItemRenderType.INVENTORY, 0, renderer.animationDefinition);
        Scope scope = new Scope(ACTIVE.get(), renderer, identity, preview, preview, gui,
                IItemRenderer.ItemRenderType.INVENTORY, entry);
        ACTIVE.set(scope);
        return scope;
    }

    private static Entry entry(ItemStack stack, Object owner, IItemRenderer.ItemRenderType context, int flags,
                               AnimationDefinition definition) {
        Minecraft mc = Minecraft.getMinecraft();
        if (context == IItemRenderer.ItemRenderType.EQUIPPED_FIRST_PERSON && owner == mc.thePlayer && flags == 0) {
            updateHeld(mc, mc.thePlayer == null ? null : mc.thePlayer.getHeldItem());
            // Vanilla slot synchronization replaces ItemStack objects as gun NBT changes.
            // Playback belongs to this equipped slot session, not each packet's object.
            if (held != null && stack.getItem() == held.getItem()) stack = heldIdentity;
        }
        List<Entry> entries = INSTANCES.get(stack);
        if (entries == null) { entries = new ArrayList<Entry>(); INSTANCES.put(stack, entries); }
        Iterator<Entry> iterator = entries.iterator();
        while (iterator.hasNext()) {
            Entry entry = iterator.next();
            if (seconds - entry.lastSeen > 2) { iterator.remove(); continue; }
            if (entry.owner.get() == owner && entry.context == context && entry.flags == flags) {
                if (entry.definition != definition) { iterator.remove(); continue; }
                entry.lastSeen = seconds; return entry;
            }
        }
        Entry entry = new Entry(owner, context, flags, definition);
        entries.add(entry);
        return entry;
    }

    private static void updateHeld(Minecraft mc, ItemStack next) {
        int slot = mc.thePlayer == null ? -1 : mc.thePlayer.inventory.currentItem;
        if (slot != heldSlot || held == null || next == null || held.getItem() != next.getItem()) {
            if (heldIdentity != null) INSTANCES.remove(heldIdentity);
            heldIdentity = next;
        }
        held = next;
        heldSlot = slot;
    }

    /** Runs only at the root part traversal, once at a given animation clock value. */
    public static void prepare(PartsRender_Gun renderer, GunState[] states, float legacyTime, int ammunition) {
        Scope scope = ACTIVE.get();
        if (scope == null || scope.renderer != renderer || scope.entry == null) return;
        Entry entry = scope.entry;
        if (entry.preparedAt == seconds) return;
        entry.preparedAt = seconds;
        handmadeguns.client.modelLoader.blockbench.BlockbenchModel imported =
                renderer.model instanceof handmadeguns.client.modelLoader.blockbench.BlockbenchModel
                        ? (handmadeguns.client.modelLoader.blockbench.BlockbenchModel)renderer.model : null;
        boolean tacz = imported != null && imported.isTaCZPresentation();
        if (tacz) entry.controller.useTaCZConstraints(imported.animationKey("constraint", entry.definition.partNames),
                imported.project.bedrock);
        AnimationPose legacy = imported != null && imported.ownsViewModel()
                ? AnimationPose.EMPTY : LegacyMotionAdapter.sample(renderer.partslist, entry.definition.partNames, states, legacyTime);
        if(handmadeguns.client.render.HMGInventoryIconManager.isCapturing()) {
            // Sample directly: no fade-in, world clock, action playback or event dispatch.
            java.util.Map<String, AnimationPose.Transform> parts =
                    new java.util.LinkedHashMap<String, AnimationPose.Transform>(legacy.parts);
            AnimationClip clip = entry.definition.clips.get(
                    entry.definition.clips.containsKey("static_idle") ? "static_idle" : "idle");
            if(clip != null) for(java.util.Map.Entry<String, handmadeguns.animation.AnimationTrack> track : clip.tracks.entrySet())
                parts.put(track.getKey(), track.getValue().sample(0));
            entry.pose = new AnimationPose(parts);
            return;
        }
        if (!entry.initialized) entry.controller.sample(legacy);
        final List<HMGAnimationEvent> markers = new ArrayList<HMGAnimationEvent>();
        AnimationPlayback.EventSink sink = new AnimationPlayback.EventSink() {
            @Override public void onEvent(AnimationClip clip, AnimationEvent event, long generation, long cycle) {
                markers.add(new HMGAnimationEvent(scope.stack, scope.owner instanceof Entity ? (Entity)scope.owner : null,
                        scope.context, entry.definition.source, clip.name, event, generation, cycle));
            }
        };
        entry.controller.advanceTo(seconds, sink);
        NBTTagCompound tag = scope.stateStack.getTagCompound();
        if (scope.stateStack != scope.stack && scope.stateStack.getItem() instanceof HMGItem_Unified_Guns)
            ammunition = ((HMGItem_Unified_Guns)scope.stateStack.getItem()).remain_Bullet(scope.stateStack);
        entry.settleReloadCompletion();
        if (entry.npcGun != null && tag != null) observeNpcReload(scope, entry, tag, ammunition);
        boolean reload = entry.reloadBridge.presentationReload(authoritativeReload(scope, false));
        int cock = tag == null ? 0 : tag.getInteger("CockingTime");
        int bolt = tag == null ? 0 : tag.getByte("Bolt");
        boolean recoil = states[0] == GunState.Recoil;
        boolean shot = (recoil && (!entry.recoil || bolt > entry.bolt))
                || (entry.initialized && ammunition < entry.ammunition);
        if (!entry.initialized) {
            entry.play(AnimationController.Layer.BASE, "idle", false);
            if (scope.context == IItemRenderer.ItemRenderType.EQUIPPED_FIRST_PERSON
                    && entry.play(AnimationController.Layer.ACTION, "draw", false, AnimationClip.Loop.ONCE))
                addFallbackActionSound(scope, entry, "draw", markers);
        }
        if (entry.reloadRequest != null) {
            entry.controller.stop(AnimationController.Layer.ADDITIVE);
            entry.controller.stop(AnimationController.Layer.ACTION);
            if (entry.reloadRequest.stop) {
                entry.reloadBridge.finishNaturally();
                entry.reloadPlaybackEndedAt = Double.NaN;
            } else {
                String reloadClip = entry.reloadRequest.clip;
                boolean playbackStarted = entry.play(entry.reloadRequest.layer, reloadClip,
                        entry.reloadRequest.restart, entry.reloadRequest.loop);
                entry.reloadBridge.started(playbackStarted);
                if (playbackStarted) addFallbackActionSound(scope, entry, reloadClip, markers);
            }
            entry.reloadRequest = null;
        }
        if (!reload && cock > 0 && entry.cock == 0) {
            entry.controller.stop(AnimationController.Layer.ACTION);
            String clip = entry.definition.clips.containsKey("cock") ? "cock" : "bolt";
            if (entry.play(AnimationController.Layer.ACTION, clip, true)) addFallbackActionSound(scope, entry, clip, markers);
        }
        if (shot && !reload) {
            if (entry.reloadBridge.finishing()) {
                entry.controller.stop(AnimationController.Layer.ACTION);
                entry.reloadBridge.finishNaturally();
                entry.reloadPlaybackEndedAt = Double.NaN;
            }
            String action = entry.controller.current(AnimationController.Layer.ACTION);
            if ("inspect".equals(action) || "inspect_empty".equals(action)) entry.controller.stop(AnimationController.Layer.ACTION);
            if (tacz && entry.definition.clips.containsKey("fire")) entry.controller.playAdditiveShot("fire");
            else entry.play(AnimationController.Layer.ADDITIVE, "fire", true);
            entry.shotAt = seconds;
        }
        if (entry.request != null) {
            if (!reload && cock == 0 && !shot) {
                boolean starting = entry.requestRestart || !entry.request.equals(entry.controller.current(entry.requestLayer));
                if (entry.play(entry.requestLayer, entry.request, entry.requestRestart)
                        && starting && entry.requestLayer == AnimationController.Layer.ACTION)
                    addFallbackActionSound(scope, entry, entry.request, markers);
            }
            entry.request = null;
        }
        updateLocomotion(scope, entry, states, tag, reload, cock);
        entry.initialized = true; entry.cock = cock; entry.recoil = recoil;
        entry.bolt = bolt; entry.ammunition = ammunition;
        // Zero-time markers fire now, once; repeated GL passes neither advance nor re-dispatch.
        entry.controller.advanceTo(seconds, sink);
        entry.observeReloadCompletion();
        entry.pose = entry.controller.sample(legacy);
        if (tacz && scope.context == IItemRenderer.ItemRenderType.EQUIPPED_FIRST_PERSON)
            entry.pose = shootPresentation(entry.pose, entry.shotAt, renderer.firstPersonADSBlend,
                    imported.animationKey("root", entry.definition.partNames), imported.project.bedrock);
        for (HMGAnimationEvent marker : markers) MinecraftForge.EVENT_BUS.post(marker);
    }

    private static final ShootNoise SHOOT_X_NOISE = new ShootNoise(-0.2f, 0.2f, 0.4);
    private static final ShootNoise SHOOT_YAW_NOISE = new ShootNoise(-0.0136f, 0.0136f, 0.1);

    /** FirstPersonRenderGunEvent's separate root presentation, in imported HMG units.
     * No per-gun parameters exist upstream. This never changes player aim or gameplay.
     */
    private static AnimationPose shootPresentation(AnimationPose pose, double shotAt, float ads,
                                                   String root, boolean nativeGeometry) {
        if (Double.isNaN(shotAt) || root == null) return pose;
        double remaining = Math.max(0, 1-(seconds-shotAt)/0.3);
        if (remaining == 0) return pose;
        float progress = (float)(1-Math.pow(1-remaining, 3));
        float hip = 1-Math.max(0, Math.min(1, ads));
        AnimationPose.Transform sway = new AnimationPose.Transform(
                SHOOT_X_NOISE.sample(seconds)*3f/16*progress*hip*(nativeGeometry ? 1 : -1),
                0.1f*3f/16*progress*hip, 0, 0,
                (float)Math.toDegrees(SHOOT_YAW_NOISE.sample(seconds)*progress)*(nativeGeometry ? 1 : -1), 0);
        Map<String, AnimationPose.Transform> parts = new LinkedHashMap<String, AnimationPose.Transform>(pose.parts);
        parts.put(root, pose.get(root).addBedrock(sway));
        return new AnimationPose(parts);
    }

    /** Upstream PerlinNoise's random endpoints and cubic interpolation, on the paused render clock. */
    private static final class ShootNoise {
        private final Random random = new Random();
        private final float low, high;
        private final double period;
        private double previousTime;
        private float previous, next;
        ShootNoise(float low, float high, double period) {
            this.low = low; this.high = high; this.period = period;
            previous = number(); next = number();
        }
        private float number() { return low+random.nextFloat()*(high-low); }
        float sample(double time) {
            if (time < previousTime) previousTime = time;
            long repeats = (long)((time-previousTime)/period);
            previousTime += repeats*period;
            if (repeats == 1) { previous = next; next = number(); }
            else if (repeats > 1) { previous = number(); next = number(); }
            double fraction = (time-previousTime)/period;
            double weight = fraction*fraction*(3-2*fraction);
            return (float)(previous*(1-weight)+next*weight);
        }
    }

    private static void addFallbackActionSound(Scope scope, Entry entry, String clip,
                                               List<HMGAnimationEvent> markers) {
        if (!(scope.stateStack.getItem() instanceof HMGItem_Unified_Guns)) return;
        AnimationClip selected = entry.definition.clips.get(clip);
        if (selected == null) return;
        for (AnimationEvent event : selected.events)
            if ("bedrock_sound".equals(event.name) && TaCZAnimationSoundHandler.markerSound(event.data) != null) return;
        HMGItem_Unified_Guns gun = (HMGItem_Unified_Guns)scope.stateStack.getItem();
        String sound = gun.gunInfo.animationSounds.get(clip);
        if (sound == null || sound.isEmpty()) return;
        JsonObject payload = new JsonObject();
        payload.addProperty("effect", sound);
        markers.add(new HMGAnimationEvent(scope.stack, scope.owner instanceof Entity ? (Entity)scope.owner : null,
                scope.context, entry.definition.source, clip,
                new AnimationEvent(0, "bedrock_sound", payload.toString()), -1, -1));
    }

    private static void updateLocomotion(Scope scope, Entry entry, GunState[] states,
                                         NBTTagCompound tag, boolean reload, int cock) {
        boolean equipped = scope.context == IItemRenderer.ItemRenderType.EQUIPPED_FIRST_PERSON
                || scope.context == IItemRenderer.ItemRenderType.EQUIPPED;
        EntityLivingBase entity = scope.owner instanceof EntityLivingBase ? (EntityLivingBase)scope.owner : null;
        boolean aiming = false;
        for (GunState state : states) if (state == GunState.ADS) { aiming = true; break; }
        double horizontal = entity == null ? 0 : entity.motionX * entity.motionX + entity.motionZ * entity.motionZ;
        boolean moving = entity != null && (Math.abs(entity.moveForward) > 0.01F
                || Math.abs(entity.moveStrafing) > 0.01F || horizontal > 0.0001);
        LocomotionAnimationBridge.Direction direction = LocomotionAnimationBridge.Direction.FORWARD;
        if (entity != null && entity.moveForward < -0.01F)
            direction = LocomotionAnimationBridge.Direction.BACKWARD;
        else if (entity != null && Math.abs(entity.moveStrafing) > Math.abs(entity.moveForward))
            direction = LocomotionAnimationBridge.Direction.SIDEWAY;
        boolean triggered = tag != null && tag.getBoolean("IsTriggered");
        boolean nativeBedrock = scope.renderer.model instanceof handmadeguns.client.modelLoader.blockbench.BlockbenchModel
                && ((handmadeguns.client.modelLoader.blockbench.BlockbenchModel)scope.renderer.model).project.bedrock;
        boolean raised = nativeBedrock && tag != null && tag.getBoolean("set_up");
        boolean sprinting = entity != null && entity.isSprinting() && !reload && cock == 0 && !triggered && !raised;
        LocomotionAnimationBridge.Request request = entry.locomotion.update(
                new LocomotionAnimationBridge.Input(equipped && !reload && cock == 0
                        && entry.controller.current(AnimationController.Layer.ACTION) == null, moving, sprinting,
                        entity != null && entity.onGround, aiming, direction, nativeBedrock),
                entry.definition.clips.keySet(), entry.controller.current(AnimationController.Layer.MOVEMENT));
        if (request == null) return;
        if (request.stop) entry.controller.stop(AnimationController.Layer.MOVEMENT);
        else entry.controller.play(AnimationController.Layer.MOVEMENT, request.clip,
                request.restart, 1, request.loop);
    }

    private static boolean authoritativeReload(Scope scope, boolean fallback) {
        if (scope == null || scope.stateStack == null) return fallback;
        if (scope.entry != null && scope.entry.npcGun instanceof HMGItem_Unified_Guns)
            return ((HMGItem_Unified_Guns)scope.entry.npcGun).isReloadInProgress(scope.stateStack);
        NBTTagCompound tag = scope.stateStack.getTagCompound();
        return tag == null ? fallback : tag.getBoolean("IsReloading");
    }

    public static boolean isNpcEquipment(Object owner, IItemRenderer.ItemRenderType context) {
        return owner instanceof EntityLiving && context == IItemRenderer.ItemRenderType.EQUIPPED;
    }

    private static void observeNpcReload(Scope scope, Entry entry, NBTTagCompound tag, int ammunition) {
        HMGItem_Unified_Guns gun = (HMGItem_Unified_Guns)entry.npcGun;
        ItemStack stack = scope.stateStack;
        boolean reloading = gun.isReloadInProgress(stack);
        boolean activeInsertion = tag.getBoolean("IsReloading");
        ReloadAnimationBridge.Stage stage = reloading ? gun.reloadPresentationStage(stack) : ReloadAnimationBridge.Stage.END;
        boolean changed = reloading != entry.npcReloading || reloading && activeInsertion
                && (stage != entry.npcReloadStage || stage == ReloadAnimationBridge.Stage.INSERT
                && (!entry.npcActiveInsertion || ammunition > entry.ammunition));
        entry.npcReloading = reloading;
        entry.npcActiveInsertion = activeInsertion;
        if (!changed) return;
        entry.npcReloadStage = stage;
        int itemId = Item.getIdFromItem(entry.npcGun);
        boolean empty = stage == ReloadAnimationBridge.Stage.INTRO ? gun.reloadPresentationStartedEmpty(stack) : ammunition == 0;
        ReloadAnimationBridge.StartEvent event = new ReloadAnimationBridge.StartEvent(++entry.npcReloadEvent, 0, itemId, empty, stage);
        entry.reloadRequest = entry.reloadBridge.accept(event, 0, itemId, entry.definition.clips.keySet());
        entry.reloadPlaybackEndedAt = Double.NaN;
    }

    private static void validateReloadIdentity(Scope scope) {
        Minecraft mc = Minecraft.getMinecraft();
        if (scope.context != IItemRenderer.ItemRenderType.EQUIPPED_FIRST_PERSON
                || scope.entry.flags != 0 || scope.owner != mc.thePlayer) return;
        ItemStack live = mc.thePlayer == null ? null : mc.thePlayer.getHeldItem();
        int slot = mc.thePlayer == null ? -1 : mc.thePlayer.inventory.currentItem;
        int itemId = live == null ? -1 : Item.getIdFromItem(live.getItem());
        scope.entry.invalidateReloadIdentity(slot, itemId);
    }

    public static HMGGunParts_Motion_PosAndRotation pose(PartsRender_Gun renderer, HMGGunParts part,
                                                         HMGGunParts_Motion_PosAndRotation legacy) {
        Scope scope = ACTIVE.get();
        if (scope == null || scope.renderer != renderer || scope.entry == null) return legacy;
        String key = scope.entry.pose.parts.containsKey(part.animationKey()) ? part.animationKey() : part.partsname;
        return LegacyMotionAdapter.apply(scope.entry.pose, key, legacy);
    }

    public static void applyFirstPersonConstraint(PartsRender_Gun renderer, float ads) {
        Scope scope = ACTIVE.get();
        if (scope == null || scope.renderer != renderer || scope.entry == null
                || scope.context != IItemRenderer.ItemRenderType.EQUIPPED_FIRST_PERSON) return;
        ((handmadeguns.client.modelLoader.blockbench.BlockbenchModel)renderer.model)
                .applyAnimationConstraint(scope.entry.pose, ads, renderer.gunPartsScale);
    }

    public static boolean ammunitionVisible(PartsRender_Gun renderer, String part) {
        Scope scope = ACTIVE.get();
        if (scope == null || scope.renderer != renderer || scope.entry == null) return true;
        Entry entry = scope.entry;
        String action = entry.controller.current(AnimationController.Layer.ACTION);
        // Reload-owned bones retain their authored scale/visibility timing. Other empty bones
        // reappear only when HMG commits the ammunition, never from a presentation event.
        return handmadeguns.client.modelLoader.blockbench.BedrockAnimationLoader.ammunitionVisible(
                entry.ammunitionBones, part, entry.ammunition,
                action == null ? null : entry.definition.requireClip(action));
    }

    public static final class Scope implements AutoCloseable {
        final Scope previous;
        final PartsRender_Gun renderer;
        final ItemStack identity, stack, stateStack;
        final Object owner;
        final IItemRenderer.ItemRenderType context;
        final Entry entry;
        Scope(Scope previous, PartsRender_Gun renderer, ItemStack identity, ItemStack stack, ItemStack stateStack,
              Object owner, IItemRenderer.ItemRenderType context, Entry entry) {
            this.previous = previous; this.renderer = renderer; this.identity = identity; this.stack = stack;
            this.stateStack = stateStack; this.owner = owner;
            this.context = context; this.entry = entry;
        }
        @Override public void close() { if (previous == null) ACTIVE.remove(); else ACTIVE.set(previous); }
    }

    private static final class Entry {
        final WeakReference<Object> owner;
        final boolean hasOwner;
        final IItemRenderer.ItemRenderType context;
        final int flags;
        final AnimationDefinition definition;
        final AnimationController controller;
        final Set<String> ammunitionBones;
        double lastSeen = seconds, preparedAt = Double.NaN, reloadPlaybackEndedAt = Double.NaN, shotAt = Double.NaN;
        AnimationPose pose = AnimationPose.EMPTY;
        final ReloadAnimationBridge.State reloadBridge = new ReloadAnimationBridge.State();
        final LocomotionAnimationBridge.State locomotion = new LocomotionAnimationBridge.State();
        boolean initialized, recoil, requestRestart;
        int cock, bolt, ammunition;
        Item npcGun;
        boolean npcReloading, npcActiveInsertion;
        int npcReloadEvent;
        ReloadAnimationBridge.Stage npcReloadStage;
        ReloadAnimationBridge.Request reloadRequest;
        String request;
        AnimationController.Layer requestLayer;
        Entry(Object owner, IItemRenderer.ItemRenderType context, int flags, AnimationDefinition definition) {
            this.owner = new WeakReference<Object>(owner); hasOwner = owner != null;
            this.context = context; this.flags = flags; this.definition = definition;
            controller = new AnimationController(definition);
            ammunitionBones = handmadeguns.client.modelLoader.blockbench.BedrockAnimationLoader.ammunitionBones(definition);
        }
        boolean play(AnimationController.Layer layer, String clip, boolean restart) {
            return definition.clips.containsKey(clip) && controller.play(layer, clip, restart, 1, null);
        }
        boolean play(AnimationController.Layer layer, String clip, boolean restart, AnimationClip.Loop loop) {
            return definition.clips.containsKey(clip) && controller.play(layer, clip, restart, 1, loop);
        }
        void observeReloadCompletion() {
            if (reloadBridge.ownsAction() && reloadBridge.playbackStarted()
                    && !reloadBridge.clip().equals(controller.current(AnimationController.Layer.ACTION))
                    && Double.isNaN(reloadPlaybackEndedAt)) reloadPlaybackEndedAt = seconds;
        }
        void settleReloadCompletion() {
            // Preserve one snapshot across every render pass at the clock where ACTION naturally ended.
            if (!Double.isNaN(reloadPlaybackEndedAt) && seconds > reloadPlaybackEndedAt) {
                reloadBridge.finishNaturally();
                reloadPlaybackEndedAt = Double.NaN;
            }
        }
        void invalidateReloadIdentity(int slot, int itemId) {
            String invalidated = reloadBridge.invalidateIfIdentityChanged(slot, itemId);
            if (invalidated == null) return;
            reloadRequest = null;
            reloadPlaybackEndedAt = Double.NaN;
            if (controller.active(invalidated)) controller.stop(AnimationController.Layer.ACTION);
        }
    }
}
