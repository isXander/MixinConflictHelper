package dev.isxander.mixinconflicthelper.test;

import dev.isxander.mixinconflicthelper.MixinConflictHelper;
import dev.isxander.mixinconflicthelper.utils.Mod;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import org.spongepowered.asm.mixin.Mixins;
import java.util.List;
import java.util.Optional;

public class LaunchTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Mixins.getErrorHandlerClasses().contains("dev.isxander.mixinconflicthelper.ConflictErrorHandler")) {
            throw new AssertionError("The preLaunch entrypoint did not register the conflict handler");
        }
        var injector = new Mod("injector", "Injector Fixture", List.of(), Optional.empty(), Optional.of("https://example.invalid/injector"));
        var overwriter = new Mod("overwriter", "Overwriter Fixture", List.of(), Optional.empty(), Optional.of("https://example.invalid/overwriter"));
        String report = MixinConflictHelper.makeIssueTemplate(injector, overwriter, "Test stack trace");
        for (String expected : List.of("[Injector Fixture](https://example.invalid/injector)",
                "[Overwriter Fixture](https://example.invalid/overwriter)", "Test stack trace",
                "mixin-conflict-helper 1.2.0+26.4", "Minecraft Version: 26.4", "Fabric Loader Version: 0.20.1")) {
            if (!report.contains(expected)) throw new AssertionError("Issue template is missing " + expected);
        }
        try (var world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            context.takeScreenshot("normal-launch");
        }
    }
}
