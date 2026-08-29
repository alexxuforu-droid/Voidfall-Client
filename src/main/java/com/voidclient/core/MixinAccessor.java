package com.voidclient.core;

import com.voidclient.VoidClientMod;
import net.minecraft.util.math.Vec3d;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Phase 0.5 — Memory/Reflection Utils
 * Unsafe/VarHandle access for private fields, Accessor mixins for clean field access.
 * Centralizes all reflective access for performance and safety.
 */
public final class MixinAccessor {

    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();
    private static final ConcurrentHashMap<String, VarHandle> VAR_HANDLES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, MethodHandle> METHOD_HANDLES = new ConcurrentHashMap<>();
    private static volatile boolean unsafeAvailable = false;
    private static volatile Object unsafeInstance = null;

    private MixinAccessor() {}

    static {
        initUnsafe();
    }

    private static void initUnsafe() {
        try {
            Field unsafeField = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
            unsafeField.setAccessible(true);
            unsafeInstance = unsafeField.get(null);
            unsafeAvailable = true;
            VoidClientMod.LOGGER.info("MixinAccessor: Unsafe available");
        } catch (Exception e) {
            VoidClientMod.LOGGER.info("MixinAccessor: Unsafe not available, using VarHandle fallback: " + e.getMessage());
            unsafeAvailable = false;
        }
    }

    public static <T> VarHandle getVarHandle(Class<?> declaringClass, String fieldName, Class<T> fieldType) {
        String key = declaringClass.getName() + "." + fieldName;
        return (VarHandle) VAR_HANDLES.computeIfAbsent(key, k -> {
            try {
                Field field = declaringClass.getDeclaredField(fieldName);
                field.setAccessible(true);
                return LOOKUP.unreflectVarHandle(field);
            } catch (Exception e) {
                VoidClientMod.LOGGER.warn("Failed to create VarHandle for " + key, e);
                return null;
            }
        });
    }

    @SuppressWarnings("unchecked")
    public static <T> T getField(Object instance, String fieldName, Class<T> fieldType) {
        VarHandle handle = getVarHandle(instance.getClass(), fieldName, fieldType);
        if (handle == null) return null;
        try {
            return (T) handle.get(instance);
        } catch (Exception e) {
            VoidClientMod.LOGGER.warn("VarHandle get failed for " + fieldName, e);
            return null;
        }
    }

    public static void setField(Object instance, String fieldName, Object value) {
        VarHandle handle = getVarHandle(instance.getClass(), fieldName, value.getClass());
        if (handle == null) return;
        try {
            handle.set(instance, value);
        } catch (Exception e) {
            VoidClientMod.LOGGER.warn("VarHandle set failed for " + fieldName, e);
        }
    }

    public static MethodHandle getMethodHandle(Class<?> declaringClass, String methodName, Class<?>... paramTypes) {
        String key = declaringClass.getName() + "." + methodName;
        return METHOD_HANDLES.computeIfAbsent(key, k -> {
            try {
                Method method = declaringClass.getDeclaredMethod(methodName, paramTypes);
                method.setAccessible(true);
                return LOOKUP.unreflect(method);
            } catch (Exception e) {
                VoidClientMod.LOGGER.warn("Failed to create MethodHandle for " + key, e);
                return null;
            }
        });
    }

    @SuppressWarnings("unchecked")
    public static <T> T invokeMethod(Object instance, String methodName, Class<T> returnType, Object... args) {
        Class<?>[] paramTypes = new Class<?>[args.length];
        for (int i = 0; i < args.length; i++) {
            paramTypes[i] = args[i] != null ? args[i].getClass() : Object.class;
        }
        MethodHandle handle = getMethodHandle(instance.getClass(), methodName, paramTypes);
        if (handle == null) return null;
        try {
            return (T) handle.invokeWithArguments(java.util.Arrays.asList(new Object[]{instance}, java.util.Arrays.asList(args)));
        } catch (Throwable e) {
            VoidClientMod.LOGGER.warn("MethodHandle invoke failed for " + methodName, e);
            return null;
        }
    }

    public static Object getUnsafe() { return unsafeInstance; }
    public static boolean isUnsafeAvailable() { return unsafeAvailable; }

    public static long getFieldOffset(Class<?> declaringClass, String fieldName) {
        if (!unsafeAvailable) return -1;
        try {
            Field field = declaringClass.getDeclaredField(fieldName);
            field.setAccessible(true);
            return getUnsafeOffset(field);
        } catch (Exception e) {
            return -1;
        }
    }

    private static long getUnsafeOffset(Field field) {
        try {
            Method objectFieldOffset = unsafeInstance.getClass().getMethod("objectFieldOffset", Field.class);
            return (long) objectFieldOffset.invoke(unsafeInstance, field);
        } catch (Exception e) {
            return -1;
        }
    }

    @SuppressWarnings("unchecked")
    public static <T> T getDirect(Object instance, long offset, Class<T> type) {
        if (!unsafeAvailable) return null;
        try {
            Method getObject = unsafeInstance.getClass().getMethod("getObject", Object.class, long.class);
            return (T) getObject.invoke(unsafeInstance, instance, offset);
        } catch (Exception e) {
            return null;
        }
    }

    public static void setDirect(Object instance, long offset, Object value) {
        if (!unsafeAvailable) return;
        try {
            Method putObject = unsafeInstance.getClass().getMethod("putObject", Object.class, long.class, Object.class);
            putObject.invoke(unsafeInstance, instance, offset, value);
        } catch (Exception ignored) {}
    }

    public interface Accessor<T> {
        T get();
        void set(T value);
    }

    public static <T> void registerAccessor(String className, String fieldName, Class<T> fieldType, Supplier<T> getter, java.util.function.Consumer<T> setter) {}

    // Common Minecraft Field Accessors
    public static final String PLAYER_ENTITY_FIELDS = "net.minecraft.entity.player.PlayerEntity";
    public static final String CLIENT_PLAYER_ENTITY_FIELDS = "net.minecraft.client.network.ClientPlayerEntity";
    public static final String LIVING_ENTITY_FIELDS = "net.minecraft.entity.LivingEntity";
    public static final String ENTITY_FIELDS = "net.minecraft.entity.Entity";
    public static final String BLOCK_FIELDS = "net.minecraft.block.Block";
    public static final String BLOCK_STATE_FIELDS = "net.minecraft.block.BlockState";
    public static final String WORLD_FIELDS = "net.minecraft.world.World";
    public static final String CLIENT_WORLD_FIELDS = "net.minecraft.client.world.ClientWorld";
    public static final String PLAYER_INTERACTION_MANAGER_FIELDS = "net.minecraft.client.network.ClientPlayerInteractionManager";
    public static final String GAME_RENDERER_FIELDS = "net.minecraft.client.render.GameRenderer";
    public static final String NETWORK_HANDLER_FIELDS = "net.minecraft.client.network.ClientPlayNetworkHandler";

    // Fast Accessors for Hot Paths
    private static VarHandle PLAYER_HEALTH_HANDLE;
    private static VarHandle PLAYER_HUNGER_HANDLE;
    private static VarHandle PLAYER_XP_HANDLE;
    private static VarHandle ENTITY_POSITION_HANDLE;
    private static VarHandle ENTITY_VELOCITY_HANDLE;
    private static VarHandle ENTITY_YAW_PITCH_HANDLE;
    private static VarHandle INTERACTION_MANAGER_PROGRESS_HANDLE;
    private static VarHandle BLOCK_STATE_BLOCK_HANDLE;

    public static void initHotPathHandles() {
        try {
            Class<?> playerEntityClass = Class.forName(CLIENT_PLAYER_ENTITY_FIELDS);
            Class<?> livingEntityClass = Class.forName(LIVING_ENTITY_FIELDS);
            Class<?> entityClass = Class.forName(ENTITY_FIELDS);
            Class<?> interactionManagerClass = Class.forName(PLAYER_INTERACTION_MANAGER_FIELDS);
            Class<?> blockStateClass = Class.forName(BLOCK_STATE_FIELDS);

            PLAYER_HEALTH_HANDLE = getVarHandle(livingEntityClass, "health", float.class);
            PLAYER_HUNGER_HANDLE = getVarHandle(playerEntityClass, "hungerLevel", int.class);
            PLAYER_XP_HANDLE = getVarHandle(playerEntityClass, "experienceProgress", float.class);
            ENTITY_POSITION_HANDLE = getVarHandle(entityClass, "pos", Vec3d.class);
            ENTITY_VELOCITY_HANDLE = getVarHandle(entityClass, "velocity", Vec3d.class);
            ENTITY_YAW_PITCH_HANDLE = getVarHandle(entityClass, "yaw", float.class);
            INTERACTION_MANAGER_PROGRESS_HANDLE = getVarHandle(interactionManagerClass, "currentBreakingProgress", float.class);
            BLOCK_STATE_BLOCK_HANDLE = getVarHandle(blockStateClass, "block", net.minecraft.block.Block.class);

            VoidClientMod.LOGGER.info("MixinAccessor: Hot path handles initialized");
        } catch (Exception e) {
            VoidClientMod.LOGGER.warn("Failed to init hot path handles", e);
        }
    }

    public static float getPlayerHealth(Object playerEntity) {
        if (PLAYER_HEALTH_HANDLE == null) initHotPathHandles();
        try { return (float) PLAYER_HEALTH_HANDLE.get(playerEntity); } catch (Exception e) { return 0; }
    }

    public static int getPlayerHunger(Object playerEntity) {
        if (PLAYER_HUNGER_HANDLE == null) initHotPathHandles();
        try { return (int) PLAYER_HUNGER_HANDLE.get(playerEntity); } catch (Exception e) { return 0; }
    }

    public static float getPlayerXpProgress(Object playerEntity) {
        if (PLAYER_XP_HANDLE == null) initHotPathHandles();
        try { return (float) PLAYER_XP_HANDLE.get(playerEntity); } catch (Exception e) { return 0; }
    }

    public static Vec3d getEntityPos(Object entity) {
        if (ENTITY_POSITION_HANDLE == null) initHotPathHandles();
        try { return (Vec3d) ENTITY_POSITION_HANDLE.get(entity); } catch (Exception e) { return Vec3d.ZERO; }
    }

    public static Vec3d getEntityVelocity(Object entity) {
        if (ENTITY_VELOCITY_HANDLE == null) initHotPathHandles();
        try { return (Vec3d) ENTITY_VELOCITY_HANDLE.get(entity); } catch (Exception e) { return Vec3d.ZERO; }
    }

    public static float getEntityYaw(Object entity) {
        if (ENTITY_YAW_PITCH_HANDLE == null) initHotPathHandles();
        try { return (float) ENTITY_YAW_PITCH_HANDLE.get(entity); } catch (Exception e) { return 0; }
    }

    public static float getBreakingProgress(Object interactionManager) {
        if (INTERACTION_MANAGER_PROGRESS_HANDLE == null) initHotPathHandles();
        try { return (float) INTERACTION_MANAGER_PROGRESS_HANDLE.get(interactionManager); } catch (Exception e) { return 0; }
    }

    public static void setBreakingProgress(Object interactionManager, float value) {
        if (INTERACTION_MANAGER_PROGRESS_HANDLE == null) initHotPathHandles();
        try { INTERACTION_MANAGER_PROGRESS_HANDLE.set(interactionManager, value); } catch (Exception ignored) {}
    }

    public static net.minecraft.block.Block getBlockFromState(Object blockState) {
        if (BLOCK_STATE_BLOCK_HANDLE == null) initHotPathHandles();
        try { return (net.minecraft.block.Block) BLOCK_STATE_BLOCK_HANDLE.get(blockState); } catch (Exception e) { return net.minecraft.block.Blocks.AIR; }
    }
}