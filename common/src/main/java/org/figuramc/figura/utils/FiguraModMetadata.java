package org.figuramc.figura.utils;

import dev.architectury.injectables.annotations.ExpectPlatform;

public abstract class FiguraModMetadata {
    private final String modId;
    protected FiguraModMetadata(String modID) {
        this.modId = modID;
    }

    public abstract String getCustomValueAsString(String key);
    public abstract Number getCustomValueAsNumber(String key);
    public abstract Boolean getCustomValueAsBoolean(String key);
    public abstract Object getCustomValueAsObject(String key);

    public abstract Version getModVersion();

    public String getModId() {
        return this.modId;
    }
    @ExpectPlatform
    public static FiguraModMetadata getMetadataForMod(String modID) {
        // Architectury's development launcher does not run the platform
        // ExpectPlatform transform for source-set merged NeoForge classes.
        // Keep this fallback opt-in; production loaders use their native metadata.
        if (Boolean.getBoolean("figura.standalone_testing")) {
            return new FiguraModMetadata(modID) {
                private final java.util.Map<String, Object> values =
                        java.util.Map.of("assets_version", "v2");

                @Override
                public String getCustomValueAsString(String key) {
                    Object value = values.get(key);
                    return value == null ? "" : value.toString();
                }

                @Override
                public Number getCustomValueAsNumber(String key) {
                    Object value = values.get(key);
                    return value instanceof Number number ? number : 0;
                }

                @Override
                public Boolean getCustomValueAsBoolean(String key) {
                    Object value = values.get(key);
                    return value instanceof Boolean bool ? bool : false;
                }

                @Override
                public Object getCustomValueAsObject(String key) {
                    return values.get(key);
                }

                @Override
                public Version getModVersion() {
                    return new Version("0.1.6+26.3");
                }
            };
        }
        throw new AssertionError();
    }
}
