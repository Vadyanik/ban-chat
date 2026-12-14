package ban.chat.mixin;

import ban.chat.Voice;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "de.maxhenkel.voicechat.net.ClientServerChannel", remap = false)
abstract class VoiceGroupResponseMixin {
  @Inject(method = "onClientPacket", at = @At("RETURN"), remap = false)
  private void banChat$recordGroupResponse(
      LocalPlayer player, @Coerce Object packet, CallbackInfo callback) {
    if (Voice.isGroupResponse(packet)) {
      Minecraft.getInstance().execute(() -> Voice.onGroupResponse(packet));
    }
  }
}
