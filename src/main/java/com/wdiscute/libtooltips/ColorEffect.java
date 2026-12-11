package com.wdiscute.libtooltips;

import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class ColorEffect
{
    public static MutableComponent process(String text, ItemStack stack, Entity entity)
    {
        List<Integer> colors = new ArrayList<>();

        float phase = 1f;
        float waveDuration = 10f;
        boolean uniform = false;

        String remaining = text;
        boolean readingOptions = true;
        while (readingOptions)
        {
            int semi = remaining.indexOf(';');
            String option = "";
            if (semi != -1)
                option = remaining.substring(0, semi);

            try
            {
                if (option.startsWith("uniform"))
                    uniform = true;
                else if (option.startsWith("wave="))
                    waveDuration = Float.parseFloat(option.substring(5));
                else if (option.startsWith("w="))
                    waveDuration = Float.parseFloat(option.substring(2));
                else if (option.startsWith("phase="))
                    phase = Float.parseFloat(option.substring(6));
                else if (option.startsWith("p="))
                    phase = Float.parseFloat(option.substring(2));
                else if (option.startsWith("color="))
                    colors.add((int) Long.parseLong(option.substring(6), 16));
                else if (option.startsWith("c="))
                    colors.add((int) Long.parseLong(option.substring(2), 16));
                else
                    readingOptions = false;
            } catch (NumberFormatException e)
            {
                readingOptions = false;
            }

            if (readingOptions)
                remaining = remaining.substring(semi + 1);
        }

        //text can be a translation key
        if (Language.getInstance().getLanguageData().get(remaining) != null)
            remaining = I18n.get(remaining);

        //resolve tags inside the text
        MutableComponent resolved = Tooltips.resolveTagsToComponent(remaining, stack, entity);

        if (colors.isEmpty())
            return resolved;

        List<MutableComponent> chars = Tooltips.flattenToChars(resolved);

        MutableComponent result = Component.empty();

        int length = chars.size();

        for (int i = 0; i < length; i++)
        {
            double offset = length == 1 ? 0 : phase * i / (length - 1);
            MutableComponent c = chars.get(i);

            //inner color tags win over this one
            if (c.getStyle().getColor() == null)
                c.setStyle(c.getStyle().withColor(getColor(colors, uniform ? 0 : offset, waveDuration)));

            result.append(c);
        }

        return result;
    }

    private static int getColor(List<Integer> colors, double offset, float duration)
    {
        if (colors.size() == 1)
            return colors.get(0);

        double time = System.currentTimeMillis() / 1000.0;

        double progress = ((time + offset) / duration) * colors.size();

        int index = (int) Math.floor(progress) % colors.size();
        int nextIndex = (index + 1) % colors.size();

        float t = (float) (progress - Math.floor(progress));

        return lerpColor(colors.get(index), colors.get(nextIndex), t);
    }

    // ChatGPT code. I am NOT doing bit shifting out of my own will.
    private static int lerpColor(int c1, int c2, float t)
    {
        int a1 = (c1 >>> 24) & 0xFF;
        int r1 = (c1 >>> 16) & 0xFF;
        int g1 = (c1 >>> 8) & 0xFF;
        int b1 = c1 & 0xFF;

        int a2 = (c2 >>> 24) & 0xFF;
        int r2 = (c2 >>> 16) & 0xFF;
        int g2 = (c2 >>> 8) & 0xFF;
        int b2 = c2 & 0xFF;

        int a = (int) (a1 + (a2 - a1) * t);
        int r = (int) (r1 + (r2 - r1) * t);
        int g = (int) (g1 + (g2 - g1) * t);
        int b = (int) (b1 + (b2 - b1) * t);

        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
