package ban.chat.mixin;

import ban.chat.Voice;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "de.maxhenkel.voicechat.net.ClientServerNetManager", remap = false)
abstract class VoiceGroupRequestMixin {
  @Inject(method = "sendToServer", at = @At("RETURN"), remap = false)
  private static void banChat$recordGroupRequest(@Coerce Object packet, CallbackInfo callback) {
    Voice.onGroupRequest(packet);
  }
}
