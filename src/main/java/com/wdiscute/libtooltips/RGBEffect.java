package com.wdiscute.libtooltips;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import java.awt.*;
import java.util.List;

public class RGBEffect
{
    private static final double WAVELENGTH = 50.0;
    private static final double SPEED = 0.1;

    public static MutableComponent process(String text, ItemStack stack, Entity entity)
    {
        //resolve tags inside the text
        List<MutableComponent> chars = Tooltips.flattenToChars(Tooltips.resolveTagsToComponent(text, stack, entity));

        MutableComponent component = Component.empty();

        double time = System.nanoTime() * 1.0e-9;

        //rgb each letter based on offset
        for (int i = 0; i < chars.size(); i++)
        {
            MutableComponent c = chars.get(i);

            //inner color tags win over this one
            if (c.getStyle().getColor() == null)
                c.setStyle(c.getStyle().withColor(getColorForIndex(i, time)));

            component.append(c);
        }

        return component;
    }

    public static int getColorForIndex(int index, double time)
    {
        //rainbow cycle character count thingy
        float hue = (float) ((time * SPEED + index / WAVELENGTH) % 1.0);
        return Color.HSBtoRGB(hue, 1.0f, 1.0f);
    }
}
