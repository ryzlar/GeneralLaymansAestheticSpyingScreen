package ryzlar.glass.client;

import net.fabricmc.loader.api.FabricLoader;
import org.jetbrains.annotations.Nullable;

/**
 * Which installed mod (if any) replaces vanilla's chunk rendering. No Minecraft classes here: the mixin plugin asks this
 * before Minecraft is loaded.
 */
public final class RendererMods
{
    /** Mods whose renderer replaces vanilla's chunk rendering (Iris first: it needs Sodium, and is what the player put in; the others are Sodium forks). */
    private static final String[] REPLACING = { "iris", "sodium", "embeddium", "nvidium" };

    /** Sodium versions the Sodium view backend hooks into (it uses Sodium's insides, which change between versions). */
    private static final String SODIUM_SUPPORTED = "0.7.";

    private RendererMods() {}

    /** True if Sodium is installed in a version the Sodium view backend (and its mixin) was made for. */
    public static boolean sodiumBackend()
    {
        return FabricLoader.getInstance().getModContainer("sodium")
                .map(sodium -> sodium.getMetadata().getVersion().getFriendlyString().startsWith(SODIUM_SUPPORTED))
                .orElse(false);
    }

    /** True if Create Fly is installed, going by its built-in Flywheel (other versions of Create have the same mod id). */
    public static boolean createFly()
    {
        return FabricLoader.getInstance().isModLoaded("create")
                && hasClass("com.zurrtum.create.client.flywheel.api.visualization.VisualizationManager");
    }

    /** True if there is such a class. It is only looked for, not loaded. */
    public static boolean hasClass(String name)
    {
        return RendererMods.class.getClassLoader().getResource(name.replace('.', '/') + ".class") != null;
    }

    /** The installed mod that replaces vanilla's chunk rendering, or null. */
    @Nullable
    public static String replacing()
    {
        for(String mod : REPLACING)
        {
            if(FabricLoader.getInstance().isModLoaded(mod))
            {
                return mod;
            }
        }
        return null;
    }
}
