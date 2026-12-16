package dev.isxander.mixinconflicthelper.test.injector;

import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Util.class, priority = 1000)
public class InjectMixin {
    @Inject(method = "getMillis", at = @At("HEAD"))
    private static void inject(CallbackInfoReturnable<Long> cir) {
    }
}
