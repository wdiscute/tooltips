package com.wdiscute.libtooltips.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraftforge.client.ForgeHooksClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

@Mixin(value = ForgeHooksClient.class, remap = false)
public abstract class ForgeHooksClientMixin
{
    //when a tooltip line that starts with spaces wraps, the wrapped lines get the same spaces in front
    @Inject(method = "splitLine", at = @At("HEAD"), cancellable = true, remap = false)
    private static void libtooltips$indentWrappedLines(FormattedText text, Font font, int maxWidth, CallbackInfoReturnable<Stream<ClientTooltipComponent>> cir)
    {
        String plain = text.getString();

        int spaces = 0;
        while (spaces < plain.length() && plain.charAt(spaces) == ' ')
            spaces++;

        //no indent or only spaces, leave it to vanilla
        if (spaces == 0) return;
        if (spaces == plain.length()) return;

        String indent = " ".repeat(spaces);
        int indentWidth = font.width(indent);

        //indent too wide to leave room for text
        if (indentWidth * 2 > maxWidth) return;

        //copy the line without its leading spaces, keeping every part's style
        List<FormattedText> parts = new ArrayList<>();
        int[] toSkip = {spaces};
        text.visit((style, contents) ->
        {
            String part = contents;
            while (toSkip[0] > 0 && !part.isEmpty() && part.charAt(0) == ' ')
            {
                part = part.substring(1);
                toSkip[0]--;
            }

            if (!part.isEmpty())
                parts.add(FormattedText.of(part, style));

            return Optional.empty();
        }, Style.EMPTY);

        //wrap the text in the space left after the indent, then put the indent back on every line
        List<FormattedText> lines = font.getSplitter().splitLines(FormattedText.composite(parts), maxWidth - indentWidth, Style.EMPTY);
        List<FormattedText> indented = new ArrayList<>();
        for (FormattedText line : lines)
            indented.add(FormattedText.composite(FormattedText.of(indent), line));

        cir.setReturnValue(Language.getInstance().getVisualOrder(indented).stream().map(ClientTooltipComponent::create));
    }
}
