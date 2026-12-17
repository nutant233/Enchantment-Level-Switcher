package net.minecraft.core;

/** VanillaRegistries bootstrap supplies values; runtime datapack tag binding is separate. */
public final class TestTagAccess {

    public static <T> void bind(Holder.Reference<T> holder, net.minecraft.tags.TagKey<T> tag) {
        holder.bindTags(java.util.List.of(tag));
    }

    private TestTagAccess() {}
}
