package gui;

import ai.CubeAiService;
import config.ConfigManager;
import config.ModConfig;
import friend.FriendManager;
import marker.MarkerManager;
import module.Module;
import module.ModuleManager;
import notification.NotificationManager;
import render.RenderUtils;
import net.minecraft.text.MutableText;
import net.minecraft.util.Identifier;
import net.minecraft.text.Text;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.InputUtil;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ClickGuiScreen extends Screen {
    // Custom CubeVisuals font: assets/cubevisuals/font/cube.json
    private static final StyleSpriteSource CUBE_FONT =
            new StyleSpriteSource.Font(Identifier.of("cubevisuals", "cube"));

    /**
     * Рисует обычные символы Google Sans, а emoji передаёт стандартному
     * Minecraft-шрифту. Так Google Sans не заменяет emoji пустыми квадратиками.
     *
     * Для цветных emoji можно дополнительно установить ресурс-пак Noto Color Emoji.
     */
    private static Text cubeText(String value) {
        if (value == null || value.isEmpty()) {
            return Text.literal("");
        }

        MutableText result = Text.empty();
        StringBuilder run = new StringBuilder();
        Boolean emojiRun = null;

        for (int offset = 0; offset < value.length();) {
            int codePoint = value.codePointAt(offset);
            offset += Character.charCount(codePoint);

            boolean emoji = isEmojiCodePoint(codePoint);

            if (emojiRun != null && emojiRun != emoji) {
                result.append(Text.literal(run.toString()).setStyle(
                        emojiRun ? Style.EMPTY : Style.EMPTY.withFont(CUBE_FONT)
                ));
                run.setLength(0);
            }

            emojiRun = emoji;
            run.appendCodePoint(codePoint);
        }

        if (run.length() > 0 && emojiRun != null) {
            result.append(Text.literal(run.toString()).setStyle(
                    emojiRun ? Style.EMPTY : Style.EMPTY.withFont(CUBE_FONT)
            ));
        }

        return result;
    }

    /**
     * Unicode ranges commonly used by emoji and emoji presentation selectors.
     * The default Minecraft font (or an installed emoji resource pack) handles them.
     */
    private static boolean isEmojiCodePoint(int cp) {
        return (cp >= 0x1F000 && cp <= 0x1FAFF)       // Supplementary emoji
                || (cp >= 0x1F1E6 && cp <= 0x1F1FF)   // Regional indicator flags
                || (cp >= 0x2190 && cp <= 0x21FF)     // Стрелки (→, ←, ↑, ↓)
                || (cp >= 0x2300 && cp <= 0x23FF)     // Technical symbols
                || (cp >= 0x25A0 && cp <= 0x25FF)     // Геометрические фигуры (▸, ◂, ▶)
                || (cp >= 0x2600 && cp <= 0x27BF)     // Misc symbols and dingbats (✕, ⚙, ✈)
                || (cp >= 0x2B00 && cp <= 0x2BFF)     // Misc symbols and arrows (⬇)
                || cp == 0x200D                      // Zero-width joiner
                || cp == 0xFE0F                      // Emoji presentation selector
                || cp == 0xFE0E                      // Text presentation selector
                || cp == 0x20E3                      // Keycap combining mark
                || (cp >= 0x1F3FB && cp <= 0x1F3FF);  // Skin tone modifiers
    }
    private static final int PANEL_W = 516;
    private static final int PANEL_H = 290;

    private String currentDockTab = "Modules";
    private String currentModuleSubTab = "Visuals";
    private String currentMarkerSubTab = "Метки";
    private String currentFriendSubTab = "Друзья";
    private String currentStyleSubTab = "Темы";
    private String currentSettingsSubTab = "Интерфейс";

    public enum DockPosition {
        BOTTOM, LEFT, RIGHT
    }

    private static DockPosition dockPosition = DockPosition.BOTTOM;
    private boolean isDraggingDock = false;
    private boolean dockPressPending = false;
    private int dockPressStartX = 0;
    private int dockPressStartY = 0;
    private float dragOffsetX = 0;
    private float dragOffsetY = 0;

    private float dockAnimX = -1;
    private float dockAnimY = -1;
    private float dockAnimW = -1;
    private float dockAnimH = -1;
    private float dropZoneAlpha = 0f;

    private Module activeSideModule = null;
    private boolean sidePanelOnRight = false;
    private float sidePanelAnim = 0f;
    private double sideScrollAmount = 0;
    private double sideTargetScroll = 0;
    private boolean draggingSideSlider = false;

    private float currentScaleAnim = 0.7f;
    private boolean isClosing = false;
    private boolean profileDialogOpen = false;
    private int profileBadgeX = -1;
    private int profileBadgeY = -1;
    private int profileBadgeW;
    private int profileBadgeH;
    private double targetScrollAmount = 0;
    private double scrollAmount = 0;

    private final Map<Module, Float> toggleAnimations = new HashMap<>();
    private final Map<String, Float> hoverAnimations = new HashMap<>();

    private boolean shareModalOpen = false;
    private String shareTargetConfig = "";
    private boolean sharePermanent = true;

    // Переименование конфига
    private boolean renameModalOpen = false;
    private String renameTargetConfig = "";
    private TextFieldWidget renameConfigField;

    // Генерация ключей
    private int keyCount = 1;
    private int keyUses = 1;
    private final List<String> generatedKeys = new ArrayList<>();

    private boolean draggingScaleSlider = false;
    private boolean draggingOpacitySlider = false;

    private static final String YOUTUBE_URL = "https://www.youtube.com/@MrMatvey987";
    private static final String TELEGRAM_URL = "https://t.me/McMrMatvey987";
    private static final String DISCORD_URL = "https://discord.gg/ACPWAnNhz4";
    private static final String SUPPORT_URL = "";

    public static class GuiTheme {
        public String name;
        public int accent;
        public int accent2;
        public int bg;
        public int card;
        public int subCard;
        public int text;
        public int subText;

        public GuiTheme(String name, int accent, int accent2, int bg, int card, int subCard, int text, int subText) {
            this.name = name;
            this.accent = accent;
            this.accent2 = accent2;
            this.bg = bg;
            this.card = card;
            this.subCard = subCard;
            this.text = text;
            this.subText = subText;
        }
    }

    public static final List<GuiTheme> THEMES = new ArrayList<>() {{
        add(new GuiTheme("Cube Orange", 0xFFFF8800, 0xFF00FF88, 0x0D0E14, 0xFF151722, 0xFF1D2030, 0xFFFFFFFF, 0xFF81879C));
        add(new GuiTheme("Cyber Neon", 0xFF00FFCC, 0xFF0088FF, 0x0A0F14, 0xFF111D24, 0xFF172933, 0xFFEEFFFF, 0xFF6C8C99));
        add(new GuiTheme("Emerald Forest", 0xFF00FF88, 0xFF00CCBB, 0x08120D, 0xFF112218, 0xFF172E20, 0xFFE8FFE8, 0xFF6EA882));
        add(new GuiTheme("Sunset Violet", 0xFFFF3377, 0xFF9933FF, 0x120815, 0xFF221128, 0xFF2F1738, 0xFFFFF0F5, 0xFFA0709A));
        add(new GuiTheme("Deep Ocean", 0xFF2299FF, 0xFF00EEFF, 0x070E1A, 0xFF0F1D33, 0xFF162B4A, 0xFFEAF5FF, 0xFF6E8CA8));
        add(new GuiTheme("Dark Obsidian", 0xFFE0E0E0, 0xFF8892A4, 0x070707, 0xFF121212, 0xFF1C1C1C, 0xFFFFFFFF, 0xFF7A7A7A));
        add(new GuiTheme("Golden Sun", 0xFFFFBB00, 0xFFFF5500, 0x141007, 0xFF241C0E, 0xFF332714, 0xFFFFFBE8, 0xFFA8946E));
        add(new GuiTheme("Sakura Blossom", 0xFFFF77AA, 0xFFFFBBDD, 0x140B10, 0xFF26151F, 0xFF361E2C, 0xFFFFF0F7, 0xFFA8758F));
    }};

    public static GuiTheme getCurrentTheme() {
        int idx = (ModConfig.get() != null) ? ModConfig.get().currentThemeIndex : 0;
        if (idx < 0 || idx >= THEMES.size()) idx = 0;
        return THEMES.get(idx);
    }

    public enum SoundType {
        TAB_SWITCH, MODULE_ON, MODULE_OFF, SECTION_TOGGLE,
        SUBMENU, COSMETIC_EQUIP, THEME_CHANGE, ACTION_SAVE,
        ACTION_DELETE, SLIDER_TICK, ERROR
    }

    public static void playCustomSound(SoundType type) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.getSoundManager() == null) return;

        switch (type) {
            case TAB_SWITCH -> mc.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 1.25f));
            case MODULE_ON -> mc.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.BLOCK_NOTE_BLOCK_PLING, 1.6f));
            case MODULE_OFF -> mc.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.BLOCK_NOTE_BLOCK_PLING, 0.75f));
            case SECTION_TOGGLE -> mc.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 0.9f));
            case SUBMENU -> mc.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.BLOCK_NOTE_BLOCK_BIT, 1.4f));
            case COSMETIC_EQUIP -> mc.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.ITEM_ARMOR_EQUIP_GENERIC, 1.2f));
            case THEME_CHANGE -> mc.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.35f));
            case ACTION_SAVE -> mc.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 1.3f));
            case ACTION_DELETE -> mc.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.BLOCK_LAVA_POP, 0.9f));
            case SLIDER_TICK -> mc.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 1.8f));
            case ERROR -> mc.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.BLOCK_NOTE_BLOCK_DIDGERIDOO, 0.8f));
        }
    }



    public static class CosmeticItem {
        public String id;
        public String name;
        public String category;
        public String icon;

        public CosmeticItem(String id, String name, String category, String icon) {
            this.id = id;
            this.name = name;
            this.category = category;
            this.icon = icon;
        }
    }

    public static final List<CosmeticItem> COSMETICS = new ArrayList<>() {{
        add(new CosmeticItem("wings_dragon", "Крылья Дракона", "Крылья", "🦇"));
        add(new CosmeticItem("wings_angel", "Крылья Ангела", "Крылья", "🕊"));
        add(new CosmeticItem("cape_wave", "Плащ Волны", "Плащи", "🌊"));
        add(new CosmeticItem("cape_flame", "Плащ Пламени", "Плащи", "🔥"));
        add(new CosmeticItem("halo_gold", "Золотой Нимб", "Шляпы", "👑"));
        add(new CosmeticItem("bandana_ninja", "Бандана Ниндзя", "Маски", "🎭"));
        add(new CosmeticItem("trail_hearts", "След из Сердец", "Трейлы", "💖"));
        add(new CosmeticItem("trail_sparkles", "Искрящийся След", "Трейлы", "⭐"));
    }};

    private int markerColorIndex = 0;
    private final int[] markerColors = {0xFFFF8800, 0xFFFF3366, 0xFF3399FF, 0xFF00FF88, 0xFFFFCC00};
    private int markerBindKey = GLFW.GLFW_KEY_UNKNOWN;
    private boolean bindingMarkerKey = false;
    private boolean quickMarkerMode = false;

    public static class ConfigItem {
        public String name;
        public String timeAgo;
        public boolean isSystem;

        public ConfigItem(String name, String timeAgo) {
            this(name, timeAgo, false);
        }

        public ConfigItem(String name, String timeAgo, boolean isSystem) {
            this.name = name;
            this.timeAgo = timeAgo;
            this.isSystem = isSystem;
        }
    }
    private final List<ConfigItem> configItems = new ArrayList<>();
    private String configFilter = "Все";

    public static class GuiNotification {
        public String title;
        public String description;
        public int color;
        public GuiNotification(String title, String description, int color) {
            this.title = title;
            this.description = description;
            this.color = color;
        }
    }
    private static final List<GuiNotification> guiNotifications = new ArrayList<>();

    private TextFieldWidget searchField;
    private TextFieldWidget markerNameField;
    private TextFieldWidget friendNameField;
    private TextFieldWidget createConfigField;
    private TextFieldWidget loadCodeConfigField;
    private TextFieldWidget aiInputField;
    private String aiLocalStatus = "";

    private Module bindingModule = null;
    private boolean bindingGuiKey = false;

    public ClickGuiScreen() {
        super(Text.literal("CubeVisuals GUI"));
        loadPersistentState();

        if (guiNotifications.isEmpty()) {
            guiNotifications.add(new GuiNotification("Запуск", "CubeVisuals активен", 0xFF55FF88));
            guiNotifications.add(new GuiNotification("Конфиг", "Профиль Default загружен", 0xFF55AAFF));
        }
        if (configItems.isEmpty()) {
            configItems.add(new ConfigItem("Default", "Системный", true));
            configItems.add(new ConfigItem("Legit HVH", "10 мин. назад"));
            configItems.add(new ConfigItem("PvP Visuals", "Вчера"));
        }
    }



    private void loadPersistentState() {
        if (ModConfig.get() == null) return;
        ModConfig cfg = ModConfig.get();

        if (ModConfig.get() != null && !ModConfig.get().savedConfigList.isEmpty()) {
            configItems.clear();
            configItems.add(new ConfigItem("Default", "Системный", true));
            for (String name : ModConfig.get().savedConfigList) {
                configItems.add(new ConfigItem(name, "Сохранённый"));
            }
        }

        if (cfg.lastGuiCategory != null && !cfg.lastGuiCategory.isEmpty()) {
            restoreCategoryFromLegacy(cfg.lastGuiCategory);
        }
        this.quickMarkerMode = cfg.quickMarkerMode;
        this.markerColorIndex = cfg.markerColorIndex;
        this.markerBindKey = cfg.markerBindKey;
    }

    private void restoreCategoryFromLegacy(String cat) {
        switch (cat) {
            case "Visuals", "HUD", "Utilities" -> {
                currentDockTab = "Modules";
                currentModuleSubTab = cat;
            }
            case "Markers" -> currentDockTab = "Markers";
            case "Friends" -> currentDockTab = "Friends";
            case "Themes" -> {
                currentDockTab = "Style";
                currentStyleSubTab = "Темы";
            }
            case "Cosmetics" -> {
                currentDockTab = "Style";
                currentStyleSubTab = "Косметика";
            }
            case "Configs" -> currentDockTab = "Configs";
            case "Settings" -> currentDockTab = "Settings";
            case "Cube AI" -> currentDockTab = "Cube AI";
            default -> {
                currentDockTab = "Modules";
                currentModuleSubTab = "Visuals";
            }
        }
    }

    private String getLegacyCategoryName() {
        return switch (currentDockTab) {
            case "Modules" -> currentModuleSubTab;
            case "Markers" -> "Markers";
            case "Friends" -> "Friends";
            case "Style" -> currentStyleSubTab.equals("Темы") ? "Themes" : "Cosmetics";
            case "Configs" -> "Configs";
            case "Settings" -> "Settings";
            case "Cube AI" -> "Cube AI";
            default -> "Visuals";
        };
    }

    public static void addGuiNotification(String title, String description, int color) {
        guiNotifications.add(0, new GuiNotification(title, description, color));
        NotificationManager.addNotification(title, description);
    }

    private String getKeyName(int keyCode) {
        if (keyCode == GLFW.GLFW_KEY_UNKNOWN) return "NONE";
        try {
            InputUtil.Key key = InputUtil.Type.KEYSYM.createFromCode(keyCode);
            return key.getLocalizedText().getString().toUpperCase();
        } catch (Exception e) {
            String name = GLFW.glfwGetKeyName(keyCode, 0);
            return name != null ? name.toUpperCase() : "KEY " + keyCode;
        }
    }

    private float lerp(float start, float end, float delta) {
        return start + delta * (end - start);
    }

    private double lerpDouble(double start, double end, double delta) {
        return start + delta * (end - start);
    }

    private int lerpColor(int colorA, int colorB, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int aA = (colorA >> 24) & 0xFF, rA = (colorA >> 16) & 0xFF, gA = (colorA >> 8) & 0xFF, bA = colorA & 0xFF;
        int aB = (colorB >> 24) & 0xFF, rB = (colorB >> 16) & 0xFF, gB = (colorB >> 8) & 0xFF, bB = colorB & 0xFF;
        return ((int) lerp(aA, aB, t) << 24) | ((int) lerp(rA, rB, t) << 16) | ((int) lerp(gA, gB, t) << 8) | (int) lerp(bA, bB, t);
    }

    public static int withAlpha(int color, int alpha) {
        return ((alpha & 0xFF) << 24) | (color & 0x00FFFFFF);
    }

    private float animHover(String key, boolean hovered) {
        float current = hoverAnimations.getOrDefault(key, 0.0f);
        float v = lerp(current, hovered ? 1.0f : 0.0f, 0.30f);
        hoverAnimations.put(key, v);
        return v;
    }

    private boolean hasSubmenu(Module module) {
        if (module == null || module.getName() == null) return false;

        if (module.getName().equalsIgnoreCase("Block Outline")) return true;
        if (module.getName().equalsIgnoreCase("Jump Circle")) return true;

        String name = module.getName().toLowerCase();

        return name.contains("watermark")
                || name.contains("better near")
                || name.contains("target esp")
                || name.contains("inventory hud")
                || name.contains("no fluid")
                || name.contains("world particles")
                || name.contains("jump circle")
                || name.contains("zoom")
                || name.contains("fake npc");
    }

    private int getSubmenuHeight(String modNameLower) {
        if (modNameLower.contains("watermark")) return 100;
        if (modNameLower.contains("block outline")) return 190;
        if (modNameLower.contains("better near")) return 110;
        if (modNameLower.contains("target esp")) return 130;
        if (modNameLower.contains("inventory hud")) return 130;
        if (modNameLower.contains("no fluid")) return 100;
        if (modNameLower.contains("world particles")) return 80;
        if (modNameLower.contains("zoom")) return 90;
        if (modNameLower.contains("fake npc")) return 110;
        return 80;
    }

    private float getCustomUiScale() {
        if (ModConfig.get() == null) return 1.0f;
        return 1.0f + (ModConfig.get().selectedScaleIndex * 0.15f);
    }

    private String querySafe() {
        return this.searchField != null ? this.searchField.getText().trim().toLowerCase() : "";
    }

    private String truncateText(String text, int maxWidth) {
        if (text == null) return "";
        if (this.textRenderer.getWidth(cubeText(text)) <= maxWidth) return text;
        String res = text;
        while (!res.isEmpty() && this.textRenderer.getWidth(cubeText(res + "..")) > maxWidth) {
            res = res.substring(0, res.length() - 1);
        }
        return res + "..";
    }

    private void drawSmoothGradientPill(DrawContext context, int x, int y, int w, int h, int r, int cLeft, int cRight) {
        if (w <= 0 || h <= 0) return;
        int radius = Math.max(1, Math.min(r, Math.min(w, h) / 2));
        RenderUtils.drawRoundedRect(context, x, y, w, h, radius, cLeft);

        int steps = 5;
        for (int i = 1; i <= steps; i++) {
            float frac = (float) i / (float) (steps + 1);
            int shift = Math.round(w * frac * 0.58f);
            int subW = w - shift;
            if (subW < radius * 2) break;
            int alpha = Math.min(255, Math.round(frac * 240));
            RenderUtils.drawRoundedRect(context, x + shift, y, subW, h, radius, withAlpha(cRight, alpha));
        }
    }

    private void drawGradientText(DrawContext context, String text, int x, int y, int cStart, int cEnd, boolean shadow) {
        if (text == null || text.isEmpty()) return;

        int curX = x;
        int codePointCount = text.codePointCount(0, text.length());
        int charIndex = 0;

        for (int offset = 0; offset < text.length();) {
            int codePoint = text.codePointAt(offset);
            offset += Character.charCount(codePoint);

            String symbol = new String(Character.toChars(codePoint));
            float t = codePointCount <= 1 ? 0.0f : (float) charIndex / (float) (codePointCount - 1);
            int col = lerpColor(cStart, cEnd, t);
            Text styledSymbol = cubeText(symbol);

            if (shadow) {
                context.drawTextWithShadow(this.textRenderer, styledSymbol, curX, y, col);
            } else {
                context.drawText(this.textRenderer, styledSymbol, curX, y, col, false);
            }

            curX += this.textRenderer.getWidth(styledSymbol);
            charIndex++;
        }
    }

    private void drawCrossedEyeIcon(DrawContext context, int x, int y, int w, int h, boolean hovered, GuiTheme theme) {
        RenderUtils.drawRoundedRect(context, x, y, w, h, 5, hovered ? theme.subCard : withAlpha(theme.bg, 230));
        context.drawCenteredTextWithShadow(this.textRenderer, cubeText("👁"), x + w / 2, y + 3, hovered ? 0xFFFFFFFF : 0xFFAAB0C4);
        for (int k = 0; k < 10; k++) {
            int px = x + 4 + k;
            int py = y + h - 4 - (k * (h - 7) / 10);
            context.fill(px, py, px + 2, py + 2, hovered ? 0xFFFF6677 : 0xFFFF4455);
        }
    }

    @Override
    protected void init() {
        super.init();
        ModConfig.load();
        loadPersistentState();
        CustomMainMenuScreen.requestLauncherProfile(false);

        currentScaleAnim = 0.72f;
        isClosing = false;
        draggingScaleSlider = false;
        draggingOpacitySlider = false;
        draggingSideSlider = false;
        isDraggingDock = false;
        dockPressPending = false;
        activeSideModule = null;
        sidePanelAnim = 0f;

        this.searchField = new TextFieldWidget(this.textRenderer, 0, 0, 120, 18, Text.literal(""));
        this.searchField.setDrawsBackground(false);
        this.searchField.setMaxLength(64);
        this.addDrawableChild(this.searchField);

        this.markerNameField = new TextFieldWidget(this.textRenderer, 0, 0, 140, 18, Text.literal(""));
        this.markerNameField.setMaxLength(32);
        this.markerNameField.setDrawsBackground(false);
        this.addDrawableChild(this.markerNameField);

        this.friendNameField = new TextFieldWidget(this.textRenderer, 0, 0, 180, 18, Text.literal(""));
        this.friendNameField.setMaxLength(32);
        this.friendNameField.setDrawsBackground(false);
        this.addDrawableChild(this.friendNameField);

        this.createConfigField = new TextFieldWidget(this.textRenderer, 0, 0, 110, 18, Text.literal(""));
        this.createConfigField.setDrawsBackground(false);
        this.addDrawableChild(this.createConfigField);

        this.loadCodeConfigField = new TextFieldWidget(this.textRenderer, 0, 0, 110, 18, Text.literal(""));
        this.loadCodeConfigField.setDrawsBackground(false);
        this.addDrawableChild(this.loadCodeConfigField);

        this.renameConfigField = new TextFieldWidget(this.textRenderer, 0, 0, 160, 18, Text.literal(""));
        this.renameConfigField.setDrawsBackground(false);
        this.renameConfigField.setMaxLength(32);
        this.addDrawableChild(this.renameConfigField);
        this.renameConfigField.setVisible(false);

        this.aiInputField = new TextFieldWidget(this.textRenderer, 0, 0, 120, 18, Text.literal(""));
        this.aiInputField.setDrawsBackground(false);
        this.aiInputField.setMaxLength(500);
        this.addDrawableChild(this.aiInputField);

        updateFieldVisibilities();
    }

    private void updateFieldVisibilities() {
        if (searchField != null) {
            boolean showSearch = currentDockTab.equals("Modules")
                    || (currentDockTab.equals("Markers") && currentMarkerSubTab.equals("Метки"))
                    || (currentDockTab.equals("Friends") && currentFriendSubTab.equals("Друзья"))
                    || currentDockTab.equals("Style")
                    || currentDockTab.equals("Configs");
            searchField.setVisible(showSearch);
        }
        if (markerNameField != null) {
            markerNameField.setVisible(currentDockTab.equals("Markers") && currentMarkerSubTab.equals("Метки"));
        }
        if (friendNameField != null) {
            friendNameField.setVisible(currentDockTab.equals("Friends") && currentFriendSubTab.equals("Друзья"));
        }
        if (createConfigField != null) {
            createConfigField.setVisible(currentDockTab.equals("Configs"));
        }
        if (loadCodeConfigField != null) {
            loadCodeConfigField.setVisible(currentDockTab.equals("Configs"));
        }
        if (aiInputField != null) {
            aiInputField.setVisible(currentDockTab.equals("Cube AI"));
        }
        if (renameConfigField != null) {
            renameConfigField.setVisible(renameModalOpen);
        }
    }

    private int getMaxScroll() {
        String q = querySafe();
        if (currentDockTab.equals("Modules")) {
            long count = ModuleManager.getModules().stream()
                    .filter(m -> m != null && m.getCategory() != null && m.getCategory().equalsIgnoreCase(currentModuleSubTab))
                    .filter(m -> m.getName() != null && m.getName().toLowerCase().contains(q))
                    .count();
            return (int) Math.max(0, ((count + 1) / 2) * 50 - 180);
        } else if (currentDockTab.equals("Markers") && currentMarkerSubTab.equals("Метки")) {
            long count = MarkerManager.markers.stream().filter(m -> q.isEmpty() || m.name.toLowerCase().contains(q)).count();
            return (int) Math.max(0, ((count + 1) / 2) * 50 - 140);
        } else if (currentDockTab.equals("Friends") && currentFriendSubTab.equals("Друзья")) {
            long count = FriendManager.friends.stream().filter(f -> q.isEmpty() || f.toLowerCase().contains(q)).count();
            return (int) Math.max(0, count * 34 - 140);
        } else if (currentDockTab.equals("Style")) {
            if (currentStyleSubTab.equals("Темы")) {
                long count = THEMES.stream().filter(t -> q.isEmpty() || t.name.toLowerCase().contains(q)).count();
                return (int) Math.max(0, ((count + 1) / 2) * 64 - 180);
            } else {
                long count = COSMETICS.stream().filter(c -> q.isEmpty() || c.name.toLowerCase().contains(q) || c.category.toLowerCase().contains(q)).count();
                return (int) Math.max(0, ((count + 1) / 2) * 58 - 180);
            }
        } else if (currentDockTab.equals("Configs")) {
            long count = configItems.stream().filter(c -> q.isEmpty() || c.name.toLowerCase().contains(q)).count();
            return (int) Math.max(0, count * 44 - 130);
        } else if (currentDockTab.equals("Settings") && currentSettingsSubTab.equals("Уведомления")) {
            return Math.max(0, guiNotifications.size() * 38 - 170);
        }
        return 0;
    }

    private int[] getDockTargetRect(int panelX, int panelY, int panelW, int panelH, DockPosition pos) {
        int tabCount = 7;
        int btnSize = 26;
        int gap = 6;
        int handleLen = 14;
        int pad = 6;
        int span = handleLen + 4 + tabCount * btnSize + (tabCount - 1) * gap + pad * 2;
        int thick = btnSize + pad * 2;

        return switch (pos) {
            case BOTTOM -> new int[]{panelX + (panelW - span) / 2, panelY + panelH + 12, span, thick};
            case LEFT -> new int[]{panelX - thick - 14, panelY + (panelH - span) / 2, thick, span};
            case RIGHT -> new int[]{panelX + panelW + 14, panelY + (panelH - span) / 2, thick, span};
        };
    }

    private DockPosition computeDropZone(int mouseX, int mouseY, int panelX, int panelY, int panelW, int panelH) {
        if (mouseX < panelX + 85) return DockPosition.LEFT;
        if (mouseX > panelX + panelW - 85) return DockPosition.RIGHT;
        return DockPosition.BOTTOM;
    }

    private int[] getSidePanelRect(int panelX, int panelY, int panelW, int panelH) {
        int sideW = 212;
        int sideH = 232;
        int dockOffset = 0;
        if (!sidePanelOnRight && dockPosition == DockPosition.LEFT) dockOffset = 52;
        if (sidePanelOnRight && dockPosition == DockPosition.RIGHT) dockOffset = 52;

        int sx = sidePanelOnRight
                ? (panelX + panelW + 12 + dockOffset)
                : (panelX - sideW - 12 - dockOffset);
        int baseSy = panelY + (panelH - sideH) / 2;
        int slideOffset = Math.round((1.0f - sidePanelAnim) * 42.0f);
        return new int[]{sx, baseSy + slideOffset, sideW, sideH};
    }

    private int getSideMaxScroll() {
        if (activeSideModule == null || activeSideModule.getName() == null) return 0;
        int contentH = Math.max(185, getSubmenuHeight(activeSideModule.getName().toLowerCase()) + 40);
        int bodyH = 232 - 42;
        return Math.max(40, contentH - bodyH);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, this.width, this.height, 0x6A06070B);

        if (isClosing) {
            currentScaleAnim = lerp(currentScaleAnim, 0.45f, 0.35f);
            if (currentScaleAnim <= 0.50f) {
                super.close();
                return;
            }
        } else {
            currentScaleAnim = lerp(currentScaleAnim, 1.0f, 0.30f);
        }

        scrollAmount = lerpDouble(scrollAmount, targetScrollAmount, 0.28f);
        sideScrollAmount = lerpDouble(sideScrollAmount, sideTargetScroll, 0.28f);

        boolean showSide = activeSideModule != null && currentDockTab.equals("Modules");
        sidePanelAnim = lerp(sidePanelAnim, showSide ? 1.0f : 0.0f, 0.25f);

        int panelW = PANEL_W, panelH = PANEL_H;
        int panelX = (this.width - panelW) / 2;
        int panelY = (this.height - panelH) / 2 - 4;

        float finalScale = currentScaleAnim * getCustomUiScale();
        float centerX = panelX + panelW / 2.0f;
        float centerY = panelY + panelH / 2.0f;

        int adjMouseX = (int) ((mouseX - centerX) / finalScale + centerX);
        int adjMouseY = (int) ((mouseY - centerY) / finalScale + centerY);

        long glfwCtx = GLFW.glfwGetCurrentContext();
        boolean leftPressed = glfwCtx != 0 && GLFW.glfwGetMouseButton(glfwCtx, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;

        if (!leftPressed) {
            if (isDraggingDock) {
                dockPosition = computeDropZone(adjMouseX, adjMouseY, panelX, panelY, panelW, panelH);
                isDraggingDock = false;
                playCustomSound(SoundType.ACTION_SAVE);
            }
            if (draggingScaleSlider || draggingOpacitySlider) {
                draggingScaleSlider = false;
                draggingOpacitySlider = false;
                saveAllConfigs();
            }
            draggingSideSlider = false;
            dockPressPending = false;
        } else {
            if (dockPressPending && !isDraggingDock) {
                double dist = Math.hypot(adjMouseX - dockPressStartX, adjMouseY - dockPressStartY);
                if (dist > 6.0) {
                    isDraggingDock = true;
                    dockPressPending = false;
                    playCustomSound(SoundType.SUBMENU);
                }
            }
            if (draggingSideSlider && activeSideModule != null) {
                int[] rect = getSidePanelRect(panelX, panelY, panelW, panelH);
                int subX = rect[0] + 8;
                int subY = rect[1] + 36 - (int) sideScrollAmount;
                String lower = activeSideModule.getName().toLowerCase();
                if (lower.contains("better near")) SubmenuSettings.dragBetterNear(adjMouseX, adjMouseY, subX, subY);
                else if (lower.contains("target esp")) SubmenuSettings.dragTargetEsp(adjMouseX, adjMouseY, subX, subY);
                else if (lower.contains("inventory hud")) SubmenuSettings.dragInventoryHud(adjMouseX, adjMouseY, subX, subY);
                else if (lower.contains("zoom")) SubmenuSettings.dragZoom(adjMouseX, adjMouseY, subX, subY);
            }
        }



        if (currentDockTab.equals("Settings") && currentSettingsSubTab.equals("Интерфейс")) {
            int sliderX = panelX + 280, sliderW = 204;
            if (draggingScaleSlider) {
                float frac = MathHelper.clamp((float) (adjMouseX - sliderX) / (float) sliderW, 0.0f, 1.0f);
                ModConfig.get().selectedScaleIndex = Math.round(frac * 4.0f);
            }
            if (draggingOpacitySlider) {
                float frac = MathHelper.clamp((float) (adjMouseX - sliderX) / (float) sliderW, 0.0f, 1.0f);
                ModConfig.get().uiOpacity = (int) (25 + (frac * 230));
            }
        }

        int[] targetDock = getDockTargetRect(panelX, panelY, panelW, panelH, dockPosition);
        if (dockAnimX < 0) {
            dockAnimX = targetDock[0];
            dockAnimY = targetDock[1];
            dockAnimW = targetDock[2];
            dockAnimH = targetDock[3];
        }

        if (isDraggingDock) {
            dockAnimX = lerp(dockAnimX, adjMouseX - dragOffsetX, 0.45f);
            dockAnimY = lerp(dockAnimY, adjMouseY - dragOffsetY, 0.45f);
            DockPosition previewZone = computeDropZone(adjMouseX, adjMouseY, panelX, panelY, panelW, panelH);
            int[] previewRect = getDockTargetRect(panelX, panelY, panelW, panelH, previewZone);
            dockAnimW = lerp(dockAnimW, previewRect[2], 0.25f);
            dockAnimH = lerp(dockAnimH, previewRect[3], 0.25f);
            dropZoneAlpha = lerp(dropZoneAlpha, 1.0f, 0.25f);
        } else {
            dockAnimX = lerp(dockAnimX, targetDock[0], 0.28f);
            dockAnimY = lerp(dockAnimY, targetDock[1], 0.28f);
            dockAnimW = lerp(dockAnimW, targetDock[2], 0.28f);
            dockAnimH = lerp(dockAnimH, targetDock[3], 0.28f);
            dropZoneAlpha = lerp(dropZoneAlpha, 0.0f, 0.25f);
        }

        context.getMatrices().pushMatrix();
        context.getMatrices().translate(centerX, centerY);
        context.getMatrices().scale(finalScale, finalScale);
        context.getMatrices().translate(-centerX, -centerY);

        GuiTheme theme = getCurrentTheme();
        int c1 = theme.accent;
        int c2 = theme.accent2;
        int opacity = Math.max(195, Math.min(255, ModConfig.get().uiOpacity));
        int mainBgColor = withAlpha(theme.bg, opacity);
        int cardBgColor = theme.card;
        int subCardBgColor = theme.subCard;
        int textColor = theme.text;
        int subTextColor = theme.subText;

        String brand = "CubeVisuals";
        int brandW = this.textRenderer.getWidth(cubeText(brand));
        drawGradientText(context, brand, panelX + (panelW - brandW) / 2, panelY - 20, c1, c2, true);

        if (dropZoneAlpha > 0.03f) {
            renderDropZones(context, panelX, panelY, panelW, panelH, adjMouseX, adjMouseY, c1, c2);
        }

        RenderUtils.drawRoundedRect(context, panelX, panelY, panelW, panelH, 16, mainBgColor);

        renderPanelHeader(context, panelX, panelY, panelW, adjMouseX, adjMouseY, delta, theme);
        context.fill(panelX + 16, panelY + 41, panelX + panelW - 16, panelY + 42, 0x10FFFFFF);

        String query = querySafe();
        switch (currentDockTab) {
            case "Modules" -> renderModulesTab(context, panelX, panelY, panelW, panelH, adjMouseX, adjMouseY, query, theme);
            case "Markers" -> renderMarkersTab(context, panelX, panelY, panelW, panelH, adjMouseX, adjMouseY, delta, query, theme);
            case "Friends" -> renderFriendsTab(context, panelX, panelY, panelW, panelH, adjMouseX, adjMouseY, delta, query, theme);
            case "Style" -> renderStyleTab(context, panelX, panelY, panelW, panelH, adjMouseX, adjMouseY, query, theme);
            case "Configs" -> renderConfigsTab(context, panelX, panelY, panelW, panelH, adjMouseX, adjMouseY, delta, query, theme);
            case "Settings" -> renderSettingsTab(context, panelX, panelY, panelW, panelH, adjMouseX, adjMouseY, theme);
            case "Cube AI" -> renderCubeAiTab(context, panelX, panelY, panelW, panelH, adjMouseX, adjMouseY, delta, theme);
        }



        if (sidePanelAnim > 0.05f && activeSideModule != null && currentDockTab.equals("Modules")) {
            renderSideSettingsPanel(context, panelX, panelY, panelW, panelH, adjMouseX, adjMouseY, theme, opacity);
        }

        renderDock(context, adjMouseX, adjMouseY, mainBgColor, subCardBgColor, textColor, c1, c2);

        if (shareModalOpen) {
            RenderUtils.drawRoundedRect(context, panelX, panelY, panelW, panelH, 16, 0xA805060A);
            int mWidth = 300, mHeight = 210;
            int mX = panelX + (panelW - mWidth) / 2;
            int mY = panelY + (panelH - mHeight) / 2;

            RenderUtils.drawRoundedRect(context, mX, mY, mWidth, mHeight, 14, cardBgColor);
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("Ключи: " + shareTargetConfig), mX + mWidth / 2, mY + 10, textColor);

            context.drawText(this.textRenderer, cubeText("Ключей: " + keyCount), mX + 18, mY + 34, textColor, false);
            int kcMinusX = mX + 120, kcPlusX = mX + 170;
            RenderUtils.drawRoundedRect(context, kcMinusX, mY + 30, 20, 16, 6, subCardBgColor);
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("-"), kcMinusX + 10, mY + 34, textColor);
            RenderUtils.drawRoundedRect(context, kcPlusX, mY + 30, 20, 16, 6, subCardBgColor);
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("+"), kcPlusX + 10, mY + 34, textColor);

            context.drawText(this.textRenderer, cubeText("Использований: " + keyUses), mX + 18, mY + 58, textColor, false);
            int kuMinusX = mX + 160, kuPlusX = mX + 210;
            RenderUtils.drawRoundedRect(context, kuMinusX, mY + 54, 20, 16, 6, subCardBgColor);
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("-"), kuMinusX + 10, mY + 58, textColor);
            RenderUtils.drawRoundedRect(context, kuPlusX, mY + 54, 20, 16, 6, subCardBgColor);
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("+"), kuPlusX + 10, mY + 58, textColor);

            drawSmoothGradientPill(context, mX + 18, mY + 80, mWidth - 36, 22, 8, c1, c2);
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("Сгенерировать ключи"), mX + mWidth / 2, mY + 87, 0xFFFFFFFF);

            if (!generatedKeys.isEmpty()) {
                context.drawText(this.textRenderer, cubeText("Сгенерировано: " + generatedKeys.size()), mX + 18, mY + 110, subTextColor, false);
                int shown = Math.min(generatedKeys.size(), 3);
                for (int i = 0; i < shown; i++) {
                    context.drawText(this.textRenderer, cubeText(generatedKeys.get(i)), mX + 18, mY + 124 + i * 12, textColor, false);
                    // Кнопка копирования каждого ключа
                    int copyX = mX + mWidth - 50;
                    int copyY = mY + 122 + i * 12;
                    boolean hCopy = mouseX >= copyX && mouseX <= copyX + 30 && mouseY >= copyY && mouseY <= copyY + 12;
                    RenderUtils.drawRoundedRect(context, copyX, copyY, 30, 12, 4, hCopy ? c2 : subCardBgColor);
                    context.drawCenteredTextWithShadow(this.textRenderer, cubeText("📋"), copyX + 15, copyY + 2, hCopy ? 0xFFFFFFFF : textColor);
                }
            }

            drawSmoothGradientPill(context, mX + 18, mY + mHeight - 30, 120, 22, 8, c1, c2);
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("Скопировать"), mX + 78, mY + mHeight - 23, 0xFFFFFFFF);

            RenderUtils.drawRoundedRect(context, mX + 150, mY + mHeight - 30, 130, 22, 8, subCardBgColor);
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("Закрыть"), mX + 215, mY + mHeight - 23, subTextColor);
        }

        if (renameModalOpen) {
            RenderUtils.drawRoundedRect(context, panelX, panelY, panelW, panelH, 16, 0xA805060A);
            int mWidth = 240, mHeight = 120;
            int mX = panelX + (panelW - mWidth) / 2;
            int mY = panelY + (panelH - mHeight) / 2;

            RenderUtils.drawRoundedRect(context, mX, mY, mWidth, mHeight, 14, cardBgColor);
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("Переименовать: " + renameTargetConfig), mX + mWidth / 2, mY + 10, textColor);

            RenderUtils.drawRoundedRect(context, mX + 14, mY + 34, mWidth - 28, 22, 7, withAlpha(theme.bg, 235));
            if (this.renameConfigField != null) {
                this.renameConfigField.setX(mX + 18);
                this.renameConfigField.setY(mY + 38);
                this.renameConfigField.setWidth(mWidth - 36);
                if (this.renameConfigField.getText().isEmpty() && !this.renameConfigField.isFocused()) {
                    context.drawText(this.textRenderer, cubeText("Новое имя..."), mX + 18, mY + 38, 0xFF555A6E, false);
                }
                this.renameConfigField.render(context, mouseX, mouseY, delta);
            }

            drawSmoothGradientPill(context, mX + 14, mY + mHeight - 30, 100, 22, 8, c1, c2);
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("Сохранить"), mX + 64, mY + mHeight - 23, 0xFFFFFFFF);

            RenderUtils.drawRoundedRect(context, mX + mWidth - 114, mY + mHeight - 30, 100, 22, 8, subCardBgColor);
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("Отмена"), mX + mWidth - 64, mY + mHeight - 23, subTextColor);
        }

        if (profileDialogOpen) {
            renderProfileDialog(context, panelX, panelY, panelW, panelH, theme);
        }

        context.getMatrices().popMatrix();
    }

    private void renderSideSettingsPanel(DrawContext context, int panelX, int panelY, int panelW, int panelH, int mouseX, int mouseY, GuiTheme theme, int baseOpacity) {
        int[] rect = getSidePanelRect(panelX, panelY, panelW, panelH);
        int sx = rect[0], sy = rect[1], sw = rect[2], sh = rect[3];
        int alpha = Math.max(20, Math.min(255, Math.round(baseOpacity * sidePanelAnim)));

        RenderUtils.drawRoundedRect(context, sx, sy, sw, sh, 14, withAlpha(theme.bg, alpha));

        drawSmoothGradientPill(context, sx + 14, sy + 28, sw - 28, 2, 1,
                withAlpha(theme.accent, alpha), withAlpha(theme.accent2, alpha));

        drawGradientText(context, activeSideModule.getName(), sx + 12, sy + 11,
                withAlpha(theme.accent, alpha), withAlpha(theme.accent2, alpha), true);


        if (activeSideModule != null &&
                activeSideModule.getName().equalsIgnoreCase("Block Outline")) {
            SubmenuSettings.renderBlockOutline(
                    context,
                    sx + 8,
                    sy + 36 - (int) sideScrollAmount,
                    mouseX,
                    mouseY
            );
        }

        if (activeSideModule != null &&
                activeSideModule.getName().equalsIgnoreCase("Jump Circle")) {
            SubmenuSettings.renderJumpCircle(
                    context,
                    sx + 8,
                    sy + 36 - (int) sideScrollAmount,
                    mouseX,
                    mouseY
            );
        }

        int closeX = sx + sw - 22, closeY = sy + 9;
        boolean hClose = mouseX >= closeX && mouseX <= closeX + 16 && mouseY >= closeY && mouseY <= closeY + 16;
        context.drawCenteredTextWithShadow(this.textRenderer, cubeText("✕"), closeX + 8, closeY + 2, hClose ? 0xFFFF4466 : theme.subText);

        int bodyY = sy + 36;
        int bodyH = sh - 46;
        context.enableScissor(sx + 4, bodyY, sx + sw - 4, bodyY + bodyH);

        int contentY = bodyY - (int) sideScrollAmount;
        String lower = activeSideModule.getName().toLowerCase();
        if (lower.contains("watermark")) SubmenuSettings.renderWatermark(context, sx + 8, contentY, mouseX, mouseY);
        else if (lower.contains("better near")) SubmenuSettings.renderBetterNear(context, sx + 8, contentY, mouseX, mouseY);
        else if (lower.contains("target esp")) SubmenuSettings.renderTargetEsp(context, sx + 8, contentY, mouseX, mouseY);
        else if (lower.contains("inventory hud")) SubmenuSettings.renderInventoryHud(context, sx + 8, contentY, mouseX, mouseY);
        else if (lower.contains("no fluid")) SubmenuSettings.renderNoFluid(context, sx + 8, contentY, mouseX, mouseY);
        else if (lower.contains("world particles")) SubmenuSettings.renderWorldParticles(context, sx + 8, contentY, mouseX, mouseY);
        else if (lower.contains("jump circle")) SubmenuSettings.renderJumpCircle(context, sx + 8, contentY, mouseX, mouseY);
        else if (lower.contains("zoom")) SubmenuSettings.renderZoom(context, sx + 8, contentY, mouseX, mouseY);
        else if (lower.contains("fake npc")) SubmenuSettings.renderFakeNpc(context, sx + 8, contentY, mouseX, mouseY);

        context.disableScissor();

        int maxS = getSideMaxScroll();
        if (maxS > 0) {
            int trackH = bodyH - 8;
            int thumbH = Math.max(24, Math.round(trackH * (bodyH / (float) (bodyH + maxS))));
            float frac = (float) MathHelper.clamp(sideScrollAmount / maxS, 0.0, 1.0);
            int thumbY = bodyY + 4 + Math.round((trackH - thumbH) * frac);
            RenderUtils.drawRoundedRect(context, sx + sw - 6, bodyY + 4, 2, trackH, 1, 0x18FFFFFF);
            drawSmoothGradientPill(context, sx + sw - 6, thumbY, 2, thumbH, 1, theme.accent, theme.accent2);
        }
    }

    private void renderDropZones(DrawContext context, int panelX, int panelY, int panelW, int panelH, int mouseX, int mouseY, int c1, int c2) {
        DockPosition activeZone = computeDropZone(mouseX, mouseY, panelX, panelY, panelW, panelH);
        int idleColor = withAlpha(0xFFFFFF, (int) (dropZoneAlpha * 38));

        int lx = panelX - 54, ly = panelY + 38, lw = 38, lh = panelH - 76;
        if (activeZone == DockPosition.LEFT) {
            drawSmoothGradientPill(context, lx, ly, lw, lh, 12,
                    withAlpha(c1, (int) (dropZoneAlpha * 110)),
                    withAlpha(c2, (int) (dropZoneAlpha * 110)));
        } else {
            RenderUtils.drawRoundedRect(context, lx, ly, lw, lh, 12, idleColor);
        }

        int rx = panelX + panelW + 16, ry = panelY + 38, rw = 38, rh = panelH - 76;
        if (activeZone == DockPosition.RIGHT) {
            drawSmoothGradientPill(context, rx, ry, rw, rh, 12,
                    withAlpha(c1, (int) (dropZoneAlpha * 110)),
                    withAlpha(c2, (int) (dropZoneAlpha * 110)));
        } else {
            RenderUtils.drawRoundedRect(context, rx, ry, rw, rh, 12, idleColor);
        }

        int bx = panelX + (panelW - 220) / 2, by = panelY + panelH + 12, bw = 220, bh = 38;
        if (activeZone == DockPosition.BOTTOM) {
            drawSmoothGradientPill(context, bx, by, bw, bh, 12,
                    withAlpha(c1, (int) (dropZoneAlpha * 110)),
                    withAlpha(c2, (int) (dropZoneAlpha * 110)));
        } else {
            RenderUtils.drawRoundedRect(context, bx, by, bw, bh, 12, idleColor);
        }
    }

    private void renderDock(DrawContext context, int mouseX, int mouseY, int mainBgColor, int subCardBg, int textColor, int c1, int c2) {
        int dx = Math.round(dockAnimX);
        int dy = Math.round(dockAnimY);
        int dw = Math.round(dockAnimW);
        int dh = Math.round(dockAnimH);

        boolean vertical = isDraggingDock
                ? (computeDropZone(mouseX, mouseY, (this.width - PANEL_W) / 2, (this.height - PANEL_H) / 2 - 4, PANEL_W, PANEL_H) != DockPosition.BOTTOM)
                : (dockPosition != DockPosition.BOTTOM);

        RenderUtils.drawRoundedRect(context, dx, dy, dw, dh, 13, withAlpha(mainBgColor, 242));

        int pad = 6;
        int handleW = vertical ? (dw - pad * 2) : 12;
        int handleH = vertical ? 12 : (dh - pad * 2);
        int hx = dx + pad;
        int hy = dy + pad;
        boolean hoverHandle = mouseX >= hx - 3 && mouseX <= hx + handleW + 3 && mouseY >= hy - 3 && mouseY <= hy + handleH + 3;
        float hAnim = animHover("dockHandle", hoverHandle || isDraggingDock);
        int gripColor = lerpColor(0xFF45495C, c1, hAnim);

        if (vertical) {
            RenderUtils.drawRoundedRect(context, hx + 5, hy + 4, handleW - 10, 3, 1, gripColor);
        } else {
            RenderUtils.drawRoundedRect(context, hx + 4, hy + 6, 3, handleH - 12, 1, gripColor);
            RenderUtils.drawRoundedRect(context, hx + 8, hy + 6, 3, handleH - 12, 1, lerpColor(gripColor, c2, 0.55f));
        }

        String[] tabIds   = {"Modules", "Markers", "Friends", "Style", "Configs", "Settings", "Cube AI"};
        String[] tabIcons = {"⚡", "📍", "👥", "🎨", "📁", "⚙", "AI"};
        String[] tabNames = {"Модули", "Метки", "Друзья", "Стиль", "Конфиги", "Настройки", "Cube AI"};

        int btnSize = 26;
        int gap = 6;
        int startOffset = 18;
        String hoveredTip = null;
        int tipX = 0, tipY = 0;

        for (int i = 0; i < tabIds.length; i++) {
            int bx = vertical ? (dx + pad) : (dx + pad + startOffset + i * (btnSize + gap));
            int by = vertical ? (dy + pad + startOffset + i * (btnSize + gap)) : (dy + pad);

            boolean active = currentDockTab.equals(tabIds[i]);
            boolean hovered = mouseX >= bx && mouseX <= bx + btnSize && mouseY >= by && mouseY <= by + btnSize;
            float hoverVal = animHover("dockTab_" + tabIds[i], hovered);

            if (active) {
                drawSmoothGradientPill(context, bx, by, btnSize, btnSize, 8, c1, c2);
                context.drawCenteredTextWithShadow(this.textRenderer, cubeText(tabIcons[i]), bx + btnSize / 2, by + 9, 0xFFFFFFFF);
            } else {
                int bg = lerpColor(0xFF151822, subCardBg, hoverVal);
                RenderUtils.drawRoundedRect(context, bx, by, btnSize, btnSize, 8, bg);
                context.drawCenteredTextWithShadow(this.textRenderer, cubeText(tabIcons[i]), bx + btnSize / 2, by + 9,
                        hovered ? textColor : 0xFFA2A8BD);
            }

            if (hovered && !isDraggingDock) {
                hoveredTip = tabNames[i];
                tipX = bx + btnSize / 2;
                tipY = vertical ? (by + 5) : (dy - 22);
            }
        }

        if (hoveredTip != null) {
            int tw = this.textRenderer.getWidth(cubeText(hoveredTip)) + 12;
            int tx = vertical ? (dockPosition == DockPosition.LEFT ? dx + dw + 8 : dx - tw - 8) : (tipX - tw / 2);
            RenderUtils.drawRoundedRect(context, tx, tipY, tw, 17, 6, 0xEE141620);
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText(hoveredTip), tx + tw / 2, tipY + 5, textColor);
        }
    }

    private void renderPanelHeader(DrawContext context, int panelX, int panelY, int panelW, int mouseX, int mouseY, float delta, GuiTheme theme) {
        int subCardBg = theme.subCard;
        int textColor = theme.text;
        int subTextColor = theme.subText;
        int c1 = theme.accent;
        int c2 = theme.accent2;

        int hx = panelX + 16;
        int hy = panelY + 14;

        String[] subTabs;
        String activeSub;
        switch (currentDockTab) {
            case "Modules" -> { subTabs = new String[]{"Visuals", "HUD", "Utilities"}; activeSub = currentModuleSubTab; }
            case "Markers" -> { subTabs = new String[]{"Метки", "Настройки"}; activeSub = currentMarkerSubTab; }
            case "Friends" -> { subTabs = new String[]{"Друзья", "Настройки"}; activeSub = currentFriendSubTab; }
            case "Style" -> { subTabs = new String[]{"Темы", "Косметика"}; activeSub = currentStyleSubTab; }
            case "Configs" -> { subTabs = new String[]{"Конфигурации"}; activeSub = "Конфигурации"; }
            case "Settings" -> { subTabs = new String[]{"Интерфейс", "Уведомления", "Профиль"}; activeSub = currentSettingsSubTab; }
            case "Cube AI" -> { subTabs = new String[]{}; activeSub = ""; }
            default -> { subTabs = new String[]{}; activeSub = ""; }
        }

        int curX = hx;
        for (int i = 0; i < subTabs.length; i++) {
            String tab = subTabs[i];
            int tw = this.textRenderer.getWidth(cubeText(tab));
            boolean isAct = tab.equals(activeSub);
            boolean isHov = mouseX >= curX - 2 && mouseX <= curX + tw + 2 && mouseY >= hy - 2 && mouseY <= hy + 16;

            if (isAct) {
                context.drawTextWithShadow(this.textRenderer, cubeText(tab), curX, hy + 4, textColor);
                drawSmoothGradientPill(context, curX, hy + 16, tw, 2, 1, c1, c2);
            } else {
                context.drawText(this.textRenderer, cubeText(tab), curX, hy + 4, isHov ? textColor : subTextColor, false);
            }
            curX += tw + 8;

            if (i < subTabs.length - 1) {
                context.drawText(this.textRenderer, cubeText("/"), curX, hy + 4, 0xFF3A3E50, false);
                curX += 12;
            }
        }

        int closeX = panelX + panelW - 26;
        boolean hClose = mouseX >= closeX && mouseX <= closeX + 16 && mouseY >= hy && mouseY <= hy + 18;
        context.drawCenteredTextWithShadow(this.textRenderer, cubeText("✕"), closeX + 8, hy + 5, hClose ? 0xFFFF4466 : subTextColor);

        int hudX = closeX - 24;

        int rightEdge = hudX;
        if (this.searchField != null && this.searchField.isVisible()) {
            int sw = 105;
            int sx = hudX - sw - 01;
            RenderUtils.drawRoundedRect(context, sx, hy, sw, 18, 9, withAlpha(theme.bg, 235));
            RenderUtils.drawRoundedRect(context, sx, hy, sw, 18, 9, withAlpha(theme.card, 140));
            this.searchField.setX(sx + 5);
            this.searchField.setY(hy + 5);
            this.searchField.setWidth(sw - 13);
            if (this.searchField.getText().isEmpty() && !this.searchField.isFocused()) {
                context.drawText(this.textRenderer, cubeText("🔍 Поиск..."), sx + 8, hy + 5, 0xFF555A6E, false);
            }
            this.searchField.render(context, mouseX, mouseY, delta);
            rightEdge = sx;
        }

        CustomMainMenuScreen.LauncherProfile profile = CustomMainMenuScreen.getLauncherProfile();
        String gameNick = (this.client != null && this.client.player != null)
                ? this.client.player.getName().getString()
                : (this.client != null ? this.client.getSession().getUsername() : "Player");
        String displayedNick = truncateText(
                profile.authenticated() ? profile.username() : gameNick, 88);
        String loaderVer = "Minecraft " + (this.client != null ? this.client.getGameVersion() : "1.21.11");

        int textW = Math.max(this.textRenderer.getWidth(cubeText(displayedNick)),
                this.textRenderer.getWidth(cubeText(loaderVer)));
        int avatarSize = 20;
        int badgeW = 4 + avatarSize + 6 + textW + 6;
        int badgeH = 26;
        profileBadgeX = rightEdge - badgeW - 10;
        profileBadgeY = panelY + 9;
        profileBadgeW = badgeW;
        profileBadgeH = badgeH;

        boolean badgeHovered = mouseX >= profileBadgeX && mouseX <= profileBadgeX + badgeW
                && mouseY >= profileBadgeY && mouseY <= profileBadgeY + badgeH;
        RenderUtils.drawRoundedRect(context, profileBadgeX, profileBadgeY, badgeW, badgeH, 7,
                withAlpha(badgeHovered ? theme.subCard : theme.card, 210));

        int ax = profileBadgeX + 4;
        int ay = profileBadgeY + 3;
        PlayerListEntry entry = (this.client != null && this.client.player != null && this.client.getNetworkHandler() != null)
                ? this.client.getNetworkHandler().getPlayerListEntry(this.client.player.getUuid())
                : null;

        if (entry != null) {
            PlayerSkinDrawer.draw(context, entry.getSkinTextures(), ax, ay, avatarSize);
        } else {
            var skin = CustomMainMenuScreen.getMinecraftAvatarSkin();
            if (skin != null) {
                PlayerSkinDrawer.draw(context, skin, ax, ay, avatarSize);
            } else {
                context.fill(ax, ay, ax + avatarSize, ay + avatarSize, subCardBg);
                String first = displayedNick.isEmpty() ? "P" : displayedNick.substring(0, 1).toUpperCase();
                context.drawCenteredTextWithShadow(this.textRenderer, cubeText(first), ax + avatarSize / 2, ay + 6, c1);
            }
        }

        int infoX = ax + avatarSize + 6;
        context.drawTextWithShadow(this.textRenderer, cubeText(displayedNick), infoX, profileBadgeY + 4, textColor);
        context.drawText(this.textRenderer, cubeText(loaderVer), infoX, profileBadgeY + 14, subTextColor, false);
    }

    private void renderProfileDialog(
            DrawContext context,
            int panelX,
            int panelY,
            int panelW,
            int panelH,
            GuiTheme theme
    ) {
        int modalW = 300;
        int modalH = 132;
        int x = panelX + (panelW - modalW) / 2;
        int y = panelY + (panelH - modalH) / 2;
        context.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xA8000000);
        RenderUtils.drawRoundedRect(context, x, y, modalW, modalH, 14, theme.card);

        PlayerListEntry entry = (this.client != null && this.client.player != null && this.client.getNetworkHandler() != null)
                ? this.client.getNetworkHandler().getPlayerListEntry(this.client.player.getUuid())
                : null;
        if (entry != null) {
            PlayerSkinDrawer.draw(context, entry.getSkinTextures(), x + 14, y + 16, 40);
        } else {
            var skin = CustomMainMenuScreen.getMinecraftAvatarSkin();
            if (skin != null) {
                PlayerSkinDrawer.draw(context, skin, x + 14, y + 16, 40);
            } else {
                RenderUtils.drawRoundedRect(context, x + 14, y + 16, 40, 40, 8, theme.subCard);
            }
        }

        CustomMainMenuScreen.LauncherProfile profile = CustomMainMenuScreen.getLauncherProfile();
        String name = profile.authenticated()
                ? profile.username()
                : profile.status();
        context.drawTextWithShadow(this.textRenderer, cubeText(name), x + 64, y + 16, theme.text);
        context.drawText(this.textRenderer, cubeText(profile.authenticated()
                        ? profile.role()
                        : "Профиль лаунчера"),
                x + 64, y + 30, theme.accent2, false);
        String version = "Minecraft " + (this.client != null ? this.client.getGameVersion() : "1.21.11");
        context.drawText(this.textRenderer, cubeText(version), x + 64, y + 43, theme.subText, false);

        int buttonY = y + modalH - 28;
        RenderUtils.drawRoundedRect(context, x + 14, buttonY, 124, 20, 7, theme.subCard);
        context.drawCenteredTextWithShadow(this.textRenderer, cubeText("Обновить"),
                x + 76, buttonY + 6, theme.text);
        RenderUtils.drawRoundedRect(context, x + modalW - 104, buttonY, 90, 20, 7, theme.subCard);
        context.drawCenteredTextWithShadow(this.textRenderer, cubeText("Закрыть"),
                x + modalW - 59, buttonY + 6, theme.text);
    }

    private void renderModulesTab(DrawContext context, int panelX, int panelY, int panelW, int panelH, int mouseX, int mouseY, String query, GuiTheme theme) {
        int cardBg = theme.card;
        int subCardBg = theme.subCard;
        int textColor = theme.text;
        int subTextColor = theme.subText;
        int c1 = theme.accent;
        int c2 = theme.accent2;

        List<Module> filtered = ModuleManager.getModules().stream()
                .filter(m -> m != null && m.getCategory() != null)
                .filter(m -> m.getCategory().equalsIgnoreCase(currentModuleSubTab))
                .filter(m -> m.getName() != null && m.getName().toLowerCase().contains(query))
                .toList();

        int listX = panelX + 16;
        int listY = panelY + 48;
        int listW = panelW - 32;
        int listH = panelH - 58;

        if (filtered.isEmpty()) {
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("Модули не найдены :("), panelX + panelW / 2, panelY + panelH / 2, textColor);
            return;
        }

        context.enableScissor(panelX + 10, listY, panelX + panelW - 10, listY + listH);

        int gap = 8;
        int cardW = (listW - gap) / 2;
        int cardH = 42;
        boolean isHudTab = currentModuleSubTab.equalsIgnoreCase("HUD");

        for (int i = 0; i < filtered.size(); i++) {
            Module mod = filtered.get(i);
            boolean canHasSub = hasSubmenu(mod);
            boolean isSideActive = (activeSideModule == mod);
            boolean isHidden = isHudTab && ModConfig.get() != null && ModConfig.get().isHudHidden(mod.getName());

            int col = i % 2;
            int row = i / 2;
            int cardX = listX + col * (cardW + gap);
            int curY = listY + row * (cardH + gap) - (int) scrollAmount;

            int bgCol = (mod.isEnabled() || isSideActive) ? lerpColor(cardBg, subCardBg, 0.50f) : cardBg;
            if (isHidden) {
                bgCol = lerpColor(bgCol, 0xFF06070B, 0.52f);
            }
            RenderUtils.drawRoundedRect(context, cardX, curY, cardW, cardH, 10, bgCol);

            if (mod.isEnabled()) {
                int barC1 = isHidden ? withAlpha(c1, 95) : c1;
                int barC2 = isHidden ? withAlpha(c2, 95) : c2;
                drawSmoothGradientPill(context, cardX + 5, curY + 9, 3, 24, 1, barC1, barC2);
            }

            int titleOffset = mod.isEnabled() ? 13 : 10;
            int nameC1 = isHidden ? withAlpha(c1, 130) : c1;
            int nameC2 = isHidden ? withAlpha(c2, 130) : c2;
            int nameColor = isHidden ? withAlpha(textColor, 130) : textColor;

            if (canHasSub) {
                boolean hArrow = mouseX >= cardX && mouseX <= cardX + titleOffset + 12 && mouseY >= curY && mouseY <= curY + 21;
                String arrow = isSideActive ? (col == 0 ? "◂" : "▸") : "▸";
                context.drawText(this.textRenderer, cubeText(arrow), cardX + titleOffset, curY + 8,
                        isSideActive ? c2 : (hArrow ? textColor : subTextColor), false);

                if (mod.isEnabled()) {
                    drawGradientText(context, mod.getName(), cardX + titleOffset + 10, curY + 8, nameC1, nameC2, true);
                } else {
                    context.drawTextWithShadow(this.textRenderer, cubeText(mod.getName()), cardX + titleOffset + 10, curY + 8, nameColor);
                }
            } else {
                if (mod.isEnabled()) {
                    drawGradientText(context, mod.getName(), cardX + titleOffset, curY + 8, nameC1, nameC2, true);
                } else {
                    context.drawTextWithShadow(this.textRenderer, cubeText(mod.getName()), cardX + titleOffset, curY + 8, nameColor);
                }
            }

            String keyName = (bindingModule == mod) ? "..." : getKeyName(mod.getKey());
            int bindX = cardX + titleOffset, bindY = curY + 22;
            boolean hBind = mouseX >= bindX && mouseX <= bindX + 44 && mouseY >= bindY && mouseY <= bindY + 13;
            RenderUtils.drawRoundedRect(context, bindX, bindY, 44, 13, 6, hBind ? subCardBg : withAlpha(theme.bg, 220));
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText(keyName), bindX + 22, bindY + 3, hBind ? 0xFFFFFFFF : subTextColor);

            if (canHasSub) {
                context.drawText(this.textRenderer, cubeText("ПКМ"), bindX + 50, bindY + 3, isSideActive ? c2 : 0xFF4D5266, false);
            }

            int togX = cardX + cardW - 36;
            int togY = curY + 14;

            if (isHidden) {
                int eyeX = togX - 24;
                int eyeY = curY + 13;
                boolean hEye = mouseX >= eyeX && mouseX <= eyeX + 18 && mouseY >= eyeY && mouseY <= eyeY + 16;
                drawCrossedEyeIcon(context, eyeX, eyeY, 18, 16, hEye, theme);
            }

            boolean enabled = mod.isEnabled();
            float prog = toggleAnimations.getOrDefault(mod, enabled ? 1.0f : 0.0f);
            prog = lerp(prog, enabled ? 1.0f : 0.0f, 0.32f);
            toggleAnimations.put(mod, prog);

            if (enabled) {
                drawSmoothGradientPill(context, togX, togY, 26, 14, 7,
                        isHidden ? withAlpha(c1, 130) : c1,
                        isHidden ? withAlpha(c2, 130) : c2);
            } else {
                RenderUtils.drawRoundedRect(context, togX, togY, 26, 14, 7, 0xFF232634);
            }
            int knobX = (int) lerp(togX + 2, togX + 14, prog);
            RenderUtils.drawRoundedRect(context, knobX, togY + 2, 10, 10, 5, isHidden ? 0xAAFFFFFF : 0xFFFFFFFF);
        }
        context.disableScissor();
    }

    private void renderMarkersTab(DrawContext context, int panelX, int panelY, int panelW, int panelH, int mouseX, int mouseY, float delta, String query, GuiTheme theme) {
        int cardBg = theme.card;
        int subCardBg = theme.subCard;
        int textColor = theme.text;
        int subTextColor = theme.subText;
        int c1 = theme.accent;
        int c2 = theme.accent2;

        int cx = panelX + 16;
        int cy = panelY + 48;
        int cw = panelW - 32;

        if (currentMarkerSubTab.equals("Настройки")) {
            renderToggleRow(context, cx, cy, cw, "Быстрая метка", quickMarkerMode, cardBg, textColor, c1, c2);
            renderBindRow(context, cx, cy + 40, cw, "Клавиша быстрой метки",
                    bindingMarkerKey ? "..." : getKeyName(markerBindKey), cardBg, subCardBg, textColor);

            RenderUtils.drawRoundedRect(context, cx, cy + 80, cw, 34, 10, cardBg);
            context.drawText(this.textRenderer, cubeText("Цвет новых меток"), cx + 12, cy + 93, textColor, false);
            for (int i = 0; i < markerColors.length; i++) {
                int dotX = cx + cw - 115 + i * 22;
                int dotY = cy + 97;
                if (i == markerColorIndex) {
                    RenderUtils.drawCircle(context, dotX, dotY, 8.5f, 0xFFFFFFFF);
                }
                RenderUtils.drawCircle(context, dotX, dotY, 6.5f, markerColors[i]);
            }
            return;
        }

        int inputW = cw - 156;
        RenderUtils.drawRoundedRect(context, cx, cy, cw, 34, 10, cardBg);
        RenderUtils.drawRoundedRect(context, cx + 8, cy + 6, inputW, 22, 8, withAlpha(theme.bg, 235));
        if (this.markerNameField.isVisible()) {
            this.markerNameField.setX(cx + 14);
            this.markerNameField.setY(cy + 13);
            this.markerNameField.setWidth(inputW - 14);
            if (this.markerNameField.getText().isEmpty() && !this.markerNameField.isFocused()) {
                context.drawText(this.textRenderer, cubeText("Название метки..."), cx + 14, cy + 13, 0xFF555A6E, false);
            }
            this.markerNameField.render(context, mouseX, mouseY, delta);
        }

        int colBtnX = cx + cw - 140, colBtnY = cy + 6;
        RenderUtils.drawRoundedRect(context, colBtnX, colBtnY, 24, 22, 8, subCardBg);
        RenderUtils.drawCircle(context, colBtnX + 12, colBtnY + 11, 6f, markerColors[markerColorIndex]);

        int addX = cx + cw - 110, addY = cy + 6;
        boolean hAdd = mouseX >= addX && mouseX <= addX + 102 && mouseY >= addY && mouseY <= addY + 22;
        drawSmoothGradientPill(context, addX, addY, 102, 22, 8,
                hAdd ? c1 : withAlpha(c1, 0xDD),
                hAdd ? c2 : withAlpha(c2, 0xDD));
        context.drawCenteredTextWithShadow(this.textRenderer, cubeText("+ Позиция"), addX + 51, addY + 7, 0xFFFFFFFF);

        List<MarkerManager.Marker> filtered = MarkerManager.markers.stream()
                .filter(m -> query.isEmpty() || m.name.toLowerCase().contains(query))
                .toList();

        if (filtered.isEmpty()) {
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("У тебя пока-что нету меток :("), panelX + panelW / 2, panelY + 162, textColor);
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("Введи название и нажми «+ Позиция»"), panelX + panelW / 2, panelY + 176, subTextColor);
            return;
        }

        int listY = cy + 42;
        int listH = panelH - (listY - panelY) - 12;
        context.enableScissor(panelX + 10, listY, panelX + panelW - 10, listY + listH);
        int startY = listY - (int) scrollAmount;
        int cardW = (cw - 8) / 2;

        for (int i = 0; i < filtered.size(); i++) {
            MarkerManager.Marker m = filtered.get(i);
            int mx = cx + (i % 2) * (cardW + 8);
            int my = startY + (i / 2) * 50;

            RenderUtils.drawRoundedRect(context, mx, my, cardW, 42, 10, cardBg);
            RenderUtils.drawRoundedRect(context, mx + 6, my + 8, 4, 26, 2, markerColors[markerColorIndex]);
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText(m.visible ? "👁" : "🚫"), mx + 20, my + 8, m.visible ? c2 : 0xFFFF4466);
            context.drawTextWithShadow(this.textRenderer, cubeText(m.name), mx + 34, my + 8, textColor);
            context.drawText(this.textRenderer, cubeText(String.format("%.0f, %.0f, %.0f", m.x, m.y, m.z)), mx + 16, my + 24, subTextColor, false);

            boolean hDel = mouseX >= mx + cardW - 24 && mouseX <= mx + cardW - 4 && mouseY >= my + 4 && mouseY <= my + 22;
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("✕"), mx + cardW - 14, my + 8, hDel ? 0xFFFF4466 : subTextColor);
        }
        context.disableScissor();
    }

    private void renderFriendsTab(DrawContext context, int panelX, int panelY, int panelW, int panelH, int mouseX, int mouseY, float delta, String query, GuiTheme theme) {
        int cardBg = theme.card;
        int textColor = theme.text;
        int subTextColor = theme.subText;
        int c1 = theme.accent;
        int c2 = theme.accent2;

        int cx = panelX + 16;
        int cy = panelY + 48;
        int cw = panelW - 32;

        if (currentFriendSubTab.equals("Настройки")) {
            renderToggleRow(context, cx, cy, cw, "Не бить друзей", FriendManager.protectFriends, cardBg, textColor, c1, c2);
            renderToggleRow(context, cx, cy + 40, cw, "Уведомления о входе друзей", FriendManager.notifyJoin, cardBg, textColor, c1, c2);
            return;
        }

        RenderUtils.drawRoundedRect(context, cx, cy, cw - 36, 28, 10, cardBg);
        if (this.friendNameField.isVisible()) {
            this.friendNameField.setX(cx + 10);
            this.friendNameField.setY(cy + 10);
            this.friendNameField.setWidth(cw - 56);
            if (this.friendNameField.getText().isEmpty() && !this.friendNameField.isFocused()) {
                context.drawText(this.textRenderer, cubeText("Добавить..."), cx + 10, cy + 10, 0xFF555A6E, false);
            }
            this.friendNameField.render(context, mouseX, mouseY, delta);
        }

        int plusX = cx + cw - 28;
        boolean hPlus = mouseX >= plusX && mouseX <= plusX + 28 && mouseY >= cy && mouseY <= cy + 28;
        drawSmoothGradientPill(context, plusX, cy, 28, 28, 10,
                hPlus ? c1 : withAlpha(c1, 0xDD),
                hPlus ? c2 : withAlpha(c2, 0xDD));
        context.drawCenteredTextWithShadow(this.textRenderer, cubeText("+"), plusX + 14, cy + 10, 0xFFFFFFFF);

        List<String> filtered = FriendManager.friends.stream()
                .filter(f -> query.isEmpty() || f.toLowerCase().contains(query))
                .toList();

        if (filtered.isEmpty()) {
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("У тебя пока-что нету друзей :("), panelX + panelW / 2, panelY + 158, textColor);
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("Введи никнейм друга в поле «Добавить» и нажми на плюсик"), panelX + panelW / 2, panelY + 172, subTextColor);
            return;
        }

        int listY = cy + 36;
        int listH = panelH - (listY - panelY) - 12;
        context.enableScissor(panelX + 10, listY, panelX + panelW - 10, listY + listH);
        int startY = listY - (int) scrollAmount;

        for (int i = 0; i < filtered.size(); i++) {
            String friend = filtered.get(i);
            int ry = startY + i * 32;
            RenderUtils.drawRoundedRect(context, cx, ry, cw, 26, 9, cardBg);
            RenderUtils.drawCircle(context, cx + 12, ry + 13, 3.5f, c2);
            context.drawText(this.textRenderer, cubeText(friend), cx + 22, ry + 9, textColor, false);

            boolean hRem = mouseX >= cx + cw - 26 && mouseX <= cx + cw - 4 && mouseY >= ry + 3 && mouseY <= ry + 23;
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("✕"), cx + cw - 15, ry + 9, hRem ? 0xFFFF4466 : subTextColor);
        }
        context.disableScissor();
    }

    private void renderStyleTab(DrawContext context, int panelX, int panelY, int panelW, int panelH, int mouseX, int mouseY, String query, GuiTheme theme) {
        int cardBg = theme.card;
        int subCardBg = theme.subCard;
        int textColor = theme.text;
        int subTextColor = theme.subText;
        int c1 = theme.accent;
        int c2 = theme.accent2;

        int listX = panelX + 16;
        int listY = panelY + 48;
        int listW = panelW - 32;
        int listH = panelH - 58;
        int gap = 8;
        int cardW = (listW - gap) / 2;

        context.enableScissor(panelX + 10, listY, panelX + panelW - 10, listY + listH);
        int startY = listY - (int) scrollAmount;

        if (currentStyleSubTab.equals("Темы")) {
            List<GuiTheme> filtered = THEMES.stream()
                    .filter(t -> query.isEmpty() || t.name.toLowerCase().contains(query))
                    .toList();
            for (int i = 0; i < filtered.size(); i++) {
                GuiTheme t = filtered.get(i);
                int idx = THEMES.indexOf(t);
                boolean isCur = ModConfig.get().currentThemeIndex == idx;

                int tx = listX + (i % 2) * (cardW + gap);
                int ty = startY + (i / 2) * 64;

                RenderUtils.drawRoundedRect(context, tx, ty, cardW, 56, 10, isCur ? lerpColor(cardBg, subCardBg, 0.55f) : cardBg);

                RenderUtils.drawCircle(context, tx + 16, ty + 18, 6.0f, t.accent);
                RenderUtils.drawCircle(context, tx + 29, ty + 18, 5.5f, t.accent2);
                context.drawTextWithShadow(this.textRenderer, cubeText(t.name), tx + 42, ty + 14, textColor);

                int btnW = 64, btnH = 18;
                int bx = tx + cardW - btnW - 8, by = ty + 30;
                if (isCur) {
                    drawSmoothGradientPill(context, bx, by, btnW, btnH, 9, t.accent, t.accent2);
                    context.drawCenteredTextWithShadow(this.textRenderer, cubeText("Активно"), bx + btnW / 2, by + 5, 0xFFFFFFFF);
                } else {
                    boolean hBtn = mouseX >= bx && mouseX <= bx + btnW && mouseY >= by && mouseY <= by + btnH;
                    RenderUtils.drawRoundedRect(context, bx, by, btnW, btnH, 9, hBtn ? lerpColor(subCardBg, t.accent, 0.25f) : subCardBg);
                    context.drawCenteredTextWithShadow(this.textRenderer, cubeText("Выбрать"), bx + btnW / 2, by + 5, textColor);
                }
            }
        } else {
            List<CosmeticItem> filtered = COSMETICS.stream()
                    .filter(c -> query.isEmpty() || c.name.toLowerCase().contains(query) || c.category.toLowerCase().contains(query))
                    .toList();
            for (int i = 0; i < filtered.size(); i++) {
                CosmeticItem item = filtered.get(i);
                boolean eq = ModConfig.get().cosmeticsState.getOrDefault(item.id, false);

                int cx = listX + (i % 2) * (cardW + gap);
                int cy = startY + (i / 2) * 58;

                RenderUtils.drawRoundedRect(context, cx, cy, cardW, 50, 10, eq ? lerpColor(cardBg, subCardBg, 0.55f) : cardBg);

                RenderUtils.drawRoundedRect(context, cx + 8, cy + 8, 34, 34, 9, subCardBg);
                context.drawCenteredTextWithShadow(this.textRenderer, cubeText(item.icon), cx + 25, cy + 21, 0xFFFFFFFF);
                context.drawTextWithShadow(this.textRenderer, cubeText(item.name), cx + 48, cy + 10, textColor);
                context.drawText(this.textRenderer, cubeText(item.category), cx + 48, cy + 22, subTextColor, false);

                int btnW = 58, btnH = 17;
                int bx = cx + cardW - btnW - 8, by = cy + 26;
                if (eq) {
                    drawSmoothGradientPill(context, bx, by, btnW, btnH, 8, c1, c2);
                    context.drawCenteredTextWithShadow(this.textRenderer, cubeText("Надето"), bx + btnW / 2, by + 4, 0xFFFFFFFF);
                } else {
                    boolean hBtn = mouseX >= bx && mouseX <= bx + btnW && mouseY >= by && mouseY <= by + btnH;
                    RenderUtils.drawRoundedRect(context, bx, by, btnW, btnH, 8, hBtn ? lerpColor(subCardBg, c1, 0.25f) : subCardBg);
                    context.drawCenteredTextWithShadow(this.textRenderer, cubeText("Надеть"), bx + btnW / 2, by + 4, textColor);
                }
            }
        }
        context.disableScissor();
    }

    private void renderConfigsTab(DrawContext context, int panelX, int panelY, int panelW, int panelH, int mouseX, int mouseY, float delta, String query, GuiTheme theme) {
        int cardBg = theme.card;
        int subCardBg = theme.subCard;
        int textColor = theme.text;
        int subTextColor = theme.subText;
        int c1 = theme.accent;
        int c2 = theme.accent2;

        int cx = panelX + 16;
        int cy = panelY + 48;
        int cw = panelW - 32;
        int halfW = (cw - 8) / 2;

        RenderUtils.drawRoundedRect(context, cx, cy, halfW, 32, 10, cardBg);
        RenderUtils.drawRoundedRect(context, cx + 6, cy + 5, halfW - 68, 22, 7, withAlpha(theme.bg, 235));
        if (this.createConfigField.isVisible()) {
            this.createConfigField.setX(cx + 10);
            this.createConfigField.setY(cy + 12);
            this.createConfigField.setWidth(halfW - 76);
            if (this.createConfigField.getText().isEmpty() && !this.createConfigField.isFocused()) {
                context.drawText(this.textRenderer, cubeText("Новый конфиг..."), cx + 10, cy + 12, 0xFF555A6E, false);
            }
            this.createConfigField.render(context, mouseX, mouseY, delta);
        }
        int cBtnX = cx + halfW - 58;
        drawSmoothGradientPill(context, cBtnX, cy + 5, 52, 22, 7, c1, c2);
        context.drawCenteredTextWithShadow(this.textRenderer, cubeText("Создать"), cBtnX + 26, cy + 12, 0xFFFFFFFF);

        int cx2 = cx + halfW + 8;
        RenderUtils.drawRoundedRect(context, cx2, cy, halfW, 32, 10, cardBg);
        RenderUtils.drawRoundedRect(context, cx2 + 6, cy + 5, halfW - 68, 22, 7, withAlpha(theme.bg, 235));
        if (this.loadCodeConfigField.isVisible()) {
            this.loadCodeConfigField.setX(cx2 + 10);
            this.loadCodeConfigField.setY(cy + 12);
            this.loadCodeConfigField.setWidth(halfW - 76);
            if (this.loadCodeConfigField.getText().isEmpty() && !this.loadCodeConfigField.isFocused()) {
                context.drawText(this.textRenderer, cubeText("Код конфига..."), cx2 + 10, cy + 12, 0xFF555A6E, false);
            }
            this.loadCodeConfigField.render(context, mouseX, mouseY, delta);
        }
        int lBtnX = cx2 + halfW - 58;
        RenderUtils.drawRoundedRect(context, lBtnX, cy + 5, 52, 22, 7, subCardBg);
        context.drawCenteredTextWithShadow(this.textRenderer, cubeText("Импорт"), lBtnX + 26, cy + 12, textColor);

        int fy = cy + 38;
        String[] filters = {"Все", "Мои", "Сохранённые"};
        for (int i = 0; i < filters.length; i++) {
            int fx = cx + i * 74;
            boolean act = configFilter.equals(filters[i]);
            if (act) {
                drawSmoothGradientPill(context, fx, fy, 68, 18, 9, c1, c2);
                context.drawCenteredTextWithShadow(this.textRenderer, cubeText(filters[i]), fx + 34, fy + 5, 0xFFFFFFFF);
            } else {
                RenderUtils.drawRoundedRect(context, fx, fy, 68, 18, 9, subCardBg);
                context.drawCenteredTextWithShadow(this.textRenderer, cubeText(filters[i]), fx + 34, fy + 5, subTextColor);
            }
        }

        int listY = fy + 24;
        int listH = panelH - (listY - panelY) - 12;
        context.enableScissor(panelX + 10, listY, panelX + panelW - 10, listY + listH);
        int startY = listY - (int) scrollAmount;

        for (int i = 0; i < configItems.size(); i++) {
            ConfigItem cfg = configItems.get(i);
            if (!query.isEmpty() && !cfg.name.toLowerCase().contains(query)) continue;
            int iy = startY + i * 44;

            RenderUtils.drawRoundedRect(context, cx, iy, cw, 38, 10, cardBg);
            context.drawText(this.textRenderer, cubeText(cfg.timeAgo), cx + 12, iy + 7, subTextColor, false);
            context.drawTextWithShadow(this.textRenderer, cubeText(cfg.name), cx + 12, iy + 20, textColor);

            // Кнопки: загрузить, поделиться, переименовать (если не системный), удалить (если не системный)
            int btnY = iy + 8;
            int bLoadX = cx + cw - 36 * 5 - 8;
            boolean hLoad = mouseX >= bLoadX && mouseX <= bLoadX + 30 && mouseY >= btnY && mouseY <= btnY + 22;
            RenderUtils.drawRoundedRect(context, bLoadX, btnY, 30, 22, 8, hLoad ? c2 : subCardBg);
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("⬇"), bLoadX + 15, btnY + 7, textColor);

            int bSaveX = bLoadX + 34;
            boolean hSave = mouseX >= bSaveX && mouseX <= bSaveX + 30 && mouseY >= btnY && mouseY <= btnY + 22;
            RenderUtils.drawRoundedRect(context, bSaveX, btnY, 30, 22, 8, hSave ? 0xFF55FF88 : subCardBg);
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("💾"), bSaveX + 15, btnY + 7, textColor);

            int bShareX = bSaveX + 34;
            boolean hShare = mouseX >= bShareX && mouseX <= bShareX + 30 && mouseY >= btnY && mouseY <= btnY + 22;
            RenderUtils.drawRoundedRect(context, bShareX, btnY, 30, 22, 8, hShare ? c1 : subCardBg);
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("🔗"), bShareX + 15, btnY + 7, textColor);

            int bRenameX = bShareX + 34;
            if (!cfg.isSystem) {
                boolean hRen = mouseX >= bRenameX && mouseX <= bRenameX + 26 && mouseY >= btnY && mouseY <= btnY + 22;
                RenderUtils.drawRoundedRect(context, bRenameX, btnY, 26, 22, 8, hRen ? 0xFFFFCC00 : subCardBg);
                context.drawCenteredTextWithShadow(this.textRenderer, cubeText("✏"), bRenameX + 13, btnY + 7, textColor);
            }

            int bDelX = bRenameX + 30;
            if (!cfg.isSystem) {
                boolean hDel = mouseX >= bDelX && mouseX <= bDelX + 26 && mouseY >= btnY && mouseY <= btnY + 22;
                RenderUtils.drawRoundedRect(context, bDelX, btnY, 26, 22, 8, hDel ? 0xFFFF3366 : subCardBg);
                context.drawCenteredTextWithShadow(this.textRenderer, cubeText("🗑"), bDelX + 13, btnY + 7, textColor);
            }
        }
        context.disableScissor();
    }


    private void renderCubeAiTab(
            DrawContext context,
            int panelX,
            int panelY,
            int panelW,
            int panelH,
            int mouseX,
            int mouseY,
            float delta,
            GuiTheme theme
    ) {
        int x = panelX + 16;
        int width = panelW - 32;

        // Область ответа
        int responseY = panelY + 48;
        int responseHeight = 154;

        // Поле ввода и кнопка
        int inputY = panelY + 218;
        int sendWidth = 52;
        int gap = 6;
        int inputBoxWidth = width - sendWidth - gap;
        int sendX = x + inputBoxWidth + gap;

        // Фон ответа
        RenderUtils.drawRoundedRect(
                context,
                x,
                responseY,
                width,
                responseHeight,
                10,
                withAlpha(theme.bg, 240)
        );

        // Текст ответа
        String answer = CubeAiService.getLatestAnswer();

        if (answer.isBlank()) {
            answer = CubeAiService.isBusy()
                    ? "Думаю..."
                    : "";
        }

        if (answer.length() > 1600) {
            answer = answer.substring(0, 1600) + "...";
        }

        int textX = x + 12;
        int textY = responseY + 12;
        int textWidth = width - 24;

        List<OrderedText> lines = this.textRenderer.wrapLines(
                cubeText(answer),
                textWidth
        );

        context.enableScissor(
                x + 6,
                responseY + 6,
                x + width - 6,
                responseY + responseHeight - 6
        );

        for (int i = 0; i < Math.min(lines.size(), 10); i++) {
            context.drawTextWithShadow(
                    this.textRenderer,
                    lines.get(i),
                    textX,
                    textY + i * 11,
                    theme.text
            );
        }

        context.disableScissor();

        // Поле ввода
        RenderUtils.drawRoundedRect(
                context,
                x,
                inputY,
                inputBoxWidth,
                30,
                8,
                theme.card
        );

        if (aiInputField != null) {
            aiInputField.setX(x + 9);
            aiInputField.setY(inputY + 7);
            aiInputField.setWidth(inputBoxWidth - 18);

            if (aiInputField.getText().isEmpty()
                    && !aiInputField.isFocused()) {
                context.drawText(
                        this.textRenderer,
                        cubeText("Напишите сообщение..."),
                        x + 9,
                        inputY + 10,
                        theme.subText,
                        false
                );
            }

            aiInputField.render(context, mouseX, mouseY, delta);
        }

        // Маленькая кнопка отправки
        boolean sendHovered =
                mouseX >= sendX
                        && mouseX <= sendX + sendWidth
                        && mouseY >= inputY
                        && mouseY <= inputY + 30;

        RenderUtils.drawRoundedRect(
                context,
                sendX,
                inputY,
                sendWidth,
                30,
                8,
                sendHovered ? theme.accent : theme.subCard
        );

        context.drawCenteredTextWithShadow(
                this.textRenderer,
                cubeText("↑"),
                sendX + sendWidth / 2,
                inputY + 10,
                theme.text
        );
    }


    private void submitAiQuestion() {
        if (aiInputField == null || aiInputField.getText().isBlank()) {
            return;
        }
        aiLocalStatus = "";
        CubeAiService.ask(aiInputField.getText(), getAiGameContext());
        aiInputField.setText("");
    }

    private String getAiGameContext() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.world == null) {
            return "Minecraft " + (mc == null ? "unknown" : mc.getGameVersion())
                    + "; активный мир не открыт.";
        }

        var pos = mc.player.getBlockPos();
        return "Версия: " + mc.getGameVersion()
                + "; измерение: " + mc.world.getRegistryKey().getValue()
                + "; координаты: " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ()
                + "; здоровье: " + Math.round(mc.player.getHealth())
                + "/" + Math.round(mc.player.getMaxHealth()) + ".";
    }

    private void enableAiOptimizations() {
        Module optimizer = ModuleManager.getModule("Optimizations");
        if (optimizer == null) {
            aiLocalStatus = "Модуль Optimizations недоступен.";
            return;
        }
        if (!optimizer.isEnabled()) {
            optimizer.setEnabled(true);
            aiLocalStatus = "Профиль производительности применён.";
        } else {
            aiLocalStatus = "Профиль производительности уже включён.";
        }
    }

    private void renderSettingsTab(DrawContext context, int panelX, int panelY, int panelW, int panelH, int mouseX, int mouseY, GuiTheme theme) {
        int cardBg = theme.card;
        int subCardBg = theme.subCard;
        int textColor = theme.text;
        int subTextColor = theme.subText;
        int c1 = theme.accent;
        int c2 = theme.accent2;

        int cx = panelX + 16;
        int cy = panelY + 48;
        int cw = panelW - 32;

        if (currentSettingsSubTab.equals("Интерфейс")) {
            RenderUtils.drawRoundedRect(context, cx, cy, cw, 44, 10, cardBg);
            context.drawText(this.textRenderer, cubeText("Размер интерфейса"), cx + 12, cy + 9, textColor, false);
            context.drawText(this.textRenderer, cubeText(String.format("%.2fx", getCustomUiScale())), cx + 12, cy + 24, c2, false);
            int sliderX = panelX + 280, sliderW = 204;
            RenderUtils.drawRoundedRect(context, sliderX, cy + 18, sliderW, 6, 3, subCardBg);
            float sFrac = MathHelper.clamp(ModConfig.get().selectedScaleIndex / 4.0f, 0.0f, 1.0f);
            int sFill = (int) (sliderW * sFrac);
            if (sFill >= 6) {
                drawSmoothGradientPill(context, sliderX, cy + 18, sFill, 6, 3, c1, c2);
            }
            RenderUtils.drawCircle(context, sliderX + sFill, cy + 21, 5.5f, 0xFFFFFFFF);

            int y2 = cy + 52;
            RenderUtils.drawRoundedRect(context, cx, y2, cw, 44, 10, cardBg);
            context.drawText(this.textRenderer, cubeText("Прозрачность UI"), cx + 12, y2 + 9, textColor, false);
            int pct = (int) ((ModConfig.get().uiOpacity / 255.0f) * 100);
            context.drawText(this.textRenderer, cubeText(pct + "%"), cx + 12, y2 + 24, c1, false);
            RenderUtils.drawRoundedRect(context, sliderX, y2 + 18, sliderW, 6, 3, subCardBg);
            float oFrac = MathHelper.clamp((ModConfig.get().uiOpacity - 25) / 230.0f, 0.0f, 1.0f);
            int oFill = (int) (sliderW * oFrac);
            if (oFill >= 6) {
                drawSmoothGradientPill(context, sliderX, y2 + 18, oFill, 6, 3, c1, c2);
            }
            RenderUtils.drawCircle(context, sliderX + oFill, y2 + 21, 5.5f, 0xFFFFFFFF);

            int y3 = cy + 104;
            renderBindRow(context, cx, y3, cw, "Клавиша меню визуалов",
                    bindingGuiKey ? "..." : getKeyName(ModConfig.get().openGuiKey), cardBg, subCardBg, textColor);

            int y4 = cy + 146;
            int half = (cw - 8) / 2;

            int rx = cx + half + 8;
            boolean hReset = mouseX >= rx && mouseX <= rx + half && mouseY >= y4 && mouseY <= y4 + 32;
            RenderUtils.drawRoundedRect(context, rx, y4, half, 32, 10, hReset ? subCardBg : cardBg);
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("⚓ Сбросить док вниз"), rx + half / 2, y4 + 12, textColor);

        } else if (currentSettingsSubTab.equals("Уведомления")) {
            RenderUtils.drawRoundedRect(context, cx, cy, cw, 28, 10, cardBg);
            context.drawText(this.textRenderer, cubeText("История уведомлений (" + guiNotifications.size() + ")"), cx + 12, cy + 10, textColor, false);

            int clrX = cx + cw - 78;
            boolean hClr = mouseX >= clrX && mouseX <= clrX + 70 && mouseY >= cy + 5 && mouseY <= cy + 23;
            RenderUtils.drawRoundedRect(context, clrX, cy + 5, 70, 18, 9, hClr ? 0xFFFF3366 : subCardBg);
            context.drawCenteredTextWithShadow(this.textRenderer, cubeText("Очистить"), clrX + 35, cy + 10, textColor);

            if (guiNotifications.isEmpty()) {
                context.drawCenteredTextWithShadow(this.textRenderer, cubeText("Уведомлений пока нет"), panelX + panelW / 2, panelY + 160, subTextColor);
                return;
            }

            int listY = cy + 36;
            int listH = panelH - (listY - panelY) - 12;
            context.enableScissor(panelX + 10, listY, panelX + panelW - 10, listY + listH);
            int startY = listY - (int) scrollAmount;

            for (int i = 0; i < guiNotifications.size(); i++) {
                GuiNotification n = guiNotifications.get(i);
                int ny = startY + i * 38;
                RenderUtils.drawRoundedRect(context, cx, ny, cw, 32, 10, cardBg);
                RenderUtils.drawRoundedRect(context, cx + 6, ny + 7, 3, 18, 1, n.color);
                context.drawTextWithShadow(this.textRenderer, cubeText(n.title), cx + 16, ny + 6, n.color);
                context.drawText(this.textRenderer, cubeText(n.description), cx + 16, ny + 18, subTextColor, false);

                boolean hDel = mouseX >= cx + cw - 26 && mouseX <= cx + cw - 6 && mouseY >= ny + 6 && mouseY <= ny + 26;
                context.drawCenteredTextWithShadow(this.textRenderer, cubeText("✕"), cx + cw - 16, ny + 12, hDel ? 0xFFFF4466 : subTextColor);
            }
            context.disableScissor();

        } else if (currentSettingsSubTab.equals("Профиль")) {
            RenderUtils.drawRoundedRect(context, cx, cy, cw, 56, 10, cardBg);
            CustomMainMenuScreen.LauncherProfile profile = CustomMainMenuScreen.getLauncherProfile();
            String gameNick = this.client != null && this.client.player != null
                    ? this.client.player.getName().getString()
                    : this.client != null ? this.client.getSession().getUsername() : "Player";
            String shownNick = profile.authenticated() ? profile.username() : gameNick;
            PlayerListEntry entry = this.client != null && this.client.player != null
                    && this.client.getNetworkHandler() != null
                    ? this.client.getNetworkHandler().getPlayerListEntry(this.client.player.getUuid())
                    : null;
            if (entry != null) {
                PlayerSkinDrawer.draw(context, entry.getSkinTextures(), cx + 12, cy + 12, 32);
            } else {
                var skin = CustomMainMenuScreen.getMinecraftAvatarSkin();
                if (skin != null) {
                    PlayerSkinDrawer.draw(context, skin, cx + 12, cy + 12, 32);
                } else {
                    RenderUtils.drawRoundedRect(context, cx + 12, cy + 12, 32, 32, 8, subCardBg);
                }
            }
            context.drawTextWithShadow(this.textRenderer, cubeText(shownNick), cx + 54, cy + 9, textColor);
            context.drawText(this.textRenderer, cubeText(profile.authenticated() ? profile.role() : profile.status()),
                    cx + 54, cy + 22, c2, false);
            String gameVersion = "Minecraft " + (this.client != null ? this.client.getGameVersion() : "1.21.11");
            context.drawText(this.textRenderer, cubeText(gameVersion), cx + 54, cy + 36, subTextColor, false);

            String[] labels = {"▶ YouTube", "✈ Telegram", "🎮 Discord", "⚙ Поддержка"};
            for (int i = 0; i < labels.length; i++) {
                int sy = cy + 66 + i * 36;
                boolean hov = mouseX >= cx && mouseX <= cx + cw && mouseY >= sy && mouseY <= sy + 30;
                RenderUtils.drawRoundedRect(context, cx, sy, cw, 30, 10, hov ? subCardBg : cardBg);
                context.drawCenteredTextWithShadow(this.textRenderer, cubeText(labels[i]), cx + cw / 2, sy + 11, hov ? c2 : textColor);
            }
        }
    }

    private void renderToggleRow(DrawContext context, int x, int y, int w, String label, boolean state, int cardBg, int textColor, int c1, int c2) {
        RenderUtils.drawRoundedRect(context, x, y, w, 34, 10, cardBg);
        context.drawText(this.textRenderer, cubeText(label), x + 12, y + 13, textColor, false);
        int togX = x + w - 40, togY = y + 10;
        if (state) {
            drawSmoothGradientPill(context, togX, togY, 26, 14, 7, c1, c2);
        } else {
            RenderUtils.drawRoundedRect(context, togX, togY, 26, 14, 7, 0xFF232634);
        }
        RenderUtils.drawRoundedRect(context, state ? togX + 14 : togX + 2, togY + 2, 10, 10, 5, 0xFFFFFFFF);
    }

    private void renderBindRow(DrawContext context, int x, int y, int w, String label, String keyName, int cardBg, int subCardBg, int textColor) {
        RenderUtils.drawRoundedRect(context, x, y, w, 34, 10, cardBg);
        context.drawText(this.textRenderer, cubeText(label), x + 12, y + 13, textColor, false);
        int bx = x + w - 88, by = y + 7;
        RenderUtils.drawRoundedRect(context, bx, by, 76, 20, 8, subCardBg);
        context.drawCenteredTextWithShadow(this.textRenderer, cubeText(keyName), bx + 38, by + 6, textColor);
    }


    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int panelW = PANEL_W, panelH = PANEL_H;
        int panelX = (this.width - panelW) / 2;
        int panelY = (this.height - panelH) / 2 - 4;
        float finalScale = currentScaleAnim * getCustomUiScale();
        float centerX = panelX + panelW / 2.0f;
        float centerY = panelY + panelH / 2.0f;
        int adjX = (int) ((mouseX - centerX) / finalScale + centerX);
        int adjY = (int) ((mouseY - centerY) / finalScale + centerY);

        if (activeSideModule != null && currentDockTab.equals("Modules") && sidePanelAnim > 0.2f) {
            int[] rect = getSidePanelRect(panelX, panelY, panelW, panelH);
            if (adjX >= rect[0] && adjX <= rect[0] + rect[2] && adjY >= rect[1] && adjY <= rect[1] + rect[3]) {
                int maxSide = getSideMaxScroll();
                sideTargetScroll = MathHelper.clamp(sideTargetScroll - (verticalAmount * 22), 0, maxSide);
                return true;
            }
        }

        int max = getMaxScroll();
        targetScrollAmount = MathHelper.clamp(targetScrollAmount - (verticalAmount * 24), 0, max);
        return true;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double rawX = click.x(), rawY = click.y();
        int button = click.button();

        int panelW = PANEL_W, panelH = PANEL_H;
        int panelX = (this.width - panelW) / 2;
        int panelY = (this.height - panelH) / 2 - 4;

        float finalScale = currentScaleAnim * getCustomUiScale();
        float centerX = panelX + panelW / 2.0f;
        float centerY = panelY + panelH / 2.0f;

        int mouseX = (int) ((rawX - centerX) / finalScale + centerX);
        int mouseY = (int) ((rawY - centerY) / finalScale + centerY);

        GuiTheme theme = getCurrentTheme();

        if (profileDialogOpen) {
            int modalW = 300;
            int modalH = 132;
            int modalX = panelX + (panelW - modalW) / 2;
            int modalY = panelY + (panelH - modalH) / 2;
            int buttonY = modalY + modalH - 28;
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT
                    && mouseX >= modalX + 14 && mouseX <= modalX + 138
                    && mouseY >= buttonY && mouseY <= buttonY + 20) {
                CustomMainMenuScreen.requestLauncherProfile(true);
            } else if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT
                    && (mouseX < modalX || mouseX > modalX + modalW
                    || mouseY < modalY || mouseY > modalY + modalH
                    || (mouseX >= modalX + modalW - 104 && mouseY >= buttonY))) {
                profileDialogOpen = false;
            }
            return true;
        }

        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT
                && mouseX >= profileBadgeX && mouseX <= profileBadgeX + profileBadgeW
                && mouseY >= profileBadgeY && mouseY <= profileBadgeY + profileBadgeH) {
            profileDialogOpen = true;
            CustomMainMenuScreen.requestLauncherProfile(false);
            return true;
        }

        if (shareModalOpen) {
            int mWidth = 300, mHeight = 210;
            int mX = panelX + (panelW - mWidth) / 2;
            int mY = panelY + (panelH - mHeight) / 2;

            // Минус/плюс ключей
            if (mouseX >= mX + 120 && mouseX <= mX + 140 && mouseY >= mY + 30 && mouseY <= mY + 46) {
                keyCount = Math.max(1, keyCount - 1);
                playCustomSound(SoundType.SLIDER_TICK);
                return true;
            }
            if (mouseX >= mX + 170 && mouseX <= mX + 190 && mouseY >= mY + 30 && mouseY <= mY + 46) {
                keyCount = Math.min(10, keyCount + 1);
                playCustomSound(SoundType.SLIDER_TICK);
                return true;
            }
            // Минус/плюс использований
            if (mouseX >= mX + 160 && mouseX <= mX + 180 && mouseY >= mY + 54 && mouseY <= mY + 70) {
                keyUses = Math.max(1, keyUses - 1);
                playCustomSound(SoundType.SLIDER_TICK);
                return true;
            }
            if (mouseX >= mX + 210 && mouseX <= mX + 230 && mouseY >= mY + 54 && mouseY <= mY + 70) {
                keyUses = Math.min(100, keyUses + 1);
                playCustomSound(SoundType.SLIDER_TICK);
                return true;
            }
            // Сгенерировать
            if (mouseX >= mX + 18 && mouseX <= mX + mWidth - 18 && mouseY >= mY + 80 && mouseY <= mY + 102) {
                generatedKeys.clear();
                generatedKeys.addAll(ConfigManager.generateKeys(shareTargetConfig, keyCount, keyUses));
                playCustomSound(SoundType.ACTION_SAVE);
                return true;
            }
            // Скопировать
            // Скопировать все
            if (mouseX >= mX + 18 && mouseX <= mX + 138 && mouseY >= mY + mHeight - 30 && mouseY <= mY + mHeight - 8) {
                if (this.client != null) {
                    String all = String.join("\n", generatedKeys);
                    this.client.keyboard.setClipboard(all);
                }
                addGuiNotification("Ключи скопированы", String.valueOf(generatedKeys.size()), theme.accent2);
                playCustomSound(SoundType.ACTION_SAVE);
                return true;
            }

            // Копировать отдельный ключ
            int shownKeys = Math.min(generatedKeys.size(), 3);
            for (int i = 0; i < shownKeys; i++) {
                int copyX = mX + mWidth - 50;
                int copyY = mY + 122 + i * 12;
                if (mouseX >= copyX && mouseX <= copyX + 30 && mouseY >= copyY && mouseY <= copyY + 12) {
                    if (this.client != null) {
                        this.client.keyboard.setClipboard(generatedKeys.get(i));
                    }
                    addGuiNotification("Ключ скопирован", generatedKeys.get(i), theme.accent2);
                    playCustomSound(SoundType.ACTION_SAVE);
                    return true;
                }
            }
            // Закрыть
            if (mouseX >= mX + 150 && mouseX <= mX + 280 && mouseY >= mY + mHeight - 30 && mouseY <= mY + mHeight - 8) {
                shareModalOpen = false;
                generatedKeys.clear();
                playCustomSound(SoundType.SECTION_TOGGLE);
                return true;
            }
            return true;
        }

        if (renameModalOpen) {
            int mWidth = 240, mHeight = 120;
            int mX = panelX + (panelW - mWidth) / 2;
            int mY = panelY + (panelH - mHeight) / 2;

            // Сохранить
            if (mouseX >= mX + 14 && mouseX <= mX + 114 && mouseY >= mY + mHeight - 30 && mouseY <= mY + mHeight - 8) {
                String newName = this.renameConfigField != null ? this.renameConfigField.getText().trim() : "";
                if (!newName.isEmpty()) {
                    ConfigManager.renameConfig(renameTargetConfig, newName);
                    for (ConfigItem ci : configItems) {
                        if (ci.name.equals(renameTargetConfig)) {
                            ci.name = newName;
                            break;
                        }
                    }
                    addGuiNotification("Конфиг переименован", renameTargetConfig + " → " + newName, theme.accent2);
                    playCustomSound(SoundType.ACTION_SAVE);
                    saveAllConfigs();
                }
                renameModalOpen = false;
                if (this.renameConfigField != null) this.renameConfigField.setText("");
                return true;
            }
            // Отмена
            if (mouseX >= mX + mWidth - 114 && mouseX <= mX + mWidth - 14 && mouseY >= mY + mHeight - 30 && mouseY <= mY + mHeight - 8) {
                renameModalOpen = false;
                if (this.renameConfigField != null) this.renameConfigField.setText("");
                playCustomSound(SoundType.SECTION_TOGGLE);
                return true;
            }
            return true;
        }

        if (activeSideModule != null && currentDockTab.equals("Modules") && sidePanelAnim > 0.2f) {
            int[] rect = getSidePanelRect(panelX, panelY, panelW, panelH);
            int sx = rect[0], sy = rect[1], sw = rect[2], sh = rect[3];
            if (mouseX >= sx && mouseX <= sx + sw && mouseY >= sy && mouseY <= sy + sh) {
                int closeX = sx + sw - 22, closeY = sy + 9;
                if (mouseX >= closeX && mouseX <= closeX + 16 && mouseY >= closeY && mouseY <= closeY + 16) {
                    activeSideModule = null;
                    playCustomSound(SoundType.SECTION_TOGGLE);
                    return true;
                }
                if (button == 0) {
                    int subX = sx + 8;
                    int subY = sy + 36 - (int) sideScrollAmount;
                    String lower = activeSideModule.getName().toLowerCase();
                    boolean handled = false;
                    if (lower.contains("watermark")) handled = SubmenuSettings.clickWatermark(mouseX, mouseY, subX, subY);
                    else if (lower.contains("better near")) handled = SubmenuSettings.clickBetterNear(mouseX, mouseY, subX, subY);
                    else if (lower.contains("target esp")) handled = SubmenuSettings.clickTargetEsp(mouseX, mouseY, subX, subY);
                    else if (lower.contains("inventory hud")) handled = SubmenuSettings.clickInventoryHud(mouseX, mouseY, subX, subY);
                    else if (lower.contains("no fluid")) handled = SubmenuSettings.clickNoFluid(mouseX, mouseY, subX, subY);
                    else if (lower.contains("block outline")) {
                        handled = SubmenuSettings.clickBlockOutline(
                                mouseX, mouseY, subX, subY
                        );
                    }
                    else if (lower.contains("world particles")) {
                        handled = SubmenuSettings.clickWorldParticles(mouseX, mouseY, subX, subY);
                    }
                    else if (lower.contains("jump circle")) {
                        handled = SubmenuSettings.clickJumpCircle(mouseX, mouseY, subX, subY);
                    }
                    else if (lower.contains("zoom")) {
                        handled = SubmenuSettings.clickZoom(mouseX, mouseY, subX, subY);
                    }

                    if (handled) {
                        draggingSideSlider = true;
                        playCustomSound(SoundType.SUBMENU);
                    }
                }
                return true;
            }
        }

        int dx = Math.round(dockAnimX);
        int dy = Math.round(dockAnimY);
        int dw = Math.round(dockAnimW);
        int dh = Math.round(dockAnimH);
        if (mouseX >= dx && mouseX <= dx + dw && mouseY >= dy && mouseY <= dy + dh) {
            boolean vertical = dockPosition != DockPosition.BOTTOM;
            int pad = 6;
            int handleW = vertical ? (dw - pad * 2) : 14;
            int handleH = vertical ? 14 : (dh - pad * 2);

            if (mouseX >= dx && mouseX <= dx + pad + handleW && mouseY >= dy && mouseY <= dy + pad + handleH) {
                isDraggingDock = true;
                dragOffsetX = mouseX - dockAnimX;
                dragOffsetY = mouseY - dockAnimY;
                playCustomSound(SoundType.SUBMENU);
                return true;
            }

            dockPressPending = true;
            dockPressStartX = mouseX;
            dockPressStartY = mouseY;
            dragOffsetX = mouseX - dockAnimX;
            dragOffsetY = mouseY - dockAnimY;

            String[] tabIds = {"Modules", "Markers", "Friends", "Style", "Configs", "Settings", "Cube AI"};
            int btnSize = 26, gap = 6, startOffset = 18;
            for (int i = 0; i < tabIds.length; i++) {
                int bx = vertical ? (dx + pad) : (dx + pad + startOffset + i * (btnSize + gap));
                int by = vertical ? (dy + pad + startOffset + i * (btnSize + gap)) : (dy + pad);
                if (mouseX >= bx && mouseX <= bx + btnSize && mouseY >= by && mouseY <= by + btnSize) {
                    switchDockTab(tabIds[i]);
                    return true;
                }
            }
            return true;
        }

        unfocusAllFields();
        if (currentDockTab.equals("Cube AI")) {
            if (handleFieldClick(aiInputField, mouseX, mouseY)) return true;

            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                int aiX = panelX + 16;
                int inputY = panelY + 206;
                int sendX = aiX + 350;
                int voiceX = sendX + 64;
                int actionY = panelY + 244;
                if (mouseX >= sendX && mouseX <= sendX + 58
                        && mouseY >= inputY && mouseY <= inputY + 30) {
                    submitAiQuestion();
                    return true;
                }
                if (mouseX >= voiceX && mouseX <= voiceX + 70
                        && mouseY >= inputY && mouseY <= inputY + 30) {
                    aiLocalStatus = "";
                    CubeAiService.askByVoice(getAiGameContext());
                    return true;
                }
                if (mouseX >= aiX && mouseX <= aiX + 150
                        && mouseY >= actionY && mouseY <= actionY + 22) {
                    enableAiOptimizations();
                    return true;
                }
            }
        }
        if (handleFieldClick(this.searchField, mouseX, mouseY)) return true;
        if (handleFieldClick(this.markerNameField, mouseX, mouseY)) return true;
        if (handleFieldClick(this.friendNameField, mouseX, mouseY)) return true;
        if (handleFieldClick(this.createConfigField, mouseX, mouseY)) return true;
        if (handleFieldClick(this.loadCodeConfigField, mouseX, mouseY)) return true;

        int hy = panelY + 14;
        int closeX = panelX + panelW - 26;
        if (mouseX >= closeX && mouseX <= closeX + 18 && mouseY >= hy && mouseY <= hy + 18) {
            CubeAiService.cancelVoiceRecording();
            playCustomSound(SoundType.SECTION_TOGGLE);
            isClosing = true;
            return true;
        }

        int hudX = closeX - 24;
        if (mouseX >= hudX && mouseX <= hudX + 18 && mouseY >= hy && mouseY <= hy + 18) {
            playCustomSound(SoundType.TAB_SWITCH);
            if (this.client != null) this.client.setScreen(new HudMoveScreen());
            return true;
        }

        String[] subTabs = switch (currentDockTab) {
            case "Modules" -> new String[]{"Visuals", "HUD", "Utilities"};
            case "Markers" -> new String[]{"Метки", "Настройки"};
            case "Friends" -> new String[]{"Друзья", "Настройки"};
            case "Style" -> new String[]{"Темы", "Косметика"};
            case "Settings" -> new String[]{"Интерфейс", "Уведомления", "Профиль"};
            default -> new String[]{};
        };
        int curX = panelX + 16;
        for (String tab : subTabs) {
            int tw = this.textRenderer.getWidth(cubeText(tab));
            if (mouseX >= curX - 2 && mouseX <= curX + tw + 4 && mouseY >= hy - 2 && mouseY <= hy + 18) {
                switchSubTab(tab);
                return true;
            }
            curX += tw + 20;
        }

        String query = querySafe();
        int cx = panelX + 16;
        int cy = panelY + 48;
        int cw = panelW - 32;

        if (currentDockTab.equals("Modules")) {
            List<Module> filtered = ModuleManager.getModules().stream()
                    .filter(m -> m != null && m.getCategory() != null)
                    .filter(m -> m.getCategory().equalsIgnoreCase(currentModuleSubTab))
                    .filter(m -> m.getName() != null && m.getName().toLowerCase().contains(query))
                    .toList();

            int gap = 8;
            int cardW = (cw - gap) / 2;
            int cardH = 42;
            boolean isHudTab = currentModuleSubTab.equalsIgnoreCase("HUD");

            for (int i = 0; i < filtered.size(); i++) {
                Module mod = filtered.get(i);
                boolean canHasSub = hasSubmenu(mod);
                boolean isHidden = isHudTab && ModConfig.get() != null && ModConfig.get().isHudHidden(mod.getName());

                int col = i % 2;
                int row = i / 2;
                int cardX = cx + col * (cardW + gap);
                int cardY = cy + row * (cardH + gap) - (int) scrollAmount;

                if (mouseY < cy || mouseY > panelY + panelH - 10) continue;

                if (mouseX >= cardX && mouseX <= cardX + cardW && mouseY >= cardY && mouseY <= cardY + cardH) {
                    int togX = cardX + cardW - 36;

                    if (isHidden && button == 0) {
                        int eyeX = togX - 24;
                        int eyeY = cardY + 13;
                        if (mouseX >= eyeX && mouseX <= eyeX + 18 && mouseY >= eyeY && mouseY <= eyeY + 16) {
                            ModConfig.get().setHudHidden(mod.getName(), false);
                            playCustomSound(SoundType.MODULE_ON);
                            saveAllConfigs();
                            return true;
                        }
                    }

                    int titleOffset = mod.isEnabled() ? 13 : 10;
                    boolean clickedArrow = (button == 0) && canHasSub
                            && mouseX >= cardX && mouseX <= cardX + titleOffset + 12
                            && mouseY >= cardY && mouseY <= cardY + 21;

                    if ((button == 1 && canHasSub) || clickedArrow) {
                        if (activeSideModule == mod) {
                            activeSideModule = null;
                            playCustomSound(SoundType.SECTION_TOGGLE);
                        } else {
                            activeSideModule = mod;
                            sidePanelOnRight = (col == 1);
                            sidePanelAnim = 0.0f;
                            sideScrollAmount = 0;
                            sideTargetScroll = 0;
                            playCustomSound(SoundType.SUBMENU);
                        }
                        return true;
                    }

                    if (button == 0 && mouseX >= cardX + titleOffset && mouseX <= cardX + titleOffset + 44
                            && mouseY >= cardY + 22 && mouseY <= cardY + 35) {
                        bindingModule = mod;
                        playCustomSound(SoundType.SUBMENU);
                        return true;
                    }

                    if (button == 0 && mouseX >= togX - 2 && mouseX <= togX + 28 && mouseY >= cardY + 11 && mouseY <= cardY + 31) {
                        mod.toggle();
                        if (ModConfig.get() != null) {
                            ModConfig.get().syncHudFlag(mod.getName(), mod.isEnabled());
                        }
                        playCustomSound(mod.isEnabled() ? SoundType.MODULE_ON : SoundType.MODULE_OFF);
                        saveAllConfigs();
                        return true;
                    }
                }
            }
        } else if (currentDockTab.equals("Markers")) {
            if (currentMarkerSubTab.equals("Настройки")) {
                if (mouseX >= cx && mouseX <= cx + cw && mouseY >= cy && mouseY <= cy + 34) {
                    quickMarkerMode = !quickMarkerMode;
                    playCustomSound(quickMarkerMode ? SoundType.MODULE_ON : SoundType.MODULE_OFF);
                    saveAllConfigs();
                    return true;
                }
                if (mouseX >= cx + cw - 88 && mouseX <= cx + cw - 12 && mouseY >= cy + 47 && mouseY <= cy + 67) {
                    bindingMarkerKey = true;
                    playCustomSound(SoundType.SUBMENU);
                    return true;
                }
                for (int i = 0; i < markerColors.length; i++) {
                    int dotX = cx + cw - 115 + i * 22;
                    int dotY = cy + 97;
                    if (Math.hypot(mouseX - dotX, mouseY - dotY) <= 10) {
                        markerColorIndex = i;
                        playCustomSound(SoundType.SUBMENU);
                        saveAllConfigs();
                        return true;
                    }
                }
                return true;
            }

            int colBtnX = cx + cw - 140, colBtnY = cy + 6;
            if (mouseX >= colBtnX && mouseX <= colBtnX + 24 && mouseY >= colBtnY && mouseY <= colBtnY + 22) {
                markerColorIndex = (markerColorIndex + 1) % markerColors.length;
                playCustomSound(SoundType.SUBMENU);
                saveAllConfigs();
                return true;
            }

            int addX = cx + cw - 110, addY = cy + 6;
            if (mouseX >= addX && mouseX <= addX + 102 && mouseY >= addY && mouseY <= addY + 22) {
                if (this.client != null && this.client.player != null) {
                    String name = this.markerNameField.getText().trim();
                    if (name.isEmpty()) name = "Метка " + (MarkerManager.markers.size() + 1);
                    double px = this.client.player.getX(), py = this.client.player.getY() + 1.2, pz = this.client.player.getZ();
                    String dim = this.client.world != null ? this.client.world.getRegistryKey().getValue().getPath() : "world";
                    MarkerManager.markers.add(new MarkerManager.Marker(name, px, py, pz, dim));
                    this.markerNameField.setText("");
                    playCustomSound(SoundType.ACTION_SAVE);
                    addGuiNotification("Метка создана", name, theme.accent2);
                    saveAllConfigs();
                }
                return true;
            }

            List<MarkerManager.Marker> filtered = MarkerManager.markers.stream()
                    .filter(m -> query.isEmpty() || m.name.toLowerCase().contains(query))
                    .toList();
            int listY = cy + 42;
            int startY = listY - (int) scrollAmount;
            int cardW = (cw - 8) / 2;

            for (int i = 0; i < filtered.size(); i++) {
                MarkerManager.Marker m = filtered.get(i);
                int mx = cx + (i % 2) * (cardW + 8);
                int my = startY + (i / 2) * 50;
                if (mouseX >= mx + 8 && mouseX <= mx + 30 && mouseY >= my + 4 && mouseY <= my + 24) {
                    m.visible = !m.visible;
                    playCustomSound(m.visible ? SoundType.MODULE_ON : SoundType.MODULE_OFF);
                    saveAllConfigs();
                    return true;
                }
                if (mouseX >= mx + cardW - 24 && mouseX <= mx + cardW - 4 && mouseY >= my + 4 && mouseY <= my + 24) {
                    MarkerManager.markers.remove(m);
                    playCustomSound(SoundType.ACTION_DELETE);
                    addGuiNotification("Маркеры", "Метка удалена: " + m.name, 0xFFFF4466);
                    saveAllConfigs();
                    return true;
                }
            }
        } else if (currentDockTab.equals("Friends")) {
            if (currentFriendSubTab.equals("Настройки")) {
                if (mouseX >= cx && mouseX <= cx + cw && mouseY >= cy && mouseY <= cy + 34) {
                    FriendManager.protectFriends = !FriendManager.protectFriends;
                    playCustomSound(FriendManager.protectFriends ? SoundType.MODULE_ON : SoundType.MODULE_OFF);
                    saveAllConfigs();
                    return true;
                }
                if (mouseX >= cx && mouseX <= cx + cw && mouseY >= cy + 40 && mouseY <= cy + 74) {
                    FriendManager.notifyJoin = !FriendManager.notifyJoin;
                    playCustomSound(FriendManager.notifyJoin ? SoundType.MODULE_ON : SoundType.MODULE_OFF);
                    saveAllConfigs();
                    return true;
                }
                return true;
            }

            int plusX = cx + cw - 28;
            if (mouseX >= plusX && mouseX <= plusX + 28 && mouseY >= cy && mouseY <= cy + 28) {
                String name = this.friendNameField.getText().trim();
                if (!name.isEmpty() && !FriendManager.friends.contains(name)) {
                    FriendManager.addFriend(name);
                    this.friendNameField.setText("");
                    playCustomSound(SoundType.ACTION_SAVE);
                    addGuiNotification("Друзья", "Друг добавлен: " + name, theme.accent2);
                    saveAllConfigs();
                } else {
                    playCustomSound(SoundType.ERROR);
                }
                return true;
            }

            List<String> filtered = FriendManager.friends.stream()
                    .filter(f -> query.isEmpty() || f.toLowerCase().contains(query))
                    .toList();
            int listY = cy + 36;
            int startY = listY - (int) scrollAmount;
            for (int i = 0; i < filtered.size(); i++) {
                String friend = filtered.get(i);
                int ry = startY + i * 32;
                if (mouseX >= cx + cw - 26 && mouseX <= cx + cw - 4 && mouseY >= ry + 3 && mouseY <= ry + 23) {
                    FriendManager.removeFriend(friend);
                    playCustomSound(SoundType.ACTION_DELETE);
                    addGuiNotification("Друзья", "Друг удалён: " + friend, 0xFFFF4466);
                    saveAllConfigs();
                    return true;
                }
            }
        } else if (currentDockTab.equals("Style")) {
            int gap = 8;
            int cardW = (cw - gap) / 2;
            int startY = cy - (int) scrollAmount;

            if (currentStyleSubTab.equals("Темы")) {
                List<GuiTheme> filtered = THEMES.stream().filter(t -> query.isEmpty() || t.name.toLowerCase().contains(query)).toList();
                for (int i = 0; i < filtered.size(); i++) {
                    GuiTheme t = filtered.get(i);
                    int tx = cx + (i % 2) * (cardW + gap);
                    int ty = startY + (i / 2) * 64;
                    if (mouseX >= tx && mouseX <= tx + cardW && mouseY >= ty && mouseY <= ty + 56) {
                        ModConfig.get().currentThemeIndex = THEMES.indexOf(t);
                        playCustomSound(SoundType.THEME_CHANGE);
                        addGuiNotification("Тема", "Установлена тема: " + t.name, t.accent);
                        saveAllConfigs();
                        return true;
                    }
                }
            } else {
                List<CosmeticItem> filtered = COSMETICS.stream()
                        .filter(c -> query.isEmpty() || c.name.toLowerCase().contains(query) || c.category.toLowerCase().contains(query))
                        .toList();
                for (int i = 0; i < filtered.size(); i++) {
                    CosmeticItem item = filtered.get(i);
                    int ix = cx + (i % 2) * (cardW + gap);
                    int iy = startY + (i / 2) * 58;
                    if (mouseX >= ix && mouseX <= ix + cardW && mouseY >= iy && mouseY <= iy + 50) {
                        boolean state = !ModConfig.get().cosmeticsState.getOrDefault(item.id, false);
                        ModConfig.get().cosmeticsState.put(item.id, state);
                        playCustomSound(SoundType.COSMETIC_EQUIP);
                        addGuiNotification("Косметика", item.name + (state ? " надета" : " снята"), state ? theme.accent2 : 0xFFFF5566);
                        saveAllConfigs();
                        return true;
                    }
                }
            }
        } else if (currentDockTab.equals("Configs")) {
            int halfW = (cw - 8) / 2;
            int cBtnX = cx + halfW - 58;
            if (mouseX >= cBtnX && mouseX <= cBtnX + 52 && mouseY >= cy + 5 && mouseY <= cy + 27) {
                String name = this.createConfigField.getText().trim();
                if (!name.isEmpty()) {
                    configItems.add(0, new ConfigItem(name, "Только что"));
                    ConfigManager.saveConfig(name);
                    this.createConfigField.setText("");
                    playCustomSound(SoundType.ACTION_SAVE);
                    addGuiNotification("Конфиг создан", name, theme.accent2);
                    saveAllConfigs();
                } else {
                    playCustomSound(SoundType.ERROR);
                }
                return true;
            }

            int cx2 = cx + halfW + 8;
            int lBtnX = cx2 + halfW - 58;
            if (mouseX >= lBtnX && mouseX <= lBtnX + 52 && mouseY >= cy + 5 && mouseY <= cy + 27) {
                String code = this.loadCodeConfigField.getText().trim();
                if (!code.isEmpty()) {
                    boolean activated = ConfigManager.activateKey(code);
                    if (activated) {
                        playCustomSound(SoundType.ACTION_SAVE);
                        addGuiNotification("Ключ активирован", code, theme.accent2);
                    } else {
                        playCustomSound(SoundType.ERROR);
                        addGuiNotification("Ключ не найден", code, 0xFFFF3366);
                    }
                    this.loadCodeConfigField.setText("");
                    saveAllConfigs();
                } else {
                    playCustomSound(SoundType.ERROR);
                }
                return true;
            }

            int fy = cy + 38;
            String[] filters = {"Все", "Мои", "Сохранённые"};
            for (int i = 0; i < filters.length; i++) {
                int fx = cx + i * 74;
                if (mouseX >= fx && mouseX <= fx + 68 && mouseY >= fy && mouseY <= fy + 18) {
                    configFilter = filters[i];
                    playCustomSound(SoundType.TAB_SWITCH);
                    return true;
                }
            }

            int listY = fy + 24;
            int startY = listY - (int) scrollAmount;
            for (int i = 0; i < configItems.size(); i++) {
                ConfigItem cfg = configItems.get(i);
                if (!query.isEmpty() && !cfg.name.toLowerCase().contains(query)) continue;
                int iy = startY + i * 44;

                int btnY = iy + 8;
                int bLoadX = cx + cw - 36 * 5 - 8;
                if (mouseX >= bLoadX && mouseX <= bLoadX + 30 && mouseY >= btnY && mouseY <= btnY + 22) {
                    if (cfg.isSystem) {
                        ConfigManager.saveConfig("Default");
                    } else {
                        ConfigManager.loadConfig(cfg.name);
                    }
                    playCustomSound(SoundType.ACTION_SAVE);
                    addGuiNotification("Конфиг загружен", cfg.name, theme.accent2);
                    saveAllConfigs();
                    return true;
                }
                int bSaveX = bLoadX + 34;
                if (mouseX >= bSaveX && mouseX <= bSaveX + 30 && mouseY >= btnY && mouseY <= btnY + 22) {
                    ConfigManager.saveConfig(cfg.name);
                    playCustomSound(SoundType.ACTION_SAVE);
                    addGuiNotification("Конфиг сохранён", cfg.name, 0xFF55FF88);
                    saveAllConfigs();
                    return true;
                }
                int bShareX = bSaveX + 34;
                if (mouseX >= bShareX && mouseX <= bShareX + 30 && mouseY >= btnY && mouseY <= btnY + 22) {
                    shareTargetConfig = cfg.name;
                    shareModalOpen = true;
                    keyCount = 1;
                    keyUses = 1;
                    generatedKeys.clear();
                    playCustomSound(SoundType.SUBMENU);
                    return true;
                }
                int bRenameX = bShareX + 34;
                if (!cfg.isSystem && mouseX >= bRenameX && mouseX <= bRenameX + 26 && mouseY >= btnY && mouseY <= btnY + 22) {
                    renameTargetConfig = cfg.name;
                    renameModalOpen = true;
                    if (this.renameConfigField != null) {
                        this.renameConfigField.setText(cfg.name);
                        this.renameConfigField.setFocused(true);
                    }
                    playCustomSound(SoundType.SUBMENU);
                    return true;
                }
                int bDelX = bRenameX + 30;
                if (!cfg.isSystem && mouseX >= bDelX && mouseX <= bDelX + 26 && mouseY >= btnY && mouseY <= btnY + 22) {
                    ConfigManager.deleteConfig(cfg.name);
                    configItems.remove(i);
                    playCustomSound(SoundType.ACTION_DELETE);
                    addGuiNotification("Конфиг удалён", cfg.name, 0xFFFF3366);
                    saveAllConfigs();
                    return true;
                }
            }
        } else if (currentDockTab.equals("Settings")) {
            if (currentSettingsSubTab.equals("Интерфейс")) {
                int sliderX = panelX + 280, sliderW = 204;
                if (mouseX >= sliderX - 8 && mouseX <= sliderX + sliderW + 8 && mouseY >= cy + 8 && mouseY <= cy + 36) {
                    draggingScaleSlider = true;
                    playCustomSound(SoundType.SLIDER_TICK);
                    float frac = MathHelper.clamp((float) (mouseX - sliderX) / (float) sliderW, 0.0f, 1.0f);
                    ModConfig.get().selectedScaleIndex = Math.round(frac * 4.0f);
                    saveAllConfigs();
                    return true;
                }
                int y2 = cy + 52;
                if (mouseX >= sliderX - 8 && mouseX <= sliderX + sliderW + 8 && mouseY >= y2 + 8 && mouseY <= y2 + 36) {
                    draggingOpacitySlider = true;
                    playCustomSound(SoundType.SLIDER_TICK);
                    float frac = MathHelper.clamp((float) (mouseX - sliderX) / (float) sliderW, 0.0f, 1.0f);
                    ModConfig.get().uiOpacity = (int) (25 + (frac * 230));
                    saveAllConfigs();
                    return true;
                }
                int y3 = cy + 104;
                if (mouseX >= cx + cw - 88 && mouseX <= cx + cw - 12 && mouseY >= y3 + 7 && mouseY <= y3 + 27) {
                    bindingGuiKey = true;
                    playCustomSound(SoundType.SUBMENU);
                    return true;
                }
                int y4 = cy + 146;
                int half = (cw - 8) / 2;
                if (mouseX >= cx && mouseX <= cx + half && mouseY >= y4 && mouseY <= y4 + 32) {
                    playCustomSound(SoundType.TAB_SWITCH);
                    if (this.client != null) this.client.setScreen(new HudMoveScreen());
                    return true;
                }
                int rx = cx + half + 8;
                if (mouseX >= rx && mouseX <= rx + half && mouseY >= y4 && mouseY <= y4 + 32) {
                    dockPosition = DockPosition.BOTTOM;
                    playCustomSound(SoundType.ACTION_SAVE);
                    return true;
                }
            } else if (currentSettingsSubTab.equals("Уведомления")) {
                int clrX = cx + cw - 78;
                if (mouseX >= clrX && mouseX <= clrX + 70 && mouseY >= cy + 5 && mouseY <= cy + 23) {
                    guiNotifications.clear();
                    playCustomSound(SoundType.ACTION_DELETE);
                    return true;
                }
                int listY = cy + 36;
                int startY = listY - (int) scrollAmount;
                for (int i = 0; i < guiNotifications.size(); i++) {
                    int ny = startY + i * 38;
                    if (mouseX >= cx + cw - 26 && mouseX <= cx + cw - 6 && mouseY >= ny + 6 && mouseY <= ny + 26) {
                        guiNotifications.remove(i);
                        playCustomSound(SoundType.ACTION_DELETE);
                        return true;
                    }
                }
            } else if (currentSettingsSubTab.equals("Профиль")) {
                String[] urls = {YOUTUBE_URL, TELEGRAM_URL, DISCORD_URL, SUPPORT_URL};
                for (int i = 0; i < urls.length; i++) {
                    int sy = cy + 66 + i * 36;
                    if (mouseX >= cx && mouseX <= cx + cw && mouseY >= sy && mouseY <= sy + 30) {
                        playCustomSound(SoundType.TAB_SWITCH);
                        if (!urls[i].isEmpty()) Util.getOperatingSystem().open(urls[i]);
                        return true;
                    }
                }
            }
        }

        return super.mouseClicked(click, doubled);
    }
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (isDraggingDock) {
            int panelW = PANEL_W, panelH = PANEL_H;
            int panelX = (this.width - panelW) / 2;
            int panelY = (this.height - panelH) / 2 - 4;

            float finalScale = currentScaleAnim * getCustomUiScale();
            float centerX = panelX + panelW / 2.0f;
            float centerY = panelY + panelH / 2.0f;

            int adjX = (int) ((mouseX - centerX) / finalScale + centerX);
            int adjY = (int) ((mouseY - centerY) / finalScale + centerY);

            dockPosition = computeDropZone(adjX, adjY, panelX, panelY, panelW, panelH);
            isDraggingDock = false;
            playCustomSound(SoundType.ACTION_SAVE);
        }

        dockPressPending = false;
        draggingSideSlider = false;

        if (draggingScaleSlider || draggingOpacitySlider) {
            draggingScaleSlider = false;
            draggingOpacitySlider = false;
            saveAllConfigs();
        }

        // Завершаем перетаскивание элементов подменю
        SubmenuSettings.mouseReleasedBlockOutline();

        return true;
    }

    private void unfocusAllFields() {
        if (searchField != null) searchField.setFocused(false);
        if (markerNameField != null) markerNameField.setFocused(false);
        if (friendNameField != null) friendNameField.setFocused(false);
        if (createConfigField != null) createConfigField.setFocused(false);
        if (loadCodeConfigField != null) loadCodeConfigField.setFocused(false);
        if (aiInputField != null) aiInputField.setFocused(false);
    }

    private boolean handleFieldClick(TextFieldWidget field, int mouseX, int mouseY) {
        if (field != null && field.isVisible()) {
            if (mouseX >= field.getX() - 6 && mouseX <= field.getX() + field.getWidth() + 6
                    && mouseY >= field.getY() - 6 && mouseY <= field.getY() + field.getHeight() + 6) {
                this.setFocused(field);
                field.setFocused(true);
                return true;
            }
        }
        return false;
    }

    private void switchDockTab(String tab) {
        if (currentDockTab.equals("Cube AI") && !tab.equals("Cube AI")) {
            CubeAiService.cancelVoiceRecording();
        }

        currentDockTab = tab;
        aiLocalStatus = "";
        activeSideModule = null;
        targetScrollAmount = 0;
        scrollAmount = 0;
        playCustomSound(SoundType.TAB_SWITCH);
        updateFieldVisibilities();
        saveAllConfigs();
    }

    private void switchSubTab(String subTab) {
        activeSideModule = null;
        switch (currentDockTab) {
            case "Modules" -> currentModuleSubTab = subTab;
            case "Markers" -> currentMarkerSubTab = subTab;
            case "Friends" -> currentFriendSubTab = subTab;
            case "Style" -> currentStyleSubTab = subTab;
            case "Settings" -> currentSettingsSubTab = subTab;
        }
        targetScrollAmount = 0;
        scrollAmount = 0;
        playCustomSound(SoundType.TAB_SWITCH);
        updateFieldVisibilities();
        saveAllConfigs();
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (this.aiInputField != null && this.aiInputField.isVisible()
                && this.aiInputField.isFocused() && this.aiInputField.charTyped(input)) {
            return true;
        }
        if (this.searchField != null && this.searchField.isVisible() && this.searchField.isFocused() && this.searchField.charTyped(input)) {
            targetScrollAmount = 0;
            return true;
        }
        if (this.createConfigField != null && this.createConfigField.isVisible() && this.createConfigField.isFocused() && this.createConfigField.charTyped(input)) return true;
        if (this.loadCodeConfigField != null && this.loadCodeConfigField.isVisible() && this.loadCodeConfigField.isFocused() && this.loadCodeConfigField.charTyped(input)) return true;
        if (this.markerNameField != null && this.markerNameField.isVisible() && this.markerNameField.isFocused() && this.markerNameField.charTyped(input)) return true;
        if (this.friendNameField != null && this.friendNameField.isVisible() && this.friendNameField.isFocused() && this.friendNameField.charTyped(input)) return true;
        return super.charTyped(input);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int keyCode = input.key();

        if (this.aiInputField != null && this.aiInputField.isVisible() && this.aiInputField.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                submitAiQuestion();
                return true;
            }
            if (this.aiInputField.keyPressed(input)) return true;
        }

        if (SubmenuSettings.handleKeyPress(keyCode)) {
            playCustomSound(SoundType.ACTION_SAVE);
            saveAllConfigs();
            return true;
        }

        if (this.searchField != null && this.searchField.isVisible() && this.searchField.isFocused() && this.searchField.keyPressed(input)) {
            targetScrollAmount = 0;
            return true;
        }
        if (this.createConfigField != null && this.createConfigField.isVisible() && this.createConfigField.isFocused() && this.createConfigField.keyPressed(input)) return true;
        if (this.loadCodeConfigField != null && this.loadCodeConfigField.isVisible() && this.loadCodeConfigField.isFocused() && this.loadCodeConfigField.keyPressed(input)) return true;
        if (this.markerNameField != null && this.markerNameField.isVisible() && this.markerNameField.isFocused() && this.markerNameField.keyPressed(input)) return true;
        if (this.friendNameField != null && this.friendNameField.isVisible() && this.friendNameField.isFocused() && this.friendNameField.keyPressed(input)) return true;

        if (shareModalOpen && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            shareModalOpen = false;
            playCustomSound(SoundType.SECTION_TOGGLE);
            return true;
        }

        if (bindingMarkerKey) {
            markerBindKey = (keyCode == GLFW.GLFW_KEY_ESCAPE) ? GLFW.GLFW_KEY_UNKNOWN : keyCode;
            playCustomSound(SoundType.ACTION_SAVE);
            saveAllConfigs();
            bindingMarkerKey = false;
            return true;
        }

        if (bindingGuiKey) {
            ModConfig.get().openGuiKey = (keyCode == GLFW.GLFW_KEY_ESCAPE) ? GLFW.GLFW_KEY_UNKNOWN : keyCode;
            playCustomSound(SoundType.ACTION_SAVE);
            saveAllConfigs();
            bindingGuiKey = false;
            return true;
        }

        if (bindingModule != null) {
            bindingModule.setKey((keyCode == GLFW.GLFW_KEY_ESCAPE) ? GLFW.GLFW_KEY_UNKNOWN : keyCode);
            playCustomSound(SoundType.ACTION_SAVE);
            saveAllConfigs();
            bindingModule = null;
            return true;
        }

        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (activeSideModule != null) {
                activeSideModule = null;
                playCustomSound(SoundType.SECTION_TOGGLE);
                return true;
            }
            CubeAiService.cancelVoiceRecording();
            playCustomSound(SoundType.SECTION_TOGGLE);
            isClosing = true;
            return true;
        }

        return super.keyPressed(input);
    }

    @Override
    public void close() {
        CubeAiService.cancelVoiceRecording();
        saveAllConfigs();
        isClosing = true;
    }

    private void saveAllConfigs() {
        if (ModConfig.get() == null) return;
        ModConfig cfg = ModConfig.get();

        cfg.lastGuiCategory = getLegacyCategoryName();
        cfg.quickMarkerMode = this.quickMarkerMode;
        cfg.markerColorIndex = this.markerColorIndex;
        cfg.markerBindKey = this.markerBindKey;

        cfg.savedMarkers.clear();
        cfg.savedMarkers.addAll(MarkerManager.markers);

        cfg.savedFriends.clear();
        cfg.savedFriends.addAll(FriendManager.friends);
        cfg.protectFriends = FriendManager.protectFriends;
        cfg.notifyJoin = FriendManager.notifyJoin;

        List<String> names = new ArrayList<>();
        for (ConfigItem ci : configItems) {
            if (!ci.isSystem) names.add(ci.name);
        }
        ModConfig.get().savedConfigList.clear();
        ModConfig.get().savedConfigList.addAll(names);
        ModConfig.save();

        cfg.savedConfigList.clear();
        for (ConfigItem item : configItems) {
            cfg.savedConfigList.add(item.name);
        }

        ModConfig.save();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
