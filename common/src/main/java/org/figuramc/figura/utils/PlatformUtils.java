package org.figuramc.figura.utils;

import dev.architectury.injectables.annotations.ExpectPlatform;

import java.io.FileNotFoundException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Path;

public class PlatformUtils {

    /**
     * Resolves the loader implementation when Architectury's ExpectPlatform
     * transformer is not applied to the merged common source set in a dev run.
     * Production builds still use Architectury's normal transformed call sites.
     */
    public static Object invokePlatform(String implementationClass, String methodName,
                                        Class<?>[] parameterTypes, Object... arguments) {
        int packageEnd = implementationClass.lastIndexOf('.');
        if (packageEnd < 0) {
            throw new IllegalArgumentException("Platform implementation must be fully qualified: " + implementationClass);
        }

        String packageName = implementationClass.substring(0, packageEnd);
        String simpleName = implementationClass.substring(packageEnd + 1);
        ReflectiveOperationException lastFailure = null;

        for (String loader : new String[]{"neoforge", "forge", "fabric"}) {
            String className = packageName + "." + loader + "." + simpleName;
            try {
                Class<?> implementation = Class.forName(className, true, PlatformUtils.class.getClassLoader());
                Method method = implementation.getDeclaredMethod(methodName, parameterTypes);
                method.setAccessible(true);
                return method.invoke(null, arguments);
            } catch (ClassNotFoundException | NoSuchMethodException exception) {
                lastFailure = exception;
            } catch (InvocationTargetException exception) {
                Throwable cause = exception.getCause();
                if (cause instanceof RuntimeException runtimeException) throw runtimeException;
                if (cause instanceof Error error) throw error;
                throw new IllegalStateException("Platform call failed: " + className + "#" + methodName, cause);
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException("Could not invoke platform call: " + className + "#" + methodName, exception);
            }
        }

        throw new IllegalStateException("No loader implementation found for " + implementationClass + "#" + methodName, lastFailure);
    }

    @ExpectPlatform
    public static Path getGameDir() {
        return (Path) invokePlatform("org.figuramc.figura.utils.PlatformUtilsImpl", "getGameDir", new Class<?>[0]);
    }

    @ExpectPlatform
    public static String getFiguraModVersionString(){
        return (String) invokePlatform("org.figuramc.figura.utils.PlatformUtilsImpl", "getFiguraModVersionString", new Class<?>[0]);
    }

    @ExpectPlatform
    public static Path getConfigDir() {
        return (Path) invokePlatform("org.figuramc.figura.utils.PlatformUtilsImpl", "getConfigDir", new Class<?>[0]);
    }

    @ExpectPlatform
    public static boolean isModLoaded(String modId) {
        return (boolean) invokePlatform("org.figuramc.figura.utils.PlatformUtilsImpl", "isModLoaded", new Class<?>[]{String.class}, modId);
    }

    @ExpectPlatform
    public static String getModVersion(String modId) {
        return (String) invokePlatform("org.figuramc.figura.utils.PlatformUtilsImpl", "getModVersion", new Class<?>[]{String.class}, modId);
    }

    public static int compareVersionTo(String v1, String v2) {
        if(v1 == null)
            return 1;
        String[] v1Parts = v1.split("[+,_]")[0].split("\\.");
        String[] v2Parts = v2.split("[+,_]")[0].split("\\.");
        int length = Math.max(v1Parts.length, v2Parts.length);
        for(int i = 0; i < length; i++) {
            int v1Part = i < v1Parts.length ?
                    Integer.parseInt(v1Parts[i]) : 0;
            int v2Part = i < v2Parts.length ?
                    Integer.parseInt(v2Parts[i]) : 0;
            if(v1Part < v2Part)
                return -1;
            if(v1Part > v2Part)
                return 1;
        }
        return 0;
    }

    public enum ModLoader {
        FORGE,
        FABRIC
    }

    @ExpectPlatform
    public static ModLoader getModLoader(){
        return (ModLoader) invokePlatform("org.figuramc.figura.utils.PlatformUtilsImpl", "getModLoader", new Class<?>[0]);
    }

    @ExpectPlatform
    public static InputStream loadFileFromRoot(String file) throws FileNotFoundException {
        try {
            return (InputStream) invokePlatform("org.figuramc.figura.utils.PlatformUtilsImpl", "loadFileFromRoot",
                    new Class<?>[]{String.class}, file);
        } catch (IllegalStateException exception) {
            if (exception.getCause() instanceof FileNotFoundException fileNotFoundException) {
                throw fileNotFoundException;
            }
            throw exception;
        }
    }
}
