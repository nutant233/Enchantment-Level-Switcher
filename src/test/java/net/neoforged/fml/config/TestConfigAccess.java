package net.neoforged.fml.config;

/** Test-only package bridge to NeoForge's sealed loaded-config implementation. */
public final class TestConfigAccess {

    public static IConfigSpec.ILoadedConfig loaded(com.electronwill.nightconfig.core.CommentedConfig config) {
        return new LoadedConfig(config, null, null);
    }

    private TestConfigAccess() {}
}
