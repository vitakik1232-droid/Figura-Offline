package org.figuramc.figura.parsers;

import net.minecraft.nbt.CompoundTag;
import java.util.List;

/** Java 8 compatible result container for a parsed Blockbench model. */
public final class ModelParseResult {
    private final CompoundTag textures;
    private final List<CompoundTag> animationList;
    private final CompoundTag modelNbt;

    public ModelParseResult(CompoundTag textures, List<CompoundTag> animationList, CompoundTag modelNbt) {
        this.textures = textures;
        this.animationList = animationList;
        this.modelNbt = modelNbt;
    }

    public CompoundTag textures() { return textures; }
    public List<CompoundTag> animationList() { return animationList; }
    public CompoundTag modelNbt() { return modelNbt; }
}
