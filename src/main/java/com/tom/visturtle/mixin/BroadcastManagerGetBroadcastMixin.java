package com.tom.visturtle.mixin;

import java.util.UUID;
import com.tom.visturtle.CameraManager;
import net.mehvahdjukaar.vista.common.BroadcastManager;
import net.mehvahdjukaar.vista.common.cassette.IBroadcastProvider;
import net.mehvahdjukaar.vista.common.view_finder.ViewFinderBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BroadcastManager.class)
public abstract class BroadcastManagerGetBroadcastMixin {

    @Inject(method = "getBroadcast", at = @At("HEAD"), cancellable = true, require = 1, remap = false)
    private void ccturtlesvista$getTurtleBroadcast(UUID feedId, boolean clientSide,
                                              CallbackInfoReturnable<IBroadcastProvider> cir) {
        ViewFinderBlockEntity vf = CameraManager.broadcastFor(feedId, clientSide);
        if (vf != null) {
            cir.setReturnValue(vf);
        }
    }
}
