package com.wdiscute.libtooltips;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.serialization.Codec;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.apache.commons.lang3.function.TriFunction;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Mod(Tooltips.MOD_ID)
public class Tooltips
{
    public static final String MOD_ID = "libtooltips";

    public Tooltips(IEventBus eventBus, ModContainer modContainer)
    {
        DATA_COMPONENT_TYPES.register(eventBus);
        NeoForge.EVENT_BUS.addListener(Tooltips::modifyItemTooltip);
        modContainer.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);

        //debug item to test the text processors, only exists in dev
        if (!FMLLoader.getCurrent().isProduction())
        {
            DeferredRegister.Items items = DeferredRegister.createItems(MOD_ID);
            DeferredItem<Item> debug = items.registerSimpleItem("debug");
            items.register(eventBus);

            eventBus.addListener(BuildCreativeModeTabContentsEvent.class, o ->
            {
                if (o.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES)
                    o.accept(debug);
            });
        }
    }

    @Mod(value = MOD_ID, dist = Dist.CLIENT)
    public static class Client
    {
        public static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Identifier.fromNamespaceAndPath("libtooltips", "libtooltips"));
        public static final KeyMapping EXPAND = new KeyMapping("key.libtooltips.expand", InputConstants.KEY_LSHIFT, CATEGORY);

        public Client(ModContainer modContainer, IEventBus bus)
        {
            modContainer.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);

            bus.addListener(Client::registerKeybinds);

            registerProcessor("ltkeybind", KeybindProcessor::process);
            registerProcessor("ltrgb", RGBEffect::process);
            registerProcessor("ltcolor", ColorEffect::process);
            registerProcessor("ltlangkey", LangKey::process);
            registerProcessor("ltbob", BobEffect::process);
            registerProcessor("ltrotate", RotateEffect::process);
            registerProcessor("ltobf", ObfEffect::process);
        }

        public static void registerKeybinds(RegisterKeyMappingsEvent event)
        {
            event.register(Client.EXPAND);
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

    /**
     * Adding these data components to an ItemStack will display the tooltips
     */
    public static final DeferredRegister<DataComponentType<?>> DATA_COMPONENT_TYPES = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Tooltips.MOD_ID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<String>>> TOOLTIP_SHIFT = DATA_COMPONENT_TYPES
            .register("tooltip_shift", () -> new DataComponentType.Builder<List<String>>().persistent(Codec.STRING.listOf()).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<String>>> TOOLTIP_ALWAYS = DATA_COMPONENT_TYPES
            .register("tooltip_always", () -> new DataComponentType.Builder<List<String>>().persistent(Codec.STRING.listOf()).build());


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
        if (component.getContents() instanceof PlainTextContents plain)
        {
            String text = plain.text();
            for (int i = 0; i < text.length(); i++)
                out.add(Component.literal(String.valueOf(text.charAt(i))).withStyle(style));
        }
        else
        {
            out.add(MutableComponent.create(component.getContents()).withStyle(style));
        }

        for (Component sibling : component.getSiblings())
            flatten(sibling, style, out);
    }

    /**
     * Whether this library adds tooltips to the stack, so wrapping is only changed for those tooltips and vanilla ones stay as they are.
     */
    public static boolean hasTooltips(ItemStack stack)
    {
        if (stack.isEmpty()) return false;
        if (!Config.ENABLE_TOOLTIPS.get()) return false;

        //data components
        if (!stack.getOrDefault(TOOLTIP_ALWAYS, List.of()).isEmpty()) return true;
        if (!stack.getOrDefault(TOOLTIP_SHIFT, List.of()).isEmpty()) return true;

        //interface
        if (stack.getItem() instanceof ItemTooltip it)
        {
            if (!it.getAlwaysTooltips(stack).isEmpty()) return true;
            if (!it.getShiftTooltips(stack).isEmpty()) return true;
        }

        //translation keys
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String base = id.getNamespace() + "." + id.getPath();
        if (Language.getInstance().getLanguageData().get("tooltip.always." + base + ".0") != null) return true;
        return Language.getInstance().getLanguageData().get("tooltip." + base + ".0") != null;
    }

    private record TextPart(String text, Style style) {}

    /**
     * Wraps text to maxWidth like Font.split, but a line that starts with spaces keeps that indent on its wrapped lines.
     * Newlines split the text into separate lines first, each keeping its own indent.
     */
    public static List<FormattedCharSequence> wrapWithIndent(FormattedText text, Font font, int maxWidth)
    {
        //split into lines at newlines, keeping every part's style
        List<List<TextPart>> lines = new ArrayList<>();
        lines.add(new ArrayList<>());

        text.visitUnbounded((style, contents) ->
        {
            String[] pieces = contents.split("\n", -1);
            for (int i = 0; i < pieces.length; i++)
            {
                //every newline starts a new line
                if (i > 0)
                    lines.add(new ArrayList<>());

                if (!pieces[i].isEmpty())
                    lines.getLast().add(new TextPart(pieces[i], style));
            }

            return Optional.empty();
        }, Style.EMPTY);

        List<FormattedText> wrapped = new ArrayList<>();
        for (List<TextPart> line : lines)
            wrapped.addAll(wrapLineWithIndent(line, font, maxWidth));

        return Language.getInstance().getVisualOrder(wrapped);
    }

    private static List<FormattedText> wrapLineWithIndent(List<TextPart> parts, Font font, int maxWidth)
    {
        StringBuilder plain = new StringBuilder();
        List<FormattedText> whole = new ArrayList<>();
        for (TextPart part : parts)
        {
            plain.append(part.text());
            whole.add(FormattedText.of(part.text(), part.style()));
        }

        //empty lines stay as one empty line, the splitter would drop them
        if (plain.isEmpty()) return List.of(FormattedText.EMPTY);

        int spaces = 0;
        while (spaces < plain.length() && plain.charAt(spaces) == ' ')
            spaces++;

        String indent = " ".repeat(spaces);
        int indentWidth = font.width(indent);

        //no indent, only spaces, or an indent too wide to leave room for text, wrap normally
        if (spaces == 0) return font.getSplitter().splitLines(FormattedText.composite(whole), maxWidth, Style.EMPTY);
        if (spaces == plain.length()) return font.getSplitter().splitLines(FormattedText.composite(whole), maxWidth, Style.EMPTY);
        if (indentWidth * 2 > maxWidth) return font.getSplitter().splitLines(FormattedText.composite(whole), maxWidth, Style.EMPTY);

        //copy the line without its leading spaces
        List<FormattedText> trimmed = new ArrayList<>();
        int toSkip = spaces;
        for (TextPart part : parts)
        {
            int cut = Math.min(toSkip, part.text().length());
            toSkip -= cut;

            if (cut < part.text().length())
                trimmed.add(FormattedText.of(part.text().substring(cut), part.style()));
        }

        //wrap the text in the space left after the indent, then put the indent back on every line
        List<FormattedText> indented = new ArrayList<>();
        for (FormattedText line : font.getSplitter().splitLines(FormattedText.composite(trimmed), maxWidth - indentWidth, Style.EMPTY))
            indented.add(FormattedText.composite(FormattedText.of(indent), line));

        return indented;
    }

    /**
     * Handles all the logic related to applying tooltips to the description of an ItemStack when hovering it.
     */
    public static void modifyItemTooltip(ItemTooltipEvent event)
    {
        if (!FMLLoader.getCurrent().getDist().isClient())
            return;

        if (!Config.ENABLE_TOOLTIPS.get())
            return;

        List<Component> tooltipComponents = event.getToolTip();
        ItemStack stack = event.getItemStack();

        Identifier rl = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String namespace = rl.getNamespace();
        String path = rl.getPath();
        String baseTooltip = "tooltip." + namespace + "." + path;
        String baseTooltipNoShift = "tooltip.always." + namespace + "." + path;
        StringBuilder spaces = new StringBuilder().repeat(" ", Config.SPACES_BEFORE_TOOLTIP.get());

        List<String> compAlways = stack.getOrDefault(TOOLTIP_ALWAYS, List.of());
        List<String> compShift = stack.getOrDefault(TOOLTIP_SHIFT, List.of());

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
        if (Language.getInstance().getLanguageData().get(baseTooltipNoShift + ".0") != null || !compAlways.isEmpty() || !interfaceAlways.isEmpty())
        {
            //add tooltips from data component
            for (String string : compAlways)
                tooltipComponents.add(Component.literal(spaces.toString())
                        .append(resolveTagsToComponentFromTranslationKey(string, stack, event.getEntity()).withStyle(Style.EMPTY.withColor(Config.getDefaultColor()))));

            //add tooltips from interface
            if (stack.getItem() instanceof ItemTooltip it)
                for (String string : it.getAlwaysTooltips(stack))
                    tooltipComponents.add(Component.literal(spaces.toString()).append(resolveTagsToComponentFromTranslationKey(string, stack, event.getEntity()).withStyle(Style.EMPTY.withColor(Config.getDefaultColor()))));

            //add tooltips from translation keys
            for (int i = 0; i < 100; i++)
            {
                //break if tooltip doesn't exist
                if (Language.getInstance().getLanguageData().get(baseTooltipNoShift + "." + i) == null)
                    break;

                //break if tooltip is "hide"
                if (I18n.get(baseTooltipNoShift + "." + i).equals("hide"))
                    break;

                tooltipComponents.add(Component.literal(spaces.toString()).append(resolveTagsToComponentFromTranslationKey(baseTooltipNoShift + "." + i, stack, event.getEntity()).withStyle(Style.EMPTY.withColor(Config.getDefaultColor()))));
            }
        }

        //shift tooltips
        if (Language.getInstance().getLanguageData().get(baseTooltip + ".0") != null || !compShift.isEmpty() || !interfaceShift.isEmpty())
        {
            InputConstants.Key key = Client.EXPAND.getKey();
            int value = key.getValue();
            boolean shift = value != -1 && InputConstants.isKeyDown(value);
            if (shift)
            {
                if (Config.SHOW_SHIFT_HINT.getAsBoolean())
                    tooltipComponents.add(resolveTagsToComponentFromTranslationKey("tooltip.libtooltips.generic.shift_down"));

                if (Config.LINE_BEFORE.getAsBoolean())
                    tooltipComponents.add(Component.translatable("tooltip.libtooltips.generic.empty"));

                //add tooltips from data component
                for (String string : compShift)
                    tooltipComponents.add(Component.literal(spaces.toString())
                            .append(resolveTagsToComponentFromTranslationKey(string, stack, event.getEntity()).withStyle(Style.EMPTY.withColor(Config.getDefaultColor()))));

                //add tooltips from interface
                if (stack.getItem() instanceof ItemTooltip it)
                    for (String string : it.getShiftTooltips(stack))
                        tooltipComponents.add(Component.literal(spaces.toString()).append(resolveTagsToComponentFromTranslationKey(string, stack, event.getEntity()).withStyle(Style.EMPTY.withColor(Config.getDefaultColor()))));

                //add tooltips from translation keys
                for (int i = 0; i < 100; i++)
                {
                    //break if tooltip doesn't exist
                    if (Language.getInstance().getLanguageData().get(baseTooltip + "." + i) == null)
                        break;

                    //break if tooltip is "hide"
                    if (I18n.get(baseTooltip + "." + i).equals("hide"))
                        break;

                    tooltipComponents.add(Component.literal(spaces.toString()).append(
                            resolveTagsToComponentFromTranslationKey(baseTooltip + "." + i, stack, event.getEntity()).withStyle(Style.EMPTY.withColor(Config.getDefaultColor()))));
                }

                if (Config.LINE_AFTER.getAsBoolean())
                    tooltipComponents.add(Component.translatable("tooltip.libtooltips.generic.empty"));
            }
            else if (Config.SHOW_SHIFT_HINT.getAsBoolean())
            {
                tooltipComponents.add(resolveTagsToComponentFromTranslationKey("tooltip.libtooltips.generic.shift_up"));
            }
        }
    }

    public static class Config
    {
        private static final ModConfigSpec.Builder BUILDER_CLIENT = new ModConfigSpec.Builder();

        public static final ModConfigSpec.BooleanValue ENABLE_TOOLTIPS = BUILDER_CLIENT
                .translation("libtooltips.configuration.enable_tooltips")
                .define("enable_tooltips", true);

        public static final ModConfigSpec.BooleanValue SHOW_SHIFT_HINT = BUILDER_CLIENT
                .translation("libtooltips.configuration.show_shift_hint")
                .define("show_shift_hint", true);

        public static final ModConfigSpec.BooleanValue LINE_BEFORE = BUILDER_CLIENT
                .translation("libtooltips.configuration.line_before")
                .define("line_before", false);

        public static final ModConfigSpec.BooleanValue LINE_AFTER = BUILDER_CLIENT
                .translation("libtooltips.configuration.line_after")
                .define("line_after", false);

        public static final ModConfigSpec.ConfigValue<String> DEFAULT_COLOR = BUILDER_CLIENT
                .translation("libtooltips.configuration.default_color")
                .define("default_color", "777777", o -> o instanceof String hex && isHexColor(hex));

        public static final ModConfigSpec.IntValue SPACES_BEFORE_TOOLTIP = BUILDER_CLIENT
                .translation("libtooltips.configuration.spaces_before_tooltip")
                .defineInRange("spaces_before_tooltip", 2, 0, 10);


        static final ModConfigSpec SPEC = BUILDER_CLIENT.build();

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
