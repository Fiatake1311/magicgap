package com.example.examplemod.ghost;

import com.example.examplemod.ExampleMod;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;

/**
 * Tags used by the Ghost system.
 *
 * <p>By default every hostile monster (anything implementing {@link net.minecraft.world.entity.monster.Enemy})
 * is treated as a Ghost automatically – see {@link GhostClass#isGhostEntity}. This tag lets a
 * datapack add extra, non-hostile entities to the Ghost class without touching code.</p>
 */
public final class ModTags {
    private ModTags() {}

    public static final TagKey<EntityType<?>> GHOST = TagKey.create(
            Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(ExampleMod.MODID, "ghost"));
}
