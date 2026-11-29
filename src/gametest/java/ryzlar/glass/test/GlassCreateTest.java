package ryzlar.glass.test;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import ryzlar.glass.GlassRegistry;
import ryzlar.glass.blockentity.GlassProjectorBlockEntity;
import ryzlar.glass.holo.HoloCubeEntity;
import ryzlar.glass.holo.HoloProjectionData;
import ryzlar.glass.holo.HoloProjectorBlockEntity;
import ryzlar.glass.holo.ProjectionRef;

import java.util.Locale;

import static ryzlar.glass.test.GlassClientGameTest.LOGGER;
import static ryzlar.glass.test.GlassClientGameTest.check;
import static ryzlar.glass.test.GlassClientGameTest.create;
import static ryzlar.glass.test.GlassClientGameTest.player;
import static ryzlar.glass.test.GlassClientGameTest.settle;
import static ryzlar.glass.test.GlassClientGameTest.tune;

/**
 * GLASS_TEST_ONLY=create (with -PwithCreate): Create Fly's machines, drawn by its built-in Flywheel, with GLASS. They must
 * show on screens (near and far), be gone behind a cloak and come back, show in holograms and the holo cube, and GLASS
 * blocks on a moving contraption must not crash anything. One part only: GLASS_TEST_CREATE=screen, machines (a cloak
 * without a contraption: one at its wall once hid that the machines were not), cloak (with one), holo or moving.
 */
final class GlassCreateTest
{
    private static final String GLASS = "generallaymansaestheticspyingscreen:";
    private static final BlockPos FIELD = new BlockPos(-66, -60, 50);
    private static final BlockPos HOLO = new BlockPos(61, -60, 60);

    private GlassCreateTest() {}

    static void run(TestSingleplayerContext singleplayer, ClientGameTestContext context, TestServerContext server)
    {
        //The screens can also be run without it, to compare.
        check("screen".equals(System.getenv("GLASS_TEST_CREATE")) || FabricLoader.getInstance().isModLoaded("create"),
                "Create Fly is installed (-PwithCreate)");
        //Flywheel draws in one of two ways: GLASS_TEST_BACKEND=flywheel:instancing for the other (Intel cards get that one).
        String wanted = System.getenv("GLASS_TEST_BACKEND");
        if(wanted != null)
        {
            context.runOnClient(mc -> {
                setBackend(wanted);
                mc.levelRenderer.allChanged();
            });
            context.waitTicks(20);
        }
        String backend = context.computeOnClient(mc -> backend());
        check(wanted == null || wanted.equals(backend), "Flywheel draws the way asked for");
        LOGGER.info("create: Flywheel backend {}", backend);
        context.runOnClient(mc -> mc.options.hideGui = true);
        server.runCommand("gamemode creative @p");
        String only = System.getenv("GLASS_TEST_CREATE");
        if(only == null || only.equals("screen"))
        {
            screen(singleplayer, context, server);
        }
        if(only == null || only.equals("cloak"))
        {
            cloak(singleplayer, context, server, true);
        }
        if("machines".equals(only))
        {
            cloak(singleplayer, context, server, false);
        }
        if(only == null || only.equals("holo"))
        {
            holo(singleplayer, context, server);
        }
        if(only == null || only.equals("moving"))
        {
            moving(singleplayer, context, server);
        }
    }

    /** Flywheel's backend in use: flywheel:indirect, flywheel:instancing or flywheel:off. */
    private static String backend()
    {
        try
        {
            return (String)Class.forName("com.zurrtum.create.client.flywheel.impl.BackendManagerImpl").getMethod("getBackendString").invoke(null);
        }
        catch(ReflectiveOperationException e)
        {
            return "unknown: " + e;
        }
    }

    private static void setBackend(String backend)
    {
        try
        {
            Class<?> type = Class.forName("com.zurrtum.create.client.flywheel.impl.FabricFlwConfig");
            java.lang.reflect.Field client = type.getDeclaredField("client");
            client.setAccessible(true);
            Object config = client.get(type.getField("INSTANCE").get(null));
            java.lang.reflect.Field field = config.getClass().getDeclaredField("backend");
            field.setAccessible(true);
            Object value = field.get(config);
            for(java.lang.reflect.Method method : value.getClass().getMethods())
            {
                if(method.getName().equals("set") && method.getParameterCount() == 1)
                {
                    method.setAccessible(true);
                    method.invoke(value, backend);
                    return;
                }
            }
        }
        catch(ReflectiveOperationException e)
        {
            throw new AssertionError(e);
        }
        throw new AssertionError("Flywheel's setting not found");
    }

    /** A running row of machines along x, from its motor at (x, y, z), 5 long, with a chest in front. */
    private static void machines(TestServerContext server, int x, int y, int z)
    {
        set(server, x, y, z, "create:creative_motor[facing=east]");
        set(server, x + 1, y, z, "create:shaft[axis=x]");
        set(server, x + 2, y, z, "create:large_cogwheel[axis=x]");
        set(server, x + 3, y, z, "create:shaft[axis=x]");
        set(server, x + 4, y, z, "create:cogwheel[axis=x]");
        set(server, x + 1, y - 1, z + 2, "minecraft:chest[facing=south]");
        set(server, x + 3, y - 1, z + 2, "create:mechanical_press[facing=south]");
    }

    /** A motor with a bearing on it at (x, y, z) that turns a slime contraption. */
    private static void bearing(TestServerContext server, int x, int y, int z)
    {
        set(server, x, y + 2, z, "minecraft:slime_block");
        set(server, x + 1, y + 2, z, "minecraft:slime_block");
        set(server, x + 2, y + 2, z, "minecraft:gold_block");
        set(server, x, y + 1, z, "create:mechanical_bearing[facing=up]");
        set(server, x, y, z, "create:creative_motor[facing=up]");
    }

    private static void set(TestServerContext server, int x, int y, int z, String block)
    {
        server.runCommand("setblock " + x + " " + y + " " + z + " " + block);
    }

    private static int contraptions(TestServerContext server, AABB box)
    {
        return server.computeOnServer(s -> s.overworld().getEntitiesOfClass(Entity.class, box,
                e -> e.getClass().getSimpleName().contains("Contraption")).size());
    }

    private static void screen(TestSingleplayerContext singleplayer, ClientGameTestContext context, TestServerContext server)
    {
        server.runCommand("fill -10 -61 -20 60 -61 20 minecraft:grass_block");
        server.runCommand("fill -10 -60 -20 60 -50 20 minecraft:air");
        //A booth the player cannot look into, open to the south only: what Flywheel hides from the player must show here.
        server.runCommand("fill 35 -60 -12 45 -54 -3 minecraft:stone hollow");
        server.runCommand("fill 37 -59 -3 43 -55 -3 minecraft:air");
        machines(server, 38, -57, -7);
        set(server, 40, -57, 2, GLASS + "glass_terminal{facing:\"north\"}");
        context.waitTicks(2);
        BlockPos camera = new BlockPos(40, -57, 2);
        String channel = server.computeOnServer(s -> create(s, camera, "Machines", "create123"));
        server.runCommand("fill -3 -60 0 3 -56 0 " + GLASS + "glass_extension");
        set(server, 0, -58, 0, GLASS + "glass_projector{placingFace:\"south\"}");
        context.waitTicks(2);
        server.runOnServer(s -> tune(s, new BlockPos(0, -58, 0), channel));
        server.runCommand("tp @p 0.5 -60 8.5 180 0");
        settle(singleplayer, context);
        set(server, 0, -58, -1, "minecraft:redstone_block");
        context.waitTicks(80);
        context.takeScreenshot("create_screen");
        context.waitTicks(3);
        context.takeScreenshot("create_screen_later");
        server.runCommand("tp @p 3.5 -60 5.5 160 0");
        context.waitTicks(20);
        context.takeScreenshot("create_screen_side");
        //Changed where only the camera looks (the player looks away from there): it must show on the screen too.
        server.runCommand("fill 37 -59 -9 43 -58 -9 minecraft:gold_block");
        context.waitTicks(60);
        context.takeScreenshot("create_screen_side_changed");
        server.runCommand("fill 37 -59 -9 43 -58 -9 minecraft:air");
        context.waitTicks(60);
        context.takeScreenshot("create_screen_side_changed_back");
        //Another view distance with a screen in sight: the world must stay (it once went missing without Sodium).
        int distance = context.computeOnClient(mc -> mc.options.renderDistance().get());
        server.runCommand("tp @p 0.5 -60 8.5 180 0");
        context.waitTicks(20);
        viewDistance(context, distance + 2);
        context.waitTicks(100);
        context.takeScreenshot("create_screen_distance");
        checkSections(context);
        viewDistance(context, distance);
        server.runCommand("tp @p 3.5 -60 5.5 160 0");
        context.waitTicks(60);
        context.takeScreenshot("create_screen_distance_side");
        checkSections(context);
        server.runCommand("tp @p 40.5 -58 4 180 5");
        context.waitTicks(30);
        context.takeScreenshot("create_direct");

        //The same from far away: past 256 blocks Flywheel moves its centre, and went back and forth every frame.
        viewDistance(context, 24);
        server.runCommand("forceload add 304 -16 352 16");
        server.runCommand("tp @p 330.5 -59 8.5 180 0");
        settle(singleplayer, context);
        context.waitTicks(60);
        server.runCommand("fill 325 -61 -6 336 -61 12 minecraft:grass_block");
        server.runCommand("fill 327 -60 0 333 -56 0 " + GLASS + "glass_extension");
        set(server, 330, -58, 0, GLASS + "glass_projector{placingFace:\"south\"}");
        context.waitTicks(100);
        context.takeScreenshot("create_screen_far_off");
        checkSections(context);
        server.runOnServer(s -> tune(s, new BlockPos(330, -58, 0), channel));
        set(server, 330, -58, -1, "minecraft:redstone_block");
        server.runCommand("tp @p 330.5 -60 8.5 180 0");
        boolean loaded = false;
        for(int i = 0; i < 60 && !loaded; i++)
        {
            context.waitTicks(10);
            loaded = context.computeOnClient(mc -> mc.level.getChunkSource().getChunkNow(camera.getX() >> 4, camera.getZ() >> 4) != null);
        }
        LOGGER.info("create: the far terminal's chunk is loaded on the client: {}", loaded);
        check(loaded, "the far terminal is in view distance");
        context.waitTicks(200);
        int before = context.computeOnClient(mc -> mc.getFps());
        Vec3 origin = context.computeOnClient(mc -> origin(mc.level));
        boolean moved = false;
        for(int i = 0; i < 20; i++)
        {
            context.waitTick();
            moved |= !origin.equals(context.computeOnClient(mc -> origin(mc.level)));
        }
        LOGGER.info("create: far screen {} FPS, Flywheel's centre {} (moved while standing still: {})", before, origin, moved);
        context.takeScreenshot("create_screen_far");
        context.waitTicks(400);
        context.takeScreenshot("create_screen_far_later");
        checkSections(context);
        check(!moved && origin.distanceTo(new Vec3(330, -60, 8)) < 256D, "Flywheel's centre stays by the player while a far view is drawn");
        server.runCommand("setblock 330 -58 -1 minecraft:air");
        server.runCommand("forceload remove all");
        viewDistance(context, distance);
    }

    /** Without Sodium: the player's visibility graph must be of the sections in use, or the world goes missing. */
    private static void checkSections(ClientGameTestContext context)
    {
        if(ryzlar.glass.client.render.ViewBackend.current() != ryzlar.glass.client.render.ViewBackend.VANILLA)
        {
            return; //the accessor is not there with Sodium
        }
        check(context.computeOnClient(mc -> {
            ryzlar.glass.client.mixin.LevelRendererAccessor renderer = (ryzlar.glass.client.mixin.LevelRendererAccessor)mc.levelRenderer;
            try
            {
                java.lang.reflect.Field area = net.minecraft.client.renderer.SectionOcclusionGraph.class.getDeclaredField("viewArea");
                area.setAccessible(true);
                return area.get(renderer.glass$getSectionOcclusionGraph()) == renderer.glass$getViewArea()
                        && !renderer.glass$getVisibleSections().isEmpty();
            }
            catch(ReflectiveOperationException e)
            {
                throw new AssertionError(e);
            }
        }), "the player's visible sections are the ones in use");
    }

    private static void viewDistance(ClientGameTestContext context, int chunks)
    {
        context.runOnClient(mc -> {
            mc.options.renderDistance().set(chunks);
            mc.options.broadcastOptions();
        });
    }

    /** Where Flywheel's centre (its render origin) is now. */
    private static Vec3 origin(net.minecraft.world.level.Level level)
    {
        try
        {
            Class<?> type = Class.forName("com.zurrtum.create.client.flywheel.impl.visualization.VisualizationManagerImpl");
            for(java.lang.reflect.Method method : type.getMethods())
            {
                if(method.getName().equals("get") && method.getParameterCount() == 1 && method.getReturnType() == type)
                {
                    Object manager = method.invoke(null, level);
                    if(manager == null)
                    {
                        return Vec3.ZERO;
                    }
                    return Vec3.atLowerCornerOf((net.minecraft.core.Vec3i)type.getMethod("renderOrigin").invoke(manager));
                }
            }
        }
        catch(ClassNotFoundException e)
        {
            return new Vec3(330, -60, 8); //without Create Fly
        }
        catch(ReflectiveOperationException e)
        {
            throw new AssertionError(e);
        }
        throw new AssertionError("Flywheel's manager not found");
    }

    private static void cloak(TestSingleplayerContext singleplayer, ClientGameTestContext context, TestServerContext server, boolean contraption)
    {
        server.runCommand("tp @p -57.5 -56 60.5 180 12");
        settle(singleplayer, context);
        server.runCommand("fill -100 -61 10 -20 -61 80 minecraft:grass_block");
        server.runCommand("fill -80 -60 30 -40 -50 70 minecraft:air");
        for(int[] corner : new int[][] { { -62, 38 }, { -54, 38 }, { -62, 46 }, { -54, 46 } })
        {
            set(server, corner[0], -60, corner[1], GLASS + "glass_wireless_extension");
        }
        set(server, -66, -60, 50, GLASS + "glass_projector{placingFace:\"south\",wirelessPos:[[I;-62,-60,38],[I;-54,-60,38],[I;-62,-60,46],[I;-54,-60,46]]}");
        machines(server, -60, -58, 41);
        if(contraption)
        {
            bearing(server, -58, -59, 44);
        }
        server.runCommand("summon minecraft:minecart -56.5 -60 43.5");
        //And outside the field: these must never go.
        machines(server, -50, -58, 41);
        context.waitTicks(2);
        server.runOnServer(s -> {
            GlassProjectorBlockEntity field = (GlassProjectorBlockEntity)s.overworld().getBlockEntity(FIELD);
            field.cloak = true;
            field.cloakField = true;
            field.fieldHeight = 10;
            field.sync();
        });
        context.waitTicks(40);
        AABB inside = new AABB(-63, -61, 37, -53, -50, 47);
        check(contraptions(server, inside) == (contraption ? 1 : 0), "a contraption turns inside the field");
        context.takeScreenshot("create_cloak_before");
        set(server, -66, -61, 50, "minecraft:redstone_block");
        for(int t = 0; t <= 60; t += 12)
        {
            context.takeScreenshot(String.format(Locale.ROOT, "create_cloak_on_t%02d", t));
            context.waitTicks(12);
        }
        context.waitTicks(40);
        context.takeScreenshot("create_cloak_on");
        //A machine put down, and the world drawn all over again, while the cloak is on.
        set(server, -60, -56, 39, "create:creative_motor[facing=east]");
        set(server, -59, -56, 39, "create:large_cogwheel[axis=x]");
        context.waitTicks(20);
        context.takeScreenshot("create_cloak_on_placed");
        context.runOnClient(mc -> mc.levelRenderer.allChanged());
        context.waitTicks(60);
        settle(singleplayer, context);
        context.takeScreenshot("create_cloak_on_reloaded");
        server.runCommand("tp @p -57.5 -60 42.5 180 10");
        context.waitTicks(50);
        context.takeScreenshot("create_cloak_inside");
        server.runCommand("tp @p -57.5 -56 60.5 180 12");
        context.waitTicks(60);
        context.takeScreenshot("create_cloak_out_again");
        set(server, -66, -61, 50, "minecraft:grass_block");
        for(int t = 0; t <= 48; t += 12)
        {
            context.takeScreenshot(String.format(Locale.ROOT, "create_cloak_off_t%02d", t));
            context.waitTicks(12);
        }
        context.waitTicks(60);
        context.takeScreenshot("create_cloak_off");
    }

    private static void holo(TestSingleplayerContext singleplayer, ClientGameTestContext context, TestServerContext server)
    {
        server.runCommand("tp @p 63.5 -58 72.5 180 12");
        settle(singleplayer, context);
        server.runCommand("fill 40 -61 40 90 -61 90 minecraft:white_concrete");
        server.runCommand("fill 40 -60 40 90 -50 90 minecraft:air");
        machines(server, 50, -58, 64);
        set(server, 56, -60, 64, "create:andesite_encased_shaft[axis=y]");
        set(server, 56, -59, 64, "create:gearbox[axis=y]");
        context.waitTicks(20);
        //As a crystal's hologram, next to the real machines.
        server.runOnServer(s -> {
            HoloProjectionData.Projection scan = HoloProjectionData.scan(s.overworld(), new BlockPos(50, -60, 62), 7, 5, 5, "Machines");
            check(scan != null, "machines can be scanned");
            ItemStack crystal = new ItemStack(GlassRegistry.PROJECTION_CRYSTAL);
            crystal.set(GlassRegistry.PROJECTION, new ProjectionRef(scan.id(), scan.name(), scan.sizeX(), scan.sizeY(), scan.sizeZ()));
            s.overworld().setBlockAndUpdate(HOLO, GlassRegistry.HOLO_PROJECTOR.defaultBlockState());
            ((HoloProjectorBlockEntity)s.overworld().getBlockEntity(HOLO)).putCrystal(crystal);
        });
        set(server, HOLO.getX(), HOLO.getY() - 1, HOLO.getZ(), "minecraft:redstone_block");
        for(String at : new String[] { "57 -60 56", "65 -60 64" })
        {
            server.runCommand("setblock " + at + " " + GLASS + "holo_emitter[facing=up]");
        }
        server.runCommand("setblock 57 -53 64 " + GLASS + "holo_emitter[facing=down]");
        server.runCommand("setblock 65 -53 56 " + GLASS + "holo_emitter[facing=down]");
        context.waitTicks(2);
        server.runOnServer(s -> ((HoloProjectorBlockEntity)s.overworld().getBlockEntity(HOLO)).linkEmitters());
        server.runCommand("tp @p 57.5 -57 71.5 180 18");
        context.waitTicks(80);
        context.takeScreenshot("create_hologram");

        //And in a holo cube: scanned here, run further on.
        server.runCommand("tp @p 53.5 -60 69.5 180 20");
        server.runCommand("item replace entity @p weapon.mainhand with " + GLASS + "holo_cube");
        context.waitTicks(10);
        place(context, new BlockPos(52, -61, 67));
        AABB here = new AABB(50, -62, 65, 55, -57, 70);
        check(server.computeOnServer(s -> s.overworld().getEntitiesOfClass(HoloCubeEntity.class, here).size()) == 1, "the cube is set down by the machines");
        context.takeScreenshot("create_cube_real");
        server.runOnServer(s -> s.overworld().getEntitiesOfClass(HoloCubeEntity.class, here).forEach(c -> c.scanFor(player(s))));
        boolean scanned = false;
        for(int i = 0; i < 60 && !scanned; i++)
        {
            context.waitTicks(5);
            scanned = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(HoloCubeEntity.class, here).stream().anyMatch(c -> c.scan() != null));
        }
        check(scanned, "the cube scans the machines");
        context.waitTicks(40);
        server.runOnServer(s -> s.overworld().getEntitiesOfClass(HoloCubeEntity.class, here).forEach(c -> c.startPickUp(player(s))));
        context.waitTicks(5);
        server.runOnServer(s -> {
            for(int i = 0; i < player(s).getInventory().getContainerSize(); i++)
            {
                ItemStack stack = player(s).getInventory().getItem(i);
                if(stack.is(GlassRegistry.HOLO_CUBE) && stack.get(GlassRegistry.CUBE_SCAN) != null)
                {
                    player(s).getInventory().setItem(i, ItemStack.EMPTY);
                    player(s).setItemInHand(InteractionHand.MAIN_HAND, stack);
                    return;
                }
            }
        });
        server.runCommand("tp @p 80.5 -60 83.5 180 20");
        context.waitTicks(20);
        place(context, new BlockPos(80, -61, 80));
        AABB there = new AABB(77, -62, 77, 84, -55, 84);
        check(server.computeOnServer(s -> s.overworld().getEntitiesOfClass(HoloCubeEntity.class, there).size()) == 1, "the cube is set down in the open");
        server.runOnServer(s -> s.overworld().getEntitiesOfClass(HoloCubeEntity.class, there).forEach(HoloCubeEntity::toggle));
        context.waitTicks(160);
        server.runCommand("tp @p 80.5 -60 81.5 180 5");
        context.waitTicks(20);
        context.takeScreenshot("create_cube_inside");
        server.runCommand("tp @p 80.5 -58 93.5 180 10");
        context.waitTicks(20);
        context.takeScreenshot("create_cube_outside");
    }

    private static void place(ClientGameTestContext context, BlockPos ground)
    {
        context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(ground).add(0, 0.5, 0), Direction.UP, ground, false)));
        context.waitTicks(10);
    }

    /** GLASS's blocks on a turning contraption, put back in the world, and (one of them in a cloak) moving off again. */
    private static void moving(TestSingleplayerContext singleplayer, ClientGameTestContext context, TestServerContext server)
    {
        server.runCommand("tp @p 0.5 -56 -90.5 180 12");
        settle(singleplayer, context);
        server.runCommand("fill -20 -61 -120 20 -61 -80 minecraft:stone");
        server.runCommand("fill -20 -60 -120 20 -50 -80 minecraft:air");
        server.runCommand("fill -4 -58 -105 4 -58 -105 minecraft:slime_block");
        String[] blocks = { "glass_projector{placingFace:\"south\"}", "glass_extension", "glass_wireless_extension", "glass_terminal{facing:\"south\"}",
                "glass_scene_selector", "holo_projector", "holo_scanner", "holo_emitter[facing=up]", "hard_light_emitter" };
        for(int i = 0; i < blocks.length; i++)
        {
            set(server, i - 4, -57, -105, GLASS + blocks[i]);
        }
        set(server, -3, -58, -104, "minecraft:redstone_block");
        set(server, -2, -57, -104, GLASS + "motion_sensor");
        set(server, 2, -58, -104, GLASS + "holo_map_table");
        context.waitTicks(40);
        context.takeScreenshot("create_moving_before");
        set(server, 0, -59, -105, "create:mechanical_bearing[facing=up]");
        set(server, 0, -60, -105, "create:creative_motor[facing=up]");
        AABB box = new AABB(-8, -61, -113, 8, -50, -97);
        context.waitTicks(40);
        check(contraptions(server, box) == 1, "GLASS's blocks are on a moving contraption");
        boolean carried = server.computeOnServer(s -> s.overworld().getBlockState(new BlockPos(-1, -57, -105)).isAir());
        LOGGER.info("create: the terminal went along: {}", carried);
        context.takeScreenshot("create_moving");
        context.waitTicks(60);
        context.takeScreenshot("create_moving_later");
        context.runOnClient(mc -> mc.levelRenderer.allChanged());
        context.waitTicks(60);
        context.takeScreenshot("create_moving_reloaded");
        //The bearing gone: Create puts the blocks back (or drops them).
        server.runCommand("setblock 0 -59 -105 minecraft:air");
        context.waitTicks(60);
        check(contraptions(server, box) == 0, "the contraption is gone again");
        context.takeScreenshot("create_moving_after");
    }
}
