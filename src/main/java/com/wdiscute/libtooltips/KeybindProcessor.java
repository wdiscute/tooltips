package com.wdiscute.libtooltips;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.List;

public class KeybindProcessor
{
    public static MutableComponent process(String text, ItemStack stack, Entity entity)
    {
        String keybind = "";
        String textToAdd = text;

        int semi = text.indexOf(';');
        int lastSemi = text.lastIndexOf(';');

        //keybind=name;text
        if (semi != -1 && text.startsWith("keybind="))
        {
            keybind = text.substring(8, semi);
            textToAdd = text.substring(semi + 1);
        }
        //text;keybind=name
        else if (lastSemi != -1 && text.startsWith("keybind=", lastSemi + 1))
        {
            keybind = text.substring(lastSemi + 9);
            textToAdd = text.substring(0, lastSemi);
        }

        //no keybind, text can be a translation key
        if (keybind.isEmpty() && Language.getInstance().getLanguageData().get(text) != null)
            return Tooltips.resolveTagsToComponent(I18n.get(text), stack, entity);

        if (keybind.isEmpty())
            return Tooltips.resolveTagsToComponent(textToAdd, stack, entity);

        String finalKeybind = keybind;
        List<KeyMapping> list = Arrays.stream(Minecraft.getInstance().options.keyMappings)
                .filter(o -> finalKeybind.equals(o.getName())).toList();

        //key name is resolved together with the text so formatting codes before it apply to it
        if (list.isEmpty())
            return Tooltips.resolveTagsToComponent(textToAdd + Component.translatable(keybind).getString(), stack, entity);

        String maybeLeftShift = list.get(0).getKey().getDisplayName().getString();
        if(maybeLeftShift.equals("Left Shift")) maybeLeftShift = "Shift";
        return Tooltips.resolveTagsToComponent(textToAdd + maybeLeftShift, stack, entity);
    }
}
