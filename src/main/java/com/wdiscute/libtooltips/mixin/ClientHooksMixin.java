package com.wdiscute.libtooltips.mixin;

import com.mojang.datafixers.util.Either;
import com.wdiscute.libtooltips.Tooltips;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ClientHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.stream.Stream;

@Mixin(ClientHooks.class)
public abstract class ClientHooksMixin
{
    //splitLine doesn't get the stack, so it is kept here while the tooltip is being gathered
    @Unique
    private static ItemStack libtooltips$stack = ItemStack.EMPTY;

    @Inject(method = "gatherTooltipComponentsFromElements", at = @At("HEAD"))
    private static void libtooltips$keepStack(ItemStack stack, List<Either<FormattedText, TooltipComponent>> elements, int mouseX, int screenWidth, int screenHeight, Font font, CallbackInfoReturnable<List<ClientTooltipComponent>> cir)
    {
        libtooltips$stack = stack;
    }

    @Inject(method = "gatherTooltipComponentsFromElements", at = @At("RETURN"))
    private static void libtooltips$clearStack(ItemStack stack, List<Either<FormattedText, TooltipComponent>> elements, int mouseX, int screenWidth, int screenHeight, Font font, CallbackInfoReturnable<List<ClientTooltipComponent>> cir)
    {
        libtooltips$stack = ItemStack.EMPTY;
    }

    //when one of our tooltip lines that starts with spaces wraps, the wrapped lines get the same spaces in front
    @Inject(method = "splitLine", at = @At("HEAD"), cancellable = true)
    private static void libtooltips$indentWrappedLines(FormattedText text, Font font, int maxWidth, CallbackInfoReturnable<Stream<ClientTooltipComponent>> cir)
    {
        //vanilla tooltips stay vanilla
        if (!Tooltips.hasTooltips(libtooltips$stack)) return;

        cir.setReturnValue(Tooltips.wrapWithIndent(text, font, maxWidth).stream().map(ClientTooltipComponent::create));
    }
}
