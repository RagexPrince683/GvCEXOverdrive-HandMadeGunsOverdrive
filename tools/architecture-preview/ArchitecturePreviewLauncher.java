package hmggvcmob.military;

import net.minecraft.launchwrapper.Launch;
import net.minecraft.launchwrapper.LaunchClassLoader;

import java.lang.reflect.InvocationTargetException;
import java.net.URLClassLoader;
import java.nio.file.Paths;
import java.util.HashMap;

/** Initializes Forge's classloader for the standalone block registry. */
public final class ArchitecturePreviewLauncher {
    public static void main(String[] args) throws Throwable {
        URLClassLoader app = (URLClassLoader) ArchitecturePreviewLauncher.class.getClassLoader();
        Launch.classLoader = new LaunchClassLoader(app.getURLs());
        Launch.blackboard = new HashMap<>();
        Launch.minecraftHome = Paths.get(args[0]).toFile();
        Thread.currentThread().setContextClassLoader(Launch.classLoader);
        try {
            Launch.classLoader.loadClass("hmggvcmob.military.ArchitecturePreview").getMethod("main", String[].class)
                    .invoke(null, (Object) args);
        } catch (InvocationTargetException ex) {
            throw ex.getCause();
        }
    }
}
