package com.wdiscute.libtooltips;

import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Random;

public class ObfEffect
{
    public static MutableComponent process(String text, ItemStack stack, Entity entity)
    {
        float chance = 0.1f;
        float duration = 0.5f;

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
                if (option.startsWith("chance="))
                    chance = Float.parseFloat(option.substring(7));
                else if (option.startsWith("c="))
                    chance = Float.parseFloat(option.substring(2));
                else if (option.startsWith("duration="))
                    duration = Float.parseFloat(option.substring(9));
                else if (option.startsWith("d="))
                    duration = Float.parseFloat(option.substring(2));
                else
                    readingOptions = false;
            } catch (NumberFormatException e)
            {
                readingOptions = false;
            }

            if (readingOptions)
                remaining = remaining.substring(semi + 1);
        }

        if (duration <= 0)
            duration = 0.05f;

        //text can be a translation key
        if (Language.getInstance().getLanguageData().get(remaining) != null)
            remaining = I18n.get(remaining);

        //resolve tags inside the text
        List<MutableComponent> chars = Tooltips.flattenToChars(Tooltips.resolveTagsToComponent(remaining, stack, entity));

        MutableComponent result = Component.empty();

        double time = System.currentTimeMillis() / 1000.0;

        for (int i = 0; i < chars.size(); i++)
        {
            MutableComponent c = chars.get(i);

            //each char starts its time slots at its own offset so they don't all change at once
            double charOffset = new Random(i * 341873128712L).nextDouble() * duration;
            long slot = (long) Math.floor((time + charOffset) / duration);

            //roll once per char per slot, same roll for the whole slot
            boolean obfuscated = new Random(i * 341873128712L + slot * 132897987541L).nextFloat() < chance;

            //chars already obfuscated by inner tags or codes stay obfuscated
            if (obfuscated)
                c.setStyle(c.getStyle().withObfuscated(true));

            result.append(c);
        }

        return result;
    }
}
