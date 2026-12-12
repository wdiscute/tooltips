package com.wdiscute.libtooltips;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.LiteralContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.apache.commons.lang3.function.TriFunction;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Mod(Tooltips.MOD_ID)
public class Tooltips
{
    public static final String MOD_ID = "libtooltips";

    public Tooltips()
    {
        ModLoadingContext modContainer = ModLoadingContext.get();

        modContainer.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);

        DistExecutor.safeRunWhenOn(Dist.CLIENT,
                () -> Client::init);

        //debug item to test the text processors, only exists in dev
        if (!FMLLoader.isProduction())
        {
            IEventBus eventBus = FMLJavaModLoadingContext.get().getModEventBus();
            DeferredRegister<Item> items = DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);
            RegistryObject<Item> debug = items.register("debug", () -> new Item(new Item.Properties()));
            items.register(eventBus);

            eventBus.addListener((BuildCreativeModeTabContentsEvent o) ->
            {
                if (o.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES)
                    o.accept(debug);
            });
        }
    }

    public static class Client
    {
        public static void init()
        {
            registerProcessor("ltkeybind", KeybindProcessor::process);
            registerProcessor("ltrgb", RGBEffect::process);
            registerProcessor("ltcolor", ColorEffect::process);
            registerProcessor("ltlangkey", LangKey::process);
            registerProcessor("ltbob", BobEffect::process);
            registerProcessor("ltrotate", RotateEffect::process);
            registerProcessor("ltobf", ObfEffect::process);
        }
    }

    @Mod.EventBusSubscriber(modid = MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static class ClientForgeEvents
    {
        @SubscribeEvent
        public static void onItemTooltip(ItemTooltipEvent event)
        {
            modifyItemTooltip(event);
        }
    }

    @Mod.EventBusSubscriber(modid = MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ClientModEvents
    {
        public static final KeyMapping EXPAND = new KeyMapping("key.libtooltips.expand", GLFW.GLFW_KEY_LEFT_SHIFT, "key.category.libtooltips.libtooltips");

        @SubscribeEvent
        public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event)
        {
            event.register(EXPAND);
        }
    }

    /**
     * Implement this interface if you wish your item to have tooltips without requiring translation keys or data components
     */
    public interface ItemTooltip
    {
        List<String> getAlwaysTooltips(ItemStack stack);

        List<String> getShiftTooltips(ItemStack stack);
    }

    private static final Pattern OPEN_TAG_PATTERN = Pattern.compile("<([a-zA-Z0-9_]+)>");

    private static final Map<String, TriFunction<String, ItemStack, Entity, MutableComponent>> PROCESSORS = new ConcurrentHashMap<>();

    public static void registerProcessor(String tag, TriFunction<String, ItemStack, Entity, MutableComponent> processor)
    {
        PROCESSORS.put(tag.toLowerCase(), processor);
    }

    public static boolean hasTags(String input)
    {
        Matcher matcher = OPEN_TAG_PATTERN.matcher(input);

        while (matcher.find())
        {
            String tag = matcher.group(1);
            var processor = PROCESSORS.get(tag.toLowerCase());

            if (processor != null && findClosingTag(input, tag, matcher.end()) != -1)
                return true;
        }

        return false;
    }

    /**
     * Returns the index of the closing tag that matches an opening tag ending at {@code from},
     * skipping over tags with the same name nested inside it. Returns -1 if it is never closed.
     */
    public static int findClosingTag(String input, String tag, int from)
    {
        String open = "<" + tag + ">";
        String close = "</" + tag + ">";
        int depth = 1;
        int i = from;

        while (i < input.length())
        {
            if (input.startsWith(open, i))
            {
                depth++;
                i += open.length();
            }
            else if (input.startsWith(close, i))
            {
                depth--;
                if (depth == 0) return i;
                i += close.length();
            }
            else
            {
                i++;
            }
        }

        return -1;
    }

    public static MutableComponent resolveTagsToComponentFromTranslationKey(String translationKey, @Nullable ItemStack stack, @Nullable Entity entity)
    {
        return resolveTagsToComponent(I18n.get(translationKey), stack, entity);
    }

    public static MutableComponent resolveTagsToComponentFromTranslationKey(String translationKey)
    {
        return resolveTagsToComponent(I18n.get(translationKey), null, null);
    }

    public static MutableComponent resolveTagsToComponent(String input)
    {
        return resolveTagsToComponent(input, null, null);
    }

    /**
     * Resolves the input string into its tags and passes each tag's content to the respective processor.
     * Processors are expected to resolve tags inside their own content, so tags can be nested.
     * Returns a MutableComponent with all the tags resolved into subcomponents
     */
    public static MutableComponent resolveTagsToComponent(String input, @Nullable ItemStack stack, @Nullable Entity entity)
    {
        MutableComponent result = Component.empty();

        Matcher matcher = OPEN_TAG_PATTERN.matcher(input);

        //style from vanilla formatting codes, carries over to the text and tags after it
        Style style = Style.EMPTY;

        int lastEnd = 0;
        int searchFrom = 0;

        while (searchFrom < input.length() && matcher.find(searchFrom))
        {
            String tag = matcher.group(1);
            var processor = PROCESSORS.get(tag.toLowerCase());
            int close = -1;
            if (processor != null)
                close = findClosingTag(input, tag, matcher.end());

            //unknown or unclosed tag, keep it as text and look for tags after it
            if (close == -1)
            {
                searchFrom = matcher.end();
                continue;
            }

            //text before the tag
            if (matcher.start() > lastEnd)
                style = appendFormatted(result, input.substring(lastEnd, matcher.start()), style);

            //tag content, the processor resolves any tags inside it
            //formatting code style before the tag only applies to what the processor didn't style itself
            String content = input.substring(matcher.end(), close);
            result.append(Component.empty().withStyle(style).append(processor.apply(content, stack, entity)));

            lastEnd = close + tag.length() + 3;
            searchFrom = lastEnd;
        }

        //text after the last tag
        if (lastEnd < input.length())
            appendFormatted(result, input.substring(lastEnd), style);

        return result;
    }

    /**
     * Appends text to the result, turning vanilla formatting codes (section sign) into styles so they survive
     * processors that split text per character. Returns the style active at the end of the text.
     */
    private static Style appendFormatted(MutableComponent result, String text, Style style)
    {
        StringBuilder current = new StringBuilder();

        for (int i = 0; i < text.length(); i++)
        {
            char c = text.charAt(i);

            //normal character
            if (c != ChatFormatting.PREFIX_CODE)
            {
                current.append(c);
                continue;
            }

            //text so far keeps the old style
            if (!current.isEmpty())
                result.append(Component.literal(current.toString()).withStyle(style));
            current.setLength(0);

            //code prefix at the very end does nothing, same as vanilla
            if (i + 1 >= text.length()) return style;

            //prefix and its code are removed, unknown codes too
            ChatFormatting format = ChatFormatting.getByCode(text.charAt(i + 1));
            if (format == ChatFormatting.RESET)
                style = Style.EMPTY;
            else if (format != null)
                style = style.applyLegacyFormat(format);

            i++;
        }

        if (!current.isEmpty())
            result.append(Component.literal(current.toString()).withStyle(style));

        return style;
    }

    /**
     * Splits a resolved component into one component per character, each keeping the style it inherits.
     * Used by processors that style every character on its own (rgb, color, motion).
     */
    public static List<MutableComponent> flattenToChars(Component component)
    {
        List<MutableComponent> out = new ArrayList<>();
        flatten(component, Style.EMPTY, out);
        return out;
    }

    private static void flatten(Component component, Style parentStyle, List<MutableComponent> out)
    {
        Style style = component.getStyle().applyTo(parentStyle);

        //plain text gets split per character, anything else (translatable, keybind) is kept whole
        if (component.getContents() instanceof LiteralContents literal)
        {
            String text = literal.text();
            for (int i = 0; i < text.length(); i++)
                out.add(Component.literal(String.valueOf(text.charAt(i))).withStyle(style));
        }
        else if (component.getContents() != ComponentContents.EMPTY)
        {
            out.add(MutableComponent.create(component.getContents()).withStyle(style));
        }

        for (Component sibling : component.getSiblings())
            flatten(sibling, style, out);
    }

    public static void modifyItemTooltip(ItemTooltipEvent event)
    {
        if (!Config.ENABLE_TOOLTIPS.get()) return;

        List<Component> tooltipComponents = event.getToolTip();
        ItemStack stack = event.getItemStack();

        ResourceLocation rl = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String namespace = rl.getNamespace();
        String path = rl.getPath();
        String baseTooltip = "tooltip." + namespace + "." + path;
        String baseTooltipNoShift = "tooltip.always." + namespace + "." + path;
        StringBuilder spaces = new StringBuilder().append(" ".repeat(Math.max(0, Config.SPACES_BEFORE_TOOLTIP.get())));

        List<String> interfaceShift;
        List<String> interfaceAlways;
        if (stack.getItem() instanceof ItemTooltip it)
        {
            interfaceShift = it.getShiftTooltips(stack);
            interfaceAlways = it.getAlwaysTooltips(stack);
        }
        else
        {
            interfaceShift = List.of();
            interfaceAlways = List.of();
        }

        //always tooltips
        if (I18n.exists(baseTooltipNoShift + ".0") || !interfaceAlways.isEmpty())
        {
            //add tooltips from data component
            //for (String string : compAlways)
            //    tooltipComponents.add(Component.literal(spaces.toString())
            //            .append(resolveTagsToComponentFromTranslationKey(string, stack, event.getEntity()).withStyle(Style.EMPTY.withColor(Config.getDefaultColor()))));

            //add tooltips from interface
            if (stack.getItem() instanceof ItemTooltip it)
                for (String string : it.getAlwaysTooltips(stack))
                    tooltipComponents.add(Component.literal(spaces.toString()).append(resolveTagsToComponentFromTranslationKey(string, stack, event.getEntity()).withStyle(Style.EMPTY.withColor(Config.getDefaultColor()))));

            //add tooltips from translation keys
            for (int i = 0; i < 100; i++)
            {
                //break if tooltip doesn't exist
                if (!I18n.exists(baseTooltipNoShift + "." + i))
                    break;

                //break if tooltip is "hide"
                if (I18n.get(baseTooltipNoShift + "." + i).equals("hide"))
                    break;

                tooltipComponents.add(Component.literal(spaces.toString()).append(resolveTagsToComponentFromTranslationKey(baseTooltipNoShift + "." + i, stack, event.getEntity()).withStyle(Style.EMPTY.withColor(Config.getDefaultColor()))));
            }
        }

        //shift tooltips
        if (I18n.exists(baseTooltip + ".0") || !interfaceShift.isEmpty())
        {
            int value = ClientModEvents.EXPAND.getKey().getValue();
            boolean shift = value != -1 && InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), value);
            if (shift)
            {
                if (Config.SHOW_SHIFT_HINT.get())
                    tooltipComponents.add(resolveTagsToComponentFromTranslationKey("tooltip.libtooltips.generic.shift_down"));

                if (Config.LINE_BEFORE.get())
                    tooltipComponents.add(Component.translatable("tooltip.libtooltips.generic.empty"));

                //add tooltips from data component
                //for (String string : compShift)
                //    tooltipComponents.add(Component.literal(spaces.toString())
                //            .append(resolveTagsToComponentFromTranslationKey(string, stack, event.getEntity()).withStyle(Style.EMPTY.withColor(Config.getDefaultColor()))));

                //add tooltips from interface
                if (stack.getItem() instanceof ItemTooltip it)
                    for (String string : it.getShiftTooltips(stack))
                        tooltipComponents.add(Component.literal(spaces.toString()).append(resolveTagsToComponentFromTranslationKey(string, stack, event.getEntity()).withStyle(Style.EMPTY.withColor(Config.getDefaultColor()))));

                //add tooltips from translation keys
                for (int i = 0; i < 100; i++)
                {
                    //break if tooltip doesn't exist
                    if (!I18n.exists(baseTooltip + "." + i))
                        break;

                    //break if tooltip is "hide"
                    if (I18n.get(baseTooltip + "." + i).equals("hide"))
                        break;

                    tooltipComponents.add(Component.literal(spaces.toString()).append(
                            resolveTagsToComponentFromTranslationKey(baseTooltip + "." + i, stack, event.getEntity()).withStyle(Style.EMPTY.withColor(Config.getDefaultColor()))));
                }

                if (Config.LINE_AFTER.get())
                    tooltipComponents.add(Component.translatable("tooltip.libtooltips.generic.empty"));
            }
            else if (Config.SHOW_SHIFT_HINT.get())
            {
                tooltipComponents.add(resolveTagsToComponentFromTranslationKey("tooltip.libtooltips.generic.shift_up"));
            }
        }
    }

    public static class Config
    {
        private static final ForgeConfigSpec.Builder BUILDER_CLIENT = new ForgeConfigSpec.Builder();

        public static final ForgeConfigSpec.BooleanValue ENABLE_TOOLTIPS = BUILDER_CLIENT
                .translation("libtooltips.configuration.enable_tooltips")
                .define("enable_tooltips", true);

        public static final ForgeConfigSpec.BooleanValue SHOW_SHIFT_HINT = BUILDER_CLIENT
                .translation("libtooltips.configuration.show_shift_hint")
                .define("show_shift_hint", true);

        public static final ForgeConfigSpec.BooleanValue LINE_BEFORE = BUILDER_CLIENT
                .translation("libtooltips.configuration.line_before")
                .define("line_before", false);

        public static final ForgeConfigSpec.BooleanValue LINE_AFTER = BUILDER_CLIENT
                .translation("libtooltips.configuration.line_after")
                .define("line_after", false);

        public static final ForgeConfigSpec.ConfigValue<String> DEFAULT_COLOR = BUILDER_CLIENT
                .translation("libtooltips.configuration.default_color")
                .define("default_color", "777777", o -> o instanceof String hex && isHexColor(hex));

        public static final ForgeConfigSpec.IntValue SPACES_BEFORE_TOOLTIP = BUILDER_CLIENT
                .translation("libtooltips.configuration.spaces_before_tooltip")
                .defineInRange("spaces_before_tooltip", 2, 0, 10);

        static final ForgeConfigSpec SPEC = BUILDER_CLIENT.build();

        //hex color like 777777 or #777777
        public static boolean isHexColor(String hex)
        {
            if (hex.startsWith("#"))
                hex = hex.substring(1);

            if (hex.length() != 6) return false;

            for (char c : hex.toCharArray())
                if (Character.digit(c, 16) == -1) return false;

            return true;
        }

        public static int getDefaultColor()
        {
            String hex = DEFAULT_COLOR.get();
            if (hex.startsWith("#"))
                hex = hex.substring(1);

            return Integer.parseInt(hex, 16);
        }
    }
}
