package dev.isxander.mixinconflicthelper.test.overwriter;

import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

@Mixin(value = Util.class, priority = 2000)
public class OverwriteMixin {
    /**
     * @author Mixin Conflict Helper
     * @reason Deliberately prohibit a second mod from injecting, for the conflict test.
     */
    @Overwrite
    @Final
    public static long getMillis() {
        return System.nanoTime() / 1000000L;
    }
}
