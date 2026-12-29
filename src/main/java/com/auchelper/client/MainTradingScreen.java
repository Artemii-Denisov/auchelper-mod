package com.auchelper.client;

import com.auchelper.config.ItemPreset;
import com.auchelper.core.AuctionTracker;
import com.auchelper.core.SniperManager;
import com.auchelper.util.TextHelper;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix3x2fStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class MainTradingScreen extends Screen {

    private final int WINDOW_WIDTH = 280;
    private static final int DB_ITEM_H = 28;
    private int activeTab = 0; // 0: Calc, 1: Base, 2: Settings

    // Components
    private TextFieldWidget priceField, qtyField, adjField;
    // Database components
    private TextFieldWidget searchField;
    private final List<TextFieldWidget> managerFields = new ArrayList<>();
    private final List<CustomButton> widgets = new ArrayList<>();
    private final List<CustomButton> listButtons = new ArrayList<>(); // Clipped buttons

    // State
    private boolean listeningForOpenAuctionKey = false;
    private boolean listeningForChatSearchKey = false;
    private boolean listeningForSmartSearchKey = false;
    private boolean listeningForQuickSellKey = false;
    private boolean listeningForAutoSellKey = false;

    private boolean listeningForEditHudKey = false;
    private boolean listeningForToggleKey = false;
    private boolean isEditMode = false;

    private boolean isDraggingWidget = false;
    private boolean isScrolling = false;
    private ItemPreset draggedPreset = null;
    private double dragX, dragY;

    // Popup Edit State
    private ItemPreset editingPreset = null;
    private TextFieldWidget popupPriceField;
    private final List<CustomButton> popupButtons = new ArrayList<>();

    private float scrollAmount = 0;
    private int settingsContentHeight = 0;

    public MainTradingScreen() {
        super(TextHelper.literal("AucHelper Pro"));
        this.activeTab = ModState.getInstance().lastActiveTab;
    }

    @Override
    public void close() {
        if (isDraggingWidget) {
            isDraggingWidget = false;
            draggedPreset = null;
            ModState.getInstance().save();
        }
        if (isEditMode) {
            ModState state = ModState.getInstance();
            state.hudEditing = false;
            state.save();
        }
        super.close();
    }

    @Override
    protected void init() {
        boolean searchWasFocused = (this.getFocused() == searchField) && searchField != null;
        TextFieldWidget oldSearch = (activeTab == 1) ? this.searchField : null;
        this.searchField = null;

        this.clearChildren();
        this.widgets.clear();
        this.managerFields.clear();
        this.listButtons.clear();
        ModState state = ModState.getInstance();

        if (state.hudEditing && !isEditMode) isEditMode = true;
        else if (!state.hudEditing && isEditMode) isEditMode = false;

        int winHeight = 240;
        int x = (this.width - WINDOW_WIDTH) / 2;
        int y = (this.height - winHeight) / 2;

        if (isEditMode) return;

        // --- TABS ---
        int tabW = 24; int tabH = 24; int tabY = y - 28;
        addButtonWidget(new CustomButton(x, tabY, tabW, tabH, "🧮", b -> { activeTab = 0; scrollAmount = 0; state.lastActiveTab = 0; state.save(); init(); }, activeTab == 0 ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY));
        addButtonWidget(new CustomButton(x + tabW + 4, tabY, tabW, tabH, "📋", b -> { activeTab = 1; scrollAmount = 0; state.lastActiveTab = 1; state.save(); init(); }, activeTab == 1 ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY));
        addButtonWidget(new CustomButton(x + (tabW + 4) * 2, tabY, tabW, tabH, "⚙", b -> { activeTab = 2; scrollAmount = 0; state.lastActiveTab = 2; state.save(); init(); }, activeTab == 2 ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY));

        // Close Button
        addButtonWidget(new CustomButton(x + WINDOW_WIDTH - 24, tabY, 24, 24, "✖", b -> client.setScreen(null), CustomButton.Type.SECONDARY));

        int contentY = y + 15;
        int PADDING = 20;
        int GAP = 6;

        if (activeTab == 0) {
            // Calculator Tab
            int inputWidth = 140;
            int iconWidth = 24;
            int spacing = 6;

            int rowWidth = inputWidth + spacing + iconWidth;
            int startX = x + (WINDOW_WIDTH - rowWidth) / 2;

            // Row 1: Price + Toggle
            boolean isTotal = state.mode == ModState.CalculationMode.TOTAL_PRICE;
            String val = isTotal ? state.totalPriceInput : state.pricePerItemInput;
            priceField = addField(startX, contentY, inputWidth, "Цена", val, s -> {
                if (isTotal) state.totalPriceInput = s;
                else state.pricePerItemInput = s;
            });

            String toggleText = state.mode == ModState.CalculationMode.TOTAL_PRICE ? "Σ" : "$";
            CustomButton.Type toggleType = state.mode == ModState.CalculationMode.TOTAL_PRICE ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY;

            addButtonWidget(new CustomButton(startX + inputWidth + spacing, contentY, iconWidth, 20, toggleText, b -> {
                state.mode = state.mode == ModState.CalculationMode.PER_ITEM ? ModState.CalculationMode.TOTAL_PRICE : ModState.CalculationMode.PER_ITEM;
                init();
            }, toggleType));

            contentY += 20 + GAP;

            // Row 2: Qty + Hand
            qtyField = addField(startX, contentY, inputWidth, "Кол-во", state.quantityPerItemInput, s -> state.quantityPerItemInput = s);

            boolean isPerItem = state.mode == ModState.CalculationMode.PER_ITEM;
            qtyField.setEditable(isPerItem);
            qtyField.active = isPerItem;

            addButtonWidget(new CustomButton(startX + inputWidth + spacing, contentY, iconWidth, 20, "✋", b -> {
                if (client.player != null && isPerItem) {
                    String c = String.valueOf(client.player.getMainHandStack().getCount());
                    qtyField.setText(c);
                    state.quantityPerItemInput = c;
                }
            }, isPerItem ? CustomButton.Type.SECONDARY : CustomButton.Type.TRANSPARENT));

            contentY += 20 + GAP;
            contentY += 20; // Result Space

            // Save to Auto - Pass current mode explicitly!
            boolean isTotalMode = state.mode == ModState.CalculationMode.TOTAL_PRICE;
            addButtonWidget(new CustomButton(x + PADDING, contentY, WINDOW_WIDTH - 2 * PADDING, 20, "+ В авто-продажу", b -> {
                double savePrice = isTotalMode ? state.parseNumber(state.totalPriceInput) : state.getPricePerItem();
                SniperManager.saveHeldItem(savePrice, isTotalMode);
            }, CustomButton.Type.DASHED));
            contentY += 20 + GAP;

            // Adjust buttons
            int adjW = 60; int btnS = 20;
            int rowX = x + (WINDOW_WIDTH - (adjW + 2 * btnS + 2 * GAP + 24)) / 2;
            addButtonWidget(new CustomButton(rowX, contentY, btnS, 20, "-", b -> { state.applyAdjustment(-1); init(); }, CustomButton.Type.SECONDARY));

            TextFieldWidget af = new TextFieldWidget(textRenderer, rowX + btnS + GAP, contentY + 1, adjW, 18, TextHelper.literal(""));
            af.setText(state.adjustmentInput);
            af.setChangedListener(s -> state.adjustmentInput = s);
            addSelectableChild(af);
            adjField = af;

            addButtonWidget(new CustomButton(rowX + btnS + GAP + adjW + GAP, contentY, 24, 20, state.adjustmentIsPercent ? "%" : "$", b -> {
                state.adjustmentIsPercent = !state.adjustmentIsPercent;
                b.setMessage(TextHelper.literal(state.adjustmentIsPercent ? "%" : "$"));
            }, CustomButton.Type.SECONDARY));
            addButtonWidget(new CustomButton(rowX + btnS + GAP + adjW + GAP + 24 + GAP, contentY, btnS, 20, "+", b -> { state.applyAdjustment(1); init(); }, CustomButton.Type.SECONDARY));

            int footerY = y + winHeight - 24 - 25;
            int bw = (WINDOW_WIDTH - 2 * 20 - GAP) / 2;
            addButtonWidget(new CustomButton(x + 20, footerY, bw, 24, "Копия", b -> state.copyToClipboard(String.valueOf(state.getSellPrice())), CustomButton.Type.SECONDARY));

            addButtonWidget(new CustomButton(x + 20 + bw + GAP, footerY, bw, 24, "Продать", b -> {
                long p = state.getSellPrice();
                if (p > 0 && client.player != null) {
                    AucHelperClient.sendCommand(client, "/ah sell " + p);
                    ToastManager.getInstance().show("Helper: Команда отправлена (" + p + ")", 0xFF1E293B);
                }
            }, CustomButton.Type.PRIMARY));

        } else if (activeTab == 1) {
            // Database Tab Header: [Search (152)] [↻ Все / Стоп (44)] [Показ / В цену (56)]
            int searchW = 152;
            if (oldSearch != null) {
                searchField = oldSearch;
                searchField.setX(x + 10);
                searchField.setY(contentY);
                searchField.setWidth(searchW);
                addSelectableChild(searchField);
            } else {
                searchField = addField(x + 10, contentY, searchW, "Поиск...", state.searchQuery, s -> { state.searchQuery = s; init(); });
            }

            if (searchWasFocused) {
                setFocused(searchField);
            }

            List<ItemPreset> filtered = state.itemDatabase.stream()
                .filter(p -> state.searchQuery.isEmpty() || p.displayName.toLowerCase().contains(state.searchQuery.toLowerCase()))
                .collect(Collectors.toList());

            boolean scanning = AuctionTracker.getInstance().isScanning();
            CustomButton refreshAllBtn = new CustomButton(x + 166, contentY, 44, 20, scanning ? "Стоп" : "↻ Все", b -> {
                if (AuctionTracker.getInstance().isScanning()) {
                    AuctionTracker.getInstance().stopScan(true);
                    init();
                } else if (!filtered.isEmpty()) {
                    AuctionTracker.getInstance().refreshAll(filtered);
                }
            }, scanning ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY);
            if (scanning) refreshAllBtn.setCustomColor(0xFFDC2626);
            addButtonWidget(refreshAllBtn);

            CustomButton autoModeBtn = new CustomButton(x + 214, contentY, 56, 20, state.autoApplyMinPrice ? "В цену" : "Показ", b -> {
                state.autoApplyMinPrice = !state.autoApplyMinPrice;
                state.save();
                ToastManager.getInstance().show(
                    state.autoApplyMinPrice ? "Режим AH: сразу в ценник" : "Режим AH: только показ",
                    0xFF1E293B
                );
                init();
            }, state.autoApplyMinPrice ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY);
            addButtonWidget(autoModeBtn);

            contentY += 20 + GAP;

            int listY = contentY;
            int listH = y + winHeight - 10 - listY;

            int contentH = filtered.size() * DB_ITEM_H;
            int maxScroll = Math.max(0, contentH - listH);
            if (scrollAmount > maxScroll) scrollAmount = maxScroll;
            if (scrollAmount < 0) scrollAmount = 0;

            int startY = listY - (int) scrollAmount;

            for (int i = 0; i < filtered.size(); i++) {
                ItemPreset p = filtered.get(i);
                int rowY = startY + i * DB_ITEM_H;

                if (rowY >= listY - DB_ITEM_H && rowY < listY + listH) {
                    // Layout: [Icon + Name/AH] [Price Input] [↻] [$ / Σ] [Eye] [X]
                    int delX = x + WINDOW_WIDTH - 24;
                    int eyeX = delX - 20;
                    int modeX = eyeX - 20;
                    int refreshX = modeX - 20;
                    int inputX = refreshX - 48 - 4;

                    // Price Input
                    TextFieldWidget pf = new TextFieldWidget(textRenderer, inputX, rowY + 5, 48, 16, TextHelper.literal(""));
                    if (p.priceInput != null && !p.priceInput.isEmpty()) pf.setText(p.priceInput);
                    else pf.setText(state.formatInput(p.pricePerItem));

                    pf.setChangedListener(s -> {
                        p.priceInput = s;
                        p.pricePerItem = state.parseNumber(s);
                        state.save();
                    });
                    addSelectableChild(pf);
                    managerFields.add(pf);

                    // Refresh Single Item Button (↻)
                    CustomButton rBtn = new CustomButton(refreshX, rowY + 5, 18, 16, "↻", b -> {
                        AuctionTracker.getInstance().refreshSingle(p);
                    }, CustomButton.Type.SECONDARY);
                    rBtn.setCustomTextColor(0xFF38BDF8);
                    listButtons.add(rBtn);

                    // Mode Toggle Button
                    String mTxt = p.isTotalPrice ? "Σ" : "$";
                    int mCol = p.isTotalPrice ? 0xFFFFAA00 : 0xFF55FF55;

                    CustomButton mBtn = new CustomButton(modeX, rowY + 5, 18, 16, mTxt, b -> {
                        p.isTotalPrice = !p.isTotalPrice;
                        state.save();
                        init();
                    }, CustomButton.Type.SECONDARY);
                    mBtn.setCustomTextColor(mCol);
                    listButtons.add(mBtn);

                    // Eye
                    listButtons.add(new CustomButton(eyeX, rowY + 5, 18, 16, p.isVisible ? "👁" : "Ø", b -> {
                        p.isVisible = !p.isVisible;
                        b.setMessage(TextHelper.literal(p.isVisible ? "👁" : "Ø"));
                        state.save();
                    }, CustomButton.Type.TRANSPARENT));

                    // Delete
                    int idx = state.itemDatabase.indexOf(p);
                    listButtons.add(new CustomButton(delX, rowY + 5, 16, 16, "x", b -> {
                        if (idx >= 0 && idx < state.itemDatabase.size()) {
                            state.itemDatabase.remove(idx);
                            state.save();
                            init();
                        }
                    }, CustomButton.Type.TRANSPARENT));
                }
            }

        } else if (activeTab == 2) {
            int S_PAD = 20;
            int startY = y + 15 - (int) scrollAmount;
            int curY = startY;

            addScrollButton(new CustomButton(x + S_PAD, curY, WINDOW_WIDTH - 2 * S_PAD, 20, "Редактировать HUD", b -> {
                isEditMode = true; state.hudEditing = true; state.save(); init();
            }, CustomButton.Type.SECONDARY));
            curY += 20 + GAP;

            addScrollButton(new CustomButton(x + S_PAD, curY, WINDOW_WIDTH - 2 * S_PAD, 20, "ПвП Режим: " + (state.pvpMode ? "ВКЛ" : "ВЫКЛ"), b -> {
                state.pvpMode = !state.pvpMode; init(); state.save();
            }, state.pvpMode ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY));
            curY += 20 + GAP;

            // Safe Mode Toggle
            String smText = "Безопасный режим: " + (state.safeMode ? "ВКЛ" : "ВЫКЛ");
            CustomButton.Type smType = state.safeMode ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY;
            addScrollButton(new CustomButton(x + S_PAD, curY, WINDOW_WIDTH - 2 * S_PAD, 20, smText, b -> {
                state.safeMode = !state.safeMode;
                state.save();
                System.out.println("[AucHelper] User changed Safe Mode to: " + (state.safeMode ? "ENABLED" : "DISABLED"));
                init();
            }, smType));
            curY += 20 + GAP;

            // Auction Highlight Toggle
            String hlText = "Подсветка в /ah: " + (state.auctionHighlightEnabled ? "ВКЛ" : "ВЫКЛ");
            addScrollButton(new CustomButton(x + S_PAD, curY, WINDOW_WIDTH - 2 * S_PAD, 20, hlText, b -> {
                state.auctionHighlightEnabled = !state.auctionHighlightEnabled;
                state.save();
                init();
            }, state.auctionHighlightEnabled ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY));
            curY += 20 + GAP;

            // Auction Auto-Apply Mode Toggle
            String autoText = "Обновление AH: " + (state.autoApplyMinPrice ? "Сразу в ценник" : "Только показ");
            addScrollButton(new CustomButton(x + S_PAD, curY, WINDOW_WIDTH - 2 * S_PAD, 20, autoText, b -> {
                state.autoApplyMinPrice = !state.autoApplyMinPrice;
                state.save();
                init();
            }, state.autoApplyMinPrice ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY));
            curY += 20 + GAP;

            // 1. Open Auction
            String openText = listeningForOpenAuctionKey ? "[ ... ]" : "[ " + AucHelperClient.keyOpenAuction.getBoundKeyLocalizedText().getString().toUpperCase() + " ]";
            addScrollButton(new CustomButton(x + S_PAD, curY, WINDOW_WIDTH - 2 * S_PAD, 20, "Открыть аукцион: " + openText, b -> { resetListeners(); listeningForOpenAuctionKey = true; init(); }, CustomButton.Type.SECONDARY));
            curY += 20 + GAP;

            // 2. Chat Search
            String chatText = listeningForChatSearchKey ? "[ ... ]" : "[ " + AucHelperClient.keyChatSearch.getBoundKeyLocalizedText().getString().toUpperCase() + " ]";
            addScrollButton(new CustomButton(x + S_PAD, curY, WINDOW_WIDTH - 2 * S_PAD, 20, "Поиск в чате: " + chatText, b -> { resetListeners(); listeningForChatSearchKey = true; init(); }, CustomButton.Type.SECONDARY));
            curY += 20 + GAP;

            // 3. Smart Search
            String smartText = listeningForSmartSearchKey ? "[ ... ]" : "[ " + AucHelperClient.keySmartSearch.getBoundKeyLocalizedText().getString().toUpperCase() + " ]";
            addScrollButton(new CustomButton(x + S_PAD, curY, WINDOW_WIDTH - 2 * S_PAD, 20, "Поиск предмета (Smart): " + smartText, b -> { resetListeners(); listeningForSmartSearchKey = true; init(); }, CustomButton.Type.SECONDARY));
            curY += 20 + GAP;

            // 4. Quick Sell
            String sellText = listeningForQuickSellKey ? "[ ... ]" : "[ " + AucHelperClient.keyQuickSell.getBoundKeyLocalizedText().getString().toUpperCase() + " ]";
            addScrollButton(new CustomButton(x + S_PAD, curY, WINDOW_WIDTH - 2 * S_PAD, 20, "Быстрая продажа (чат): " + sellText, b -> { resetListeners(); listeningForQuickSellKey = true; init(); }, CustomButton.Type.SECONDARY));
            curY += 20 + GAP;

            String autoSellText = listeningForAutoSellKey ? "[ ... ]" : "[ " + AucHelperClient.keyAutoSell.getBoundKeyLocalizedText().getString().toUpperCase() + " ]";
            addScrollButton(new CustomButton(x + S_PAD, curY, WINDOW_WIDTH - 2 * S_PAD, 20, "Авто-продажа (DB): " + autoSellText, b -> { resetListeners(); listeningForAutoSellKey = true; init(); }, CustomButton.Type.SECONDARY));
            curY += 20 + GAP;

            String editHudText = listeningForEditHudKey ? "[ ... ]" : "[ " + AucHelperClient.keyEditHud.getBoundKeyLocalizedText().getString().toUpperCase() + " ]";
            addScrollButton(new CustomButton(x + S_PAD, curY, WINDOW_WIDTH - 2 * S_PAD, 20, "Клавиша редактора HUD: " + editHudText, b -> { resetListeners(); listeningForEditHudKey = true; init(); }, CustomButton.Type.SECONDARY));
            curY += 20 + GAP;

            String toggleText = listeningForToggleKey ? "[ ... ]" : "[ " + AucHelperClient.keyToggleMenu.getBoundKeyLocalizedText().getString().toUpperCase() + " ]";
            addScrollButton(new CustomButton(x + S_PAD, curY, WINDOW_WIDTH - 2 * S_PAD, 20, "Клавиша меню: " + toggleText, b -> { resetListeners(); listeningForToggleKey = true; init(); }, CustomButton.Type.SECONDARY));
            curY += 20 + GAP;

            settingsContentHeight = curY - startY;
        }
    }

    private void addScrollButton(CustomButton b) {
        listButtons.add(b);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int winHeight = 240;
        int x = (this.width - WINDOW_WIDTH) / 2;
        int y = (this.height - winHeight) / 2;
        int listY = (activeTab == 1) ? (y + 36) : (y + 15);
        int listH = (activeTab == 1) ? (winHeight - 46) : (winHeight - 25);

        if (mouseX >= x && mouseX <= x + WINDOW_WIDTH && mouseY >= listY && mouseY <= listY + listH) {
            int contentH = (activeTab == 1) ? (ModState.getInstance().itemDatabase.size() * DB_ITEM_H) : settingsContentHeight;
            int maxScroll = Math.max(0, contentH - listH);
            float prev = scrollAmount;
            scrollAmount = MathHelper.clamp(scrollAmount - (float) verticalAmount * 15, 0, maxScroll);
            if (prev != scrollAmount) init();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int keyCode = input.key();

        if (editingPreset != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) { closePopup(); return true; }
            if (popupPriceField != null && popupPriceField.keyPressed(input)) return true;
            return true;
        }

        if ((activeTab == 1 || activeTab == 2) && (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_DOWN)) {
            float step = 20.0f;
            if (keyCode == GLFW.GLFW_KEY_UP) scrollAmount -= step;
            else scrollAmount += step;
            init();
            return true;
        }

        if (listeningForOpenAuctionKey || listeningForChatSearchKey || listeningForSmartSearchKey ||
            listeningForQuickSellKey || listeningForAutoSellKey || listeningForEditHudKey || listeningForToggleKey) {

            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                resetListeners();
                return true;
            }

            InputUtil.Key key = InputUtil.fromKeyCode(input);
            if (listeningForOpenAuctionKey) setKey(AucHelperClient.keyOpenAuction, key);
            else if (listeningForChatSearchKey) setKey(AucHelperClient.keyChatSearch, key);
            else if (listeningForSmartSearchKey) setKey(AucHelperClient.keySmartSearch, key);
            else if (listeningForQuickSellKey) setKey(AucHelperClient.keyQuickSell, key);
            else if (listeningForAutoSellKey) setKey(AucHelperClient.keyAutoSell, key);
            else if (listeningForEditHudKey) setKey(AucHelperClient.keyEditHud, key);
            else if (listeningForToggleKey) setKey(AucHelperClient.keyToggleMenu, key);

            resetListeners();
            return true;
        }

        return super.keyPressed(input);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mouseX = click.x();
        double mouseY = click.y();
        int button = click.button();

        if (editingPreset != null) {
            if (popupPriceField != null && popupPriceField.mouseClicked(click, doubled)) {
                setFocused(popupPriceField);
                return true;
            }
            for (CustomButton btn : popupButtons) {
                if (btn.mouseClicked(click, doubled)) return true;
            }
            return true;
        }

        if (listeningForOpenAuctionKey || listeningForChatSearchKey || listeningForSmartSearchKey ||
            listeningForQuickSellKey || listeningForAutoSellKey || listeningForEditHudKey || listeningForToggleKey) {

            InputUtil.Key key = InputUtil.Type.MOUSE.createFromCode(button);

            if (listeningForOpenAuctionKey) setKey(AucHelperClient.keyOpenAuction, key);
            else if (listeningForChatSearchKey) setKey(AucHelperClient.keyChatSearch, key);
            else if (listeningForSmartSearchKey) setKey(AucHelperClient.keySmartSearch, key);
            else if (listeningForQuickSellKey) setKey(AucHelperClient.keyQuickSell, key);
            else if (listeningForAutoSellKey) setKey(AucHelperClient.keyAutoSell, key);
            else if (listeningForEditHudKey) setKey(AucHelperClient.keyEditHud, key);
            else if (listeningForToggleKey) setKey(AucHelperClient.keyToggleMenu, key);

            resetListeners();
            return true;
        }

        // Scrollbar Click Logic
        int winHeight = 240;
        int x = (this.width - WINDOW_WIDTH) / 2;
        int y = (this.height - winHeight) / 2;

        if (activeTab == 1 || activeTab == 2) {
            int listY = (activeTab == 1) ? (y + 36) : (y + 15);
            int listH = (activeTab == 1) ? (winHeight - 46) : (winHeight - 25);

            int contentH = settingsContentHeight;
            if (activeTab == 1) {
                ModState s = ModState.getInstance();
                long count = s.itemDatabase.stream()
                    .filter(p -> s.searchQuery.isEmpty() || p.displayName.toLowerCase().contains(s.searchQuery.toLowerCase()))
                    .count();
                contentH = (int) count * DB_ITEM_H;
            }

            int maxScroll = Math.max(0, contentH - listH);
            if (maxScroll > 0) {
                int barX = x + WINDOW_WIDTH - 6;
                if (mouseX >= barX - 2 && mouseX <= barX + 6 && mouseY >= listY && mouseY <= listY + listH) {
                    isScrolling = true;
                    return true;
                }
            }
        }

        if (isEditMode) {
            ModState s = ModState.getInstance();
            // Widget Clicks
            for (ItemPreset p : s.itemDatabase) {
                if (!p.isVisible) continue;
                int w = getWidgetWidth(p);
                if (mouseX >= p.x && mouseX <= p.x + w && mouseY >= p.y && mouseY <= p.y + 22) {
                    if (button == 0) { // Left Click - Drag
                        draggedPreset = p;
                        dragX = mouseX - p.x;
                        dragY = mouseY - p.y;
                        isDraggingWidget = true;
                        return true;
                    } else if (button == 1) { // Right Click - Edit
                        openPopup(p);
                        return true;
                    }
                }
            }
            return super.mouseClicked(click, doubled);
        }

        int listY = (activeTab == 1) ? (y + 36) : (y + 15);
        int listH = (activeTab == 1) ? (winHeight - 46) : (winHeight - 25);

        // Check scrolling buttons and fields
        if (mouseX >= x && mouseX <= x + WINDOW_WIDTH && mouseY >= listY && mouseY <= listY + listH) {
            for (CustomButton b : listButtons) {
                if (b.mouseClicked(click, doubled)) return true;
            }
            for (TextFieldWidget f : managerFields) {
                if (f.mouseClicked(click, doubled)) {
                    setFocused(f);
                    return true;
                }
            }
            // Click on "AH: ..." min price text to copy it into the item's price field
            if (activeTab == 1 && button == 0) {
                ModState s = ModState.getInstance();
                List<ItemPreset> filtered = s.itemDatabase.stream()
                    .filter(p -> s.searchQuery.isEmpty() || p.displayName.toLowerCase().contains(s.searchQuery.toLowerCase()))
                    .collect(Collectors.toList());
                int startY = listY - (int) scrollAmount;
                for (int i = 0; i < filtered.size(); i++) {
                    ItemPreset p = filtered.get(i);
                    int ry = startY + i * DB_ITEM_H;
                    if (p.hasAuctionMin() && mouseX >= x + 28 && mouseX <= x + 138 && mouseY >= ry + 13 && mouseY <= ry + 26) {
                        double minP = p.getDisplayedAuctionMin();
                        p.pricePerItem = minP;
                        p.priceInput = s.formatInput(minP);
                        s.save();
                        ToastManager.getInstance().show("Подставлена цена AH: " + s.formatInput(minP), 0xFF166534);
                        init();
                        return true;
                    }
                }
            }
        }

        if (activeTab == 1 && searchField != null && searchField.mouseClicked(click, doubled)) {
            setFocused(searchField);
            return true;
        }

        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        double mouseX = click.x();
        double mouseY = click.y();
        int button = click.button();

        if (isScrolling) {
            int winHeight = 240;
            int listH = (activeTab == 1) ? (winHeight - 46) : (winHeight - 25);

            int contentH = settingsContentHeight;
            if (activeTab == 1) {
                ModState s = ModState.getInstance();
                long count = s.itemDatabase.stream()
                    .filter(p -> s.searchQuery.isEmpty() || p.displayName.toLowerCase().contains(s.searchQuery.toLowerCase()))
                    .count();
                contentH = (int) count * DB_ITEM_H;
            }

            int maxScroll = Math.max(0, contentH - listH);
            if (maxScroll > 0) {
                int barH = (int) ((float) listH / contentH * listH);
                if (barH < 20) barH = 20;

                double trackH = listH - barH;
                if (trackH > 0) {
                    double scale = maxScroll / trackH;
                    scrollAmount += deltaY * scale;
                    scrollAmount = MathHelper.clamp(scrollAmount, 0, maxScroll);
                    init();
                }
            }
            return true;
        }

        if (isEditMode && isDraggingWidget && draggedPreset != null && button == 0) {
            draggedPreset.x = (int) (mouseX - dragX);
            draggedPreset.y = (int) (mouseY - dragY);
            return true;
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        isScrolling = false;
        if (isEditMode && isDraggingWidget) {
            isDraggingWidget = false;
            draggedPreset = null;
            ModState.getInstance().save();
            return true;
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (editingPreset != null && popupPriceField != null) {
            return popupPriceField.charTyped(input);
        }
        return super.charTyped(input);
    }

    private int getWidgetWidth(ItemPreset p) {
        String price = TextHelper.formatK(p.pricePerItem);
        float priceScale = 0.7f;
        int priceWidth = (int) (textRenderer.getWidth(price) * priceScale);
        return Math.max(40, 22 + priceWidth + 4);
    }

    private void resetListeners() {
        listeningForOpenAuctionKey = false;
        listeningForChatSearchKey = false;
        listeningForSmartSearchKey = false;
        listeningForQuickSellKey = false;
        listeningForAutoSellKey = false;
        listeningForEditHudKey = false;
        listeningForToggleKey = false;
        init();
    }

    private TextFieldWidget addField(int x, int y, int w, String h, String v, java.util.function.Consumer<String> c) {
        TextFieldWidget f = new TextFieldWidget(textRenderer, x, y, w, 20, TextHelper.literal(h));
        f.setMaxLength(32);
        f.setText(v);
        f.setChangedListener(c);
        addSelectableChild(f);
        return f;
    }

    private void addButtonWidget(CustomButton b) {
        addDrawableChild(b);
        widgets.add(b);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        if (isEditMode) return;
        super.renderBackground(context, mouseX, mouseY, delta);
        int winHeight = 240;
        int x = (this.width - WINDOW_WIDTH) / 2;
        int y = (this.height - winHeight) / 2;

        context.fill(x, y, x + WINDOW_WIDTH, y + winHeight, 0xEE0F172A);
        int borderCol = 0xFF334155;
        context.fill(x, y, x + WINDOW_WIDTH, y + 1, borderCol);
        context.fill(x, y + winHeight - 1, x + WINDOW_WIDTH, y + winHeight, borderCol);
        context.fill(x, y, x + 1, y + winHeight, borderCol);
        context.fill(x + WINDOW_WIDTH - 1, y, x + WINDOW_WIDTH, y + winHeight, borderCol);
    }

    @Override
    public void render(DrawContext context, int mx, int my, float delta) {
        Matrix3x2fStack matrices = context.getMatrices();

        if (isEditMode) {
            context.drawCenteredTextWithShadow(textRenderer, "Режим редактирования HUD. Нажмите ESC для сохранения.", this.width / 2, 10, 0xFFFBBF24);
            ModState s = ModState.getInstance();
            for (ItemPreset p : s.itemDatabase) {
                if (!p.isVisible) continue;
                int w = getWidgetWidth(p);
                context.fill(p.x, p.y, p.x + w, p.y + 22, 0x80000000);
                renderDashedBorder(context, p.x, p.y, w, 22, 0xFFFBBF24);
                context.drawItem(p.getStack(), p.x + 4, p.y + 3);
            }

            if (editingPreset != null) {
                context.fill(0, 0, this.width, this.height, 0xA0000000);
                int w = 180; int h = 130;
                int px = (this.width - w) / 2;
                int py = (this.height - h) / 2;

                context.fill(px, py, px + w, py + h, 0xFF1E293B);
                renderDashedBorder(context, px, py, w, h, 0xFF3B82F6);

                context.drawCenteredTextWithShadow(textRenderer, "Редактирование", px + w / 2, py + 10, 0xFFFFFFFF);

                if (popupPriceField != null) popupPriceField.render(context, mx, my, delta);
                for (CustomButton btn : popupButtons) btn.render(context, mx, my, delta);
            }
        } else {
            super.render(context, mx, my, delta);

            int winHeight = 240;
            int x = (this.width - WINDOW_WIDTH) / 2;
            int y = (this.height - winHeight) / 2;

            ModState s = ModState.getInstance();
            Theme t = Theme.DARK;

            if (activeTab == 0) {
                String r = s.formatCurrency(s.getSellPrice());
                float sc = 1.6f;
                int txtW = textRenderer.getWidth(r);
                int centerX = x + WINDOW_WIDTH / 2 - (int) (txtW * sc) / 2;
                int centerY = y + 68;

                matrices.pushMatrix();
                matrices.translate(centerX, centerY);
                matrices.scale(sc, sc);
                context.drawTextWithShadow(textRenderer, TextHelper.literal(r), 0, 0, t.accentGold);
                matrices.popMatrix();

                if (priceField != null) {
                    double val = s.parseNumber(priceField.getText());
                    int col = (val == 0 && !priceField.getText().trim().isEmpty()) ? 0xFFFF5555 : 0xFFE0E0E0;
                    priceField.setEditableColor(col);
                    priceField.render(context, mx, my, delta);
                }
                if (qtyField != null) qtyField.render(context, mx, my, delta);
                if (adjField != null) adjField.render(context, mx, my, delta);

            } else if (activeTab == 1 || activeTab == 2) {
                if (activeTab == 1 && searchField != null) {
                    searchField.render(context, mx, my, delta);
                    if (searchField.getText().isEmpty() && !searchField.isFocused()) {
                        context.drawText(textRenderer, TextHelper.literal("Поиск..."), searchField.getX() + 4, searchField.getY() + 6, 0xFF64748B, false);
                    }
                }

                int listY = (activeTab == 1) ? (y + 36) : (y + 15);
                int listH = (activeTab == 1) ? (winHeight - 46) : (winHeight - 25);

                context.enableScissor(x, listY, x + WINDOW_WIDTH, listY + listH);

                ItemStack tooltipStack = null;
                int contentH = 0;

                if (activeTab == 1) {
                    List<ItemPreset> filtered = s.itemDatabase.stream()
                        .filter(p -> s.searchQuery.isEmpty() || p.displayName.toLowerCase().contains(s.searchQuery.toLowerCase()))
                        .collect(Collectors.toList());
                    contentH = filtered.size() * DB_ITEM_H;

                    int startY = listY - (int) scrollAmount;
                    for (int i = 0; i < filtered.size(); i++) {
                        ItemPreset p = filtered.get(i);
                        int ry = startY + i * DB_ITEM_H;
                        if (ry >= listY - DB_ITEM_H && ry < listY + listH) {
                            ItemStack stack = p.getStack();
                            context.drawItem(stack, x + 10, ry + 5);
                            if (mx >= x + 10 && mx <= x + 26 && my >= ry + 5 && my <= ry + 21) tooltipStack = stack;

                            String name = p.displayName.length() > 15 ? p.displayName.substring(0, 15) + ".." : p.displayName;
                            context.drawText(textRenderer, TextHelper.literal(name), x + 30, ry + 3, 0xFFE2E8F0, false);

                            // Auction min price subtitle (clickable to apply)
                            String ahText;
                            int ahColor;
                            if (p.hasAuctionMin()) {
                                double minVal = p.getDisplayedAuctionMin();
                                String age = AuctionTracker.formatAge(p.lastAuctionUpdateTime);
                                ahText = "AH: " + TextHelper.formatK(minVal) + (age.isEmpty() ? "" : " · " + age);
                                boolean hoveredAh = mx >= x + 28 && mx <= x + 138 && my >= ry + 13 && my <= ry + 26;
                                if (hoveredAh) ahColor = 0xFFFFFFFF;
                                else ahColor = (p.pricePerItem > 0 && minVal <= p.pricePerItem) ? 0xFF4ADE80 : 0xFFFBBF24;
                            } else {
                                ahText = "AH: —";
                                ahColor = 0xFF64748B;
                            }
                            matrices.pushMatrix();
                            matrices.translate(x + 30, ry + 15);
                            matrices.scale(0.75f, 0.75f);
                            context.drawText(textRenderer, TextHelper.literal(ahText), 0, 0, ahColor, false);
                            matrices.popMatrix();

                            // Subtle row separator
                            context.fill(x + 10, ry + DB_ITEM_H - 1, x + WINDOW_WIDTH - 10, ry + DB_ITEM_H, 0x22FFFFFF);
                        }
                    }
                    for (TextFieldWidget f : managerFields) f.render(context, mx, my, delta);
                } else {
                    contentH = settingsContentHeight;
                }

                for (CustomButton b : listButtons) b.render(context, mx, my, delta);

                context.disableScissor();

                if (tooltipStack != null) context.drawItemTooltip(textRenderer, tooltipStack, mx, my);

                int maxScroll = Math.max(0, contentH - listH);
                if (maxScroll > 0) {
                    int barH = (int) ((float) listH / contentH * listH);
                    if (barH < 20) barH = 20;
                    int barY = listY + (int) (scrollAmount / maxScroll * (listH - barH));
                    int barX = x + WINDOW_WIDTH - 6;
                    context.fill(barX, listY, barX + 4, listY + listH, 0x40000000);
                    context.fill(barX, barY, barX + 4, barY + barH, 0xFF606060);
                }
            }

            // Watermark
            if (activeTab == 0) {
                String wm = "@made by DeKanDeR";
                float wmScale = 0.75f;
                int wmW = textRenderer.getWidth(wm);
                int wx = x + WINDOW_WIDTH - (int) (wmW * wmScale) - 4;
                int wy = y + winHeight - 10;

                matrices.pushMatrix();
                matrices.translate(wx, wy);
                matrices.scale(wmScale, wmScale);
                context.drawTextWithShadow(textRenderer, TextHelper.literal(wm), 0, 0, 0xFFFFAA00);
                matrices.popMatrix();
            }
        }
    }

    private void renderDashedBorder(DrawContext context, int x, int y, int w, int h, int col) {
        int step = 4;
        for (int i = 0; i < w; i += step * 2) context.fill(x + i, y, x + Math.min(i + step, w), y + 1, col);
        for (int i = 0; i < h; i += step * 2) context.fill(x, y + i, x + 1, y + Math.min(i + step, h), col);
        for (int i = 0; i < h; i += step * 2) context.fill(x + w - 1, y + i, x + w, y + Math.min(i + step, h), col);
        for (int i = 0; i < w; i += step * 2) context.fill(x + i, y + h - 1, x + Math.min(i + step, w), y + h, col);
    }

    private CustomButton bindBtn(int x, int y, int w, int h, String name, KeyBinding kb, ButtonWidget.PressAction onPress, boolean listening) {
        String key = listening ? "..." : kb.getBoundKeyLocalizedText().getString().toUpperCase();
        if (key.contains("MOUSE BUTTON ")) key = "M" + key.substring(13);
        String label = name + ": " + key;
        return new CustomButton(x, y, w, h, label, onPress, CustomButton.Type.SECONDARY);
    }

    private void openPopup(ItemPreset p) {
        this.editingPreset = p;
        this.popupButtons.clear();
        ModState s = ModState.getInstance();

        int w = 180; int h = 130;
        int x = (this.width - w) / 2;
        int y = (this.height - h) / 2;

        // Price Field
        popupPriceField = new TextFieldWidget(textRenderer, x + 20, y + 35, w - 40, 20, TextHelper.literal("Price"));
        popupPriceField.setMaxLength(32);
        if (p.priceInput != null && !p.priceInput.isEmpty()) popupPriceField.setText(p.priceInput);
        else popupPriceField.setText(s.formatInput(p.pricePerItem));

        // Mode Button
        String mTxt = p.isTotalPrice ? "Цена: Общая (Σ)" : "Цена: За шт ($)";
        CustomButton modeBtn = new CustomButton(x + 20, y + 65, w - 40, 20, mTxt, b -> {
            p.isTotalPrice = !p.isTotalPrice;
            b.setMessage(TextHelper.literal(p.isTotalPrice ? "Цена: Общая (Σ)" : "Цена: За шт ($)"));
        }, CustomButton.Type.SECONDARY);
        popupButtons.add(modeBtn);

        // Save Button
        CustomButton saveBtn = new CustomButton(x + 50, y + 95, w - 100, 20, "Сохранить", b -> {
            p.priceInput = popupPriceField.getText();
            p.pricePerItem = s.parseNumber(popupPriceField.getText());
            s.save();
            closePopup();
        }, CustomButton.Type.PRIMARY);
        popupButtons.add(saveBtn);

        // Close (X)
        CustomButton closeBtn = new CustomButton(x + w - 20, y + 4, 16, 16, "x", b -> closePopup(), CustomButton.Type.TRANSPARENT);
        popupButtons.add(closeBtn);
    }

    private void closePopup() {
        this.editingPreset = null;
        this.popupPriceField = null;
        this.popupButtons.clear();
    }

    private void setKey(KeyBinding kb, InputUtil.Key key) {
        kb.setBoundKey(key);
        KeyBinding.updateKeysByCode();
        client.options.write();
        init();
    }
}
