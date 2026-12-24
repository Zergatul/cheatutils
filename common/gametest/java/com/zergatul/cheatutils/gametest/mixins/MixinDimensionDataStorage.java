package com.zergatul.cheatutils.gametest.mixins;

import com.mojang.datafixers.DataFixer;
import com.zergatul.cheatutils.gametest.framework.PathFile;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.File;
import java.io.IOException;

/** java.io.File cannot point to the in-memory file system. */
@Mixin(DimensionDataStorage.class)
public abstract class MixinDimensionDataStorage {

    @Shadow
    @Final
    private DataFixer fixerUpper;

    @Shadow
    protected abstract File getDataFile(String name);

    @Redirect(method = "getDataFile", at = @At(value = "NEW", target = "(Ljava/io/File;Ljava/lang/String;)Ljava/io/File;"))
    private File onCreateFile(File parent, String child) {
        return new PathFile(parent.toPath().resolve(child));
    }

    // Original method opens FileInputStream.
    @Inject(method = "readTagFromDisk", at = @At("HEAD"), cancellable = true)
    private void onReadTag(String name, DataFixTypes type, int version, CallbackInfoReturnable<CompoundTag> info) throws IOException {
        CompoundTag tag = NbtIo.readCompressed(getDataFile(name).toPath(), NbtAccounter.unlimitedHeap());
        info.setReturnValue(type == null ? tag : type.update(fixerUpper, tag, NbtUtils.getDataVersion(tag, 1343), version));
    }
}