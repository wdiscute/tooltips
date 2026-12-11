package com.wdiscute.libtooltips.mixin;

import com.wdiscute.libtooltips.MotionEffect;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTextTooltip;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientTextTooltip.class)
public abstract class ClientTextTooltipMixin
{
    @Shadow
    @Final
    private FormattedCharSequence text;

    //fall back to vanilla text when no motion effects are present
    //translation key can only carry one motion effect at a time (similar to existing api)
    @Inject(method = "extractText", at = @At("HEAD"), cancellable = true)
    private void libtooltips$renderMotion(GuiGraphicsExtractor graphics, Font font, int x, int y, CallbackInfo ci)
    {
        if (!MotionEffect.hasMotion(this.text))
            return;

        ci.cancel();

        double time = System.currentTimeMillis() / 1000.0;
        float[] cursorX = {x};

        this.text.accept((index, style, codePoint) ->
        {
            MotionEffect.Entry entry = MotionEffect.parse(style.getInsertion());

            FormattedCharSequence single = FormattedCharSequence.codepoint(codePoint, style);
            //advance by true width, avoids the extra spacing that occurs from drawing whole strings and results in failure to wrap
            float advance = font.width(single);

            graphics.pose().pushMatrix();
            graphics.pose().translate(cursorX[0], y);

            if (entry != null)
            {
                double diff = entry.amplitude() * Math.sin(2 * Math.PI * ((time + entry.offset()) / entry.wave()));
                if (entry.type() == MotionEffect.Type.ROTATE)
                {
                    float pivotX = advance / 2f;

                    graphics.pose().translate(pivotX, 0);
                    graphics.pose().rotate((float) Math.toRadians(diff));
                    graphics.pose().translate(-pivotX, 0);
                }
                else
                {
                    graphics.pose().translate(0, (float) diff);
                }
            }

            graphics.text(font, single, 0, 0, -1, true);
            graphics.pose().popMatrix();
            cursorX[0] += advance;

            return true;
        });
    }
}
