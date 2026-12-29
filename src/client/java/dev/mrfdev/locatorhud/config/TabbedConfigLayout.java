package dev.mrfdev.locatorhud.config;

import dev.mrfdev.locatorhud.ConfigOption;
import dev.mrfdev.locatorhud.ConfigOption.Group;
import dev.mrfdev.locatorhud.ConfigOption.Tab;
import dev.mrfdev.locatorhud.ConfigScreenLayout;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.narration.GroupNarration;
import net.minecraft.network.chat.Component;

final class TabbedConfigLayout {
    private static final int HEIGHT = 20;
    private static final int GAP = 4;
    private static final int TAB_GAP = 2;
    private static final int ACCENT = 0xFFFFD166;
    private final Map<ConfigOption, LayoutElement> controls = new EnumMap<>(ConfigOption.class);
    private final LocatorHudConfig config;
    private final LocatorHudSettings defaults = LocatorHudSettings.defaults();
    private BiConsumer<LinearLayout, Set<Group>> addHints;
    private Button changed;
    private boolean changedOnly;
    private String query = "";
    private EditBox search;
    private Button clear;
    private StringWidget count;
    private LinearLayout results;
    private ScrollableLayout scrolling;
    private ConfigScreenLayout.Plan plan;
    private Font font;

    TabbedConfigLayout(LocatorHudConfig config) {
        this.config = config;
    }

    EditBox searchBox() {
        return this.search;
    }

    void build(
        Minecraft minecraft,
        Component title,
        HeaderAndFooterLayout layout,
        ConfigScreenLayout.Plan plan,
        Button clearButton,
        Function<ConfigOption, LayoutElement> createControl,
        BiConsumer<LinearLayout, Set<Group>> hints
    ) {
        this.addHints = hints;
        this.plan = plan;
        this.font = minecraft.font;
        this.clear = clearButton;
        for (ConfigOption option : ConfigOption.values()) {
            this.controls.put(option, createControl.apply(option));
        }

        int width = Math.min(layout.getWidth() - ConfigScreenLayout.OUTER_MARGIN,
            Math.max(308, plan.contentWidth()));
        LinearLayout header = LinearLayout.vertical().spacing(GAP);
        header.defaultCellSetting().alignHorizontallyCenter();
        header.addChild(new StringWidget(this.font.width(title), HEIGHT, title, this.font));
        header.addChild(searchRow(width));
        header.addChild(tabBar(width));
        header.arrangeElements();
        layout.setHeaderHeight(header.getHeight() + 12);
        layout.setContentMarginTop(0);
        layout.addToHeader(header);
        this.count = layout.addToHeader(new StringWidget(76, HEIGHT, Component.empty(), this.font),
            cell -> cell.alignHorizontallyRight().alignVerticallyTop().paddingRight(6).paddingTop(6));

        this.results = LinearLayout.vertical().spacing(6);
        this.scrolling = layout.addToContents(new ScrollableLayout(
            minecraft, this.results, Math.max(1, layout.getContentHeight()),
            AbstractScrollArea.defaultSettings(10), GAP, ScrollableLayout.ReserveStrategy.BOTH,
            GroupNarration.LIST
        ));
        this.scrolling.setMinWidth(plan.contentWidth());
        this.scrolling.allowTabNavigationInside(true);
        refreshResults();
    }

    private LinearLayout searchRow(int width) {
        LinearLayout row = LinearLayout.horizontal().spacing(GAP);
        Component hint = Component.translatable("screen.locatorhud.search_hint");
        int filterWidth = Math.min(84, Math.max(56, width / 4));
        int searchWidth = Math.max(1, width - GAP * 2 - this.clear.getWidth() - filterWidth);
        this.search = row.addChild(new EditBox(this.font, searchWidth, HEIGHT, hint));
        this.search.setMaxLength(80);
        this.search.setValue(this.query);
        this.search.setResponder(text -> {
            if (!text.equals(this.query)) {
                this.query = text;
                refreshResults();
            }
        });
        this.changed = row.addChild(Button.builder(Component.empty(), button -> {
            this.changedOnly = !this.changedOnly;
            refreshResults();
        }).size(filterWidth, HEIGHT).build());
        this.changed.setTooltip(Tooltip.create(
            Component.translatable("tooltip.locatorhud.changed")));
        row.addChild(this.clear);
        return row;
    }

    private GridLayout tabBar(int width) {
        GridLayout bar = new GridLayout().spacing(TAB_GAP);
        int columns = ConfigScreenLayout.tabColumns(width);
        List<Integer> widths = ConfigScreenLayout.equalColumnWidths(width, columns, TAB_GAP);
        for (Tab tab : Tab.values()) {
            int column = tab.ordinal() % columns;
            bar.addChild(new TabButton(tab, widths.get(column)), tab.ordinal() / columns, column);
        }
        return bar;
    }

    private void select(Tab tab) {
        this.config.setConfigTab(tab);
        clearFilters();
    }

    boolean filtering() {
        return !this.query.isEmpty() || this.changedOnly;
    }

    void clearFilters() {
        this.changedOnly = false;
        if (this.query.isEmpty()) {
            refreshResults();
        } else {
            this.search.setValue("");
        }
    }

    void refreshChangedFilter() {
        if (this.changedOnly) {
            double scroll = this.scrolling.getScrollAmount();
            refreshResults();
            this.scrolling.setScrollAmount(scroll);
        }
    }

    // Only reflow the scrollable body. The text field keeps its caret, selection and focus.
    private void refreshResults() {
        LocatorHudSettingsView settings = this.config.settingsView();
        Map<Group, List<ConfigOption>> visible = ConfigOption.visible(settings.configTab(), this.query,
            key -> Component.translatable(key).getString(), settings, this.changedOnly ? this.defaults : null);
        this.clear.active = filtering();
        this.changed.setMessage(Component.translatable(this.changedOnly
            ? "button.locatorhud.changed_only" : "button.locatorhud.changed").withColor(
                this.changedOnly ? ACCENT : 0xFFFFFF));
        this.search.setSuggestion(this.query.isEmpty() ? "  " + this.search.getMessage().getString() : null);
        int matches = visible.values().stream().mapToInt(List::size).sum();
        int right = this.count.getRight();
        this.count.setMessage(Component.translatable(!filtering()
            ? "screen.locatorhud.setting_count" : "screen.locatorhud.result_count", matches).withColor(0xB8DCE5));
        this.count.setX(right - this.count.getWidth());
        this.scrolling.removeChildren();
        if (this.query.strip().equalsIgnoreCase("reset")) {
            addTip(Component.translatable("screen.locatorhud.reset_hint"));
        } else if (visible.isEmpty()) {
            addTip(Component.translatable(this.changedOnly
                ? "screen.locatorhud.no_changes" : "screen.locatorhud.no_results"));
        } else {
            String term = this.query.strip().toLowerCase(Locale.ROOT);
            if (term.contains("shortcut") || term.contains("keybind")) {
                addTip(Component.translatable("screen.locatorhud.keybind_hint",
                    KeyMapping.get("key.locatorhud.toggle").getTranslatedKeyMessage(),
                    KeyMapping.get("key.locatorhud.copy_coordinates").getTranslatedKeyMessage(),
                    KeyMapping.get("key.locatorhud.open_settings").getTranslatedKeyMessage()));
            }
            this.addHints.accept(this.results, visible.keySet());
            visible.forEach(this::addGroup);
        }
        this.scrolling.arrangeElements();
        this.scrolling.setScrollAmount(0);
    }

    private void addTip(Component tip) {
        this.results.addChild(new MultiLineTextWidget(tip, this.font).setMaxWidth(this.plan.contentWidth()));
    }

    private void addGroup(Group group, List<ConfigOption> options) {
        LinearLayout section = this.results.addChild(LinearLayout.vertical().spacing(3));
        Component label = Component.translatable(group.labelKey());
        if (filtering()) {
            label = Component.translatable("section.locatorhud.search_group",
                Component.translatable(group.tab().labelKey()), label);
        }
        section.addChild(new GroupHeading(this.plan.contentWidth(), label, this.font));
        GridLayout grid = section.addChild(new GridLayout()
            .columnSpacing(ConfigScreenLayout.COLUMN_GAP).rowSpacing(GAP));
        grid.defaultCellSetting().alignVerticallyMiddle();
        GridLayout.RowHelper cells = grid.createRowHelper(this.plan.twoColumns() ? 2 : 1);
        for (ConfigOption option : options) {
            cells.addChild(this.controls.get(option));
        }
    }

    private final class TabButton extends Button {
        private final Tab tab;

        TabButton(Tab tab, int width) {
            super(0, 0, width, HEIGHT, Component.translatable(tab.labelKey()),
                button -> TabbedConfigLayout.this.select(tab), DEFAULT_NARRATION);
            this.tab = tab;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics) {
            boolean current = this.tab == config.settingsView().configTab() && !filtering();
            int background = isHighlighted() ? 0xE6425166 : current ? 0xE6344153 : 0xC018212D;
            graphics.fill(getX(), getY(), getRight(), getBottom(), background);
            if (current) {
                graphics.fill(getX(), getBottom() - 2, getRight(), getBottom(), ACCENT);
            }
            if (isFocused()) {
                graphics.outline(getX(), getY(), getWidth(), getHeight(), 0xFFFFFFFF);
            }
            graphics.centeredText(font, getMessage(), getX() + getWidth() / 2,
                getY() + (getHeight() - font.lineHeight) / 2, current ? ACCENT : 0xFFFFFFFF);
        }
    }

    private static final class GroupHeading extends StringWidget {
        GroupHeading(int width, Component label, Font font) {
            super(width, 13, label, font);
        }

        @Override
        public void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
            int middle = getY() + getHeight() / 2;
            int start = getX() + getFont().width(getMessage()) + 8;
            graphics.text(getFont(), getMessage(), getX(), middle - getFont().lineHeight / 2, ACCENT);
            if (start < getRight()) {
                graphics.fill(start, middle, getRight(), middle + 1, 0x65FFD166);
            }
        }
    }
}
