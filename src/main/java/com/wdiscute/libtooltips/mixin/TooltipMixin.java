package com.wdiscute.libtooltips.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.wdiscute.libtooltips.Tooltips;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(Tooltip.class)
public abstract class TooltipMixin
{
    @Shadow
    @Final
    private ItemStack item;

    //item tooltips in slots are widget tooltips that wrap at a fixed 170 pixels without the indent
    @WrapOperation(method = "toCharSequence", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/Tooltip;splitTooltip(Lnet/minecraft/client/Minecraft;Lnet/minecraft/network/chat/Component;)Ljava/util/List;"))
    private List<FormattedCharSequence> libtooltips$wrapItemTooltip(Minecraft minecraft, Component message, Operation<List<FormattedCharSequence>> original)
    {
        if (!Tooltips.hasTooltips(this.item))
            return original.call(minecraft, message);

        //half the screen
        int maxWidth = Math.max(minecraft.getWindow().getGuiScaledWidth() / 2, 200);
        return Tooltips.wrapWithIndent(message, minecraft.font, maxWidth);
    }
}
