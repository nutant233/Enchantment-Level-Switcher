package net.neoforged.fml.config;

public final class TestConfigAccess {

    public static IConfigSpec.ILoadedConfig loaded(com.electronwill.nightconfig.core.CommentedConfig config) {
        return new LoadedConfig(config, null, null);
    }
}
