package com.auchelper.client;

import com.auchelper.config.CustomBind;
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
import net.minecraft.registry.Registries;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix3x2fStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

public class MainTradingScreen extends Screen {

    private final int WINDOW_WIDTH = 300;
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
    private CustomBind draggedBind = null;
    private double dragX, dragY;

    // Popup Edit State (ItemPreset)
    private ItemPreset editingPreset = null;
    private TextFieldWidget popupPriceField;
    private final List<CustomButton> popupButtons = new ArrayList<>();

    // Popup Edit State (CustomBind)
    private CustomBind editingBind = null;
    private boolean isNewBind = false;
    private TextFieldWidget bindLabelField, bindCmdField;
    private final List<CustomButton> bindPopupButtons = new ArrayList<>();
    private CustomButton bindKeyButton = null;
    private boolean listeningForCustomBindKey = false;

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
            draggedBind = null;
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
        addButtonWidget(new CustomButton(x + (tabW + 4) * 3, tabY, tabW, tabH, "⚡", b -> { activeTab = 3; scrollAmount = 0; state.lastActiveTab = 3; state.save(); init(); }, activeTab == 3 ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY));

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
            int fullW = 42;
            int bw = (WINDOW_WIDTH - 2 * 20 - fullW - 2 * GAP) / 2;
            addButtonWidget(new CustomButton(x + 20, footerY, bw, 24, "Копия", b -> state.copyToClipboard(String.valueOf(state.getSellPrice())), CustomButton.Type.SECONDARY));

            CustomButton fullBtn = new CustomButton(x + 20 + bw + GAP, footerY, fullW, 24, "FULL", b -> {
                state.sellFullMode = !state.sellFullMode;
                state.save();
                ToastManager.getInstance().show(
                    state.sellFullMode ? "Продажа: /ah sell ... full" : "Продажа: обычный режим",
                    0xFF1E293B
                );
                init();
            }, state.sellFullMode ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY);
            if (state.sellFullMode) fullBtn.setCustomTextColor(0xFFFFFFFF);
            addButtonWidget(fullBtn);

            addButtonWidget(new CustomButton(x + 20 + bw + GAP + fullW + GAP, footerY, bw, 24, "Продать", b -> {
                long p = state.getSellPrice();
                if (p > 0 && client.player != null) {
                    String cmd = state.formatSellCommand(p);
                    AucHelperClient.sendCommand(client, cmd);
                    ToastManager.getInstance().show("Helper: " + cmd, 0xFF1E293B);
                }
            }, CustomButton.Type.PRIMARY));

        } else if (activeTab == 1) {
            // Database Tab Header: [Search (116)] [Sort (34)] [★ (18)] [↻ Все / ↻ ★ / Стоп (46)] [Показ / В цену (50)]
            int searchW = 116;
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

            CustomButton sortBtn = new CustomButton(x + 130, contentY, 34, 20, getSortLabel(state.sortMode), b -> {
                state.sortMode = (state.sortMode + 1) % 5;
                state.save();
                ToastManager.getInstance().show("Сортировка: " + getSortToastName(state.sortMode), 0xFF1E293B);
                init();
            }, state.sortMode == 0 ? CustomButton.Type.SECONDARY : CustomButton.Type.PRIMARY);
            addButtonWidget(sortBtn);

            CustomButton favFilterBtn = new CustomButton(x + 168, contentY, 18, 20, state.favoritesOnly ? "★" : "☆", b -> {
                state.favoritesOnly = !state.favoritesOnly;
                scrollAmount = 0;
                state.save();
                init();
            }, state.favoritesOnly ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY);
            favFilterBtn.setCustomTextColor(state.favoritesOnly ? 0xFFFBBF24 : 0xFFCBD5E1);
            addButtonWidget(favFilterBtn);

            List<ItemPreset> filtered = getFilteredPresets(state);

            boolean scanning = AuctionTracker.getInstance().isScanning();
            String refreshLabel = scanning ? "Стоп" : (state.favoritesOnly ? "↻ ★" : "↻ Все");
            CustomButton refreshAllBtn = new CustomButton(x + 190, contentY, 46, 20, refreshLabel, b -> {
                if (AuctionTracker.getInstance().isScanning()) {
                    AuctionTracker.getInstance().stopScan(true);
                    init();
                } else if (!filtered.isEmpty()) {
                    AuctionTracker.getInstance().refreshAll(filtered);
                } else if (state.favoritesOnly) {
                    ToastManager.getInstance().show("Нет избранных товаров (нажмите ☆)", 0xFF991B1B);
                }
            }, scanning ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY);
            if (scanning) refreshAllBtn.setCustomColor(0xFFDC2626);
            addButtonWidget(refreshAllBtn);

            CustomButton autoModeBtn = new CustomButton(x + 240, contentY, 50, 20, state.autoApplyMinPrice ? "В цену" : "Показ", b -> {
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
                    // Layout: [Icon + Name/AH] [Price Input] [↻] [$ / Σ] [★] [Eye] [X]
                    int delX = x + WINDOW_WIDTH - 24;
                    int eyeX = delX - 19;
                    int starX = eyeX - 19;
                    int modeX = starX - 20;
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

                    // Favorite Star Button (★ / ☆)
                    CustomButton starBtn = new CustomButton(starX, rowY + 5, 17, 16, p.isFavorite ? "★" : "☆", b -> {
                        p.isFavorite = !p.isFavorite;
                        state.save();
                        init();
                    }, CustomButton.Type.TRANSPARENT);
                    starBtn.setCustomTextColor(p.isFavorite ? 0xFFFBBF24 : 0xFF64748B);
                    listButtons.add(starBtn);

                    // Eye
                    listButtons.add(new CustomButton(eyeX, rowY + 5, 17, 16, p.isVisible ? "👁" : "Ø", b -> {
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

            // Sell Full Mode Toggle
            String fullModeText = "Full-лот (/ah sell ... full): " + (state.sellFullMode ? "ВКЛ" : "ВЫКЛ");
            addScrollButton(new CustomButton(x + S_PAD, curY, WINDOW_WIDTH - 2 * S_PAD, 20, fullModeText, b -> {
                state.sellFullMode = !state.sellFullMode;
                state.save();
                init();
            }, state.sellFullMode ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY));
            curY += 20 + GAP;

            // Auction Ding Sound Toggle
            String soundText = "Звук выгодного лота: " + (state.auctionSoundEnabled ? "ВКЛ" : "ВЫКЛ");
            addScrollButton(new CustomButton(x + S_PAD, curY, WINDOW_WIDTH - 2 * S_PAD, 20, soundText, b -> {
                state.auctionSoundEnabled = !state.auctionSoundEnabled;
                state.save();
                init();
            }, state.auctionSoundEnabled ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY));
            curY += 20 + GAP;

            // Inventory Mini-Menu Buttons Toggle
            String invBtnText = "Кнопки в инвентаре: " + (state.inventoryButtonsEnabled ? "ВКЛ" : "ВЫКЛ");
            addScrollButton(new CustomButton(x + S_PAD, curY, WINDOW_WIDTH - 2 * S_PAD, 20, invBtnText, b -> {
                state.inventoryButtonsEnabled = !state.inventoryButtonsEnabled;
                state.save();
                init();
            }, state.inventoryButtonsEnabled ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY));
            curY += 20 + GAP;

            // HUD Scale Setting
            String hudScaleText = "Размер HUD-иконок: " + Math.round(state.hudScale * 100) + "%";
            addScrollButton(new CustomButton(x + S_PAD, curY, WINDOW_WIDTH - 2 * S_PAD, 20, hudScaleText, b -> {
                float[] steps = {0.6f, 0.75f, 0.85f, 1.0f, 1.15f, 1.3f, 1.5f, 1.75f, 2.0f};
                float next = steps[0];
                for (float st : steps) {
                    if (st > state.hudScale + 0.02f) { next = st; break; }
                }
                state.hudScale = next;
                state.save();
                init();
            }, CustomButton.Type.SECONDARY));
            curY += 20 + GAP;

            // Inventory Buttons Scale Setting
            String invScaleText = "Размер кнопок инв.: " + Math.round(state.invButtonScale * 100) + "%";
            addScrollButton(new CustomButton(x + S_PAD, curY, WINDOW_WIDTH - 2 * S_PAD, 20, invScaleText, b -> {
                float[] steps = {0.7f, 0.85f, 1.0f, 1.15f, 1.3f, 1.5f};
                float next = steps[0];
                for (float st : steps) {
                    if (st > state.invButtonScale + 0.02f) { next = st; break; }
                }
                state.invButtonScale = next;
                state.save();
                init();
            }, CustomButton.Type.SECONDARY));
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

        } else if (activeTab == 3) {
            // Custom Binds Tab Header: [+ Бинд (126)] [Ред. HUD (74)] [Сброс INV (72)]
            addButtonWidget(new CustomButton(x + 10, contentY, 126, 20, "+ Добавить бинд", b -> {
                CustomBind nb = new CustomBind("Home", "/home", "minecraft:red_bed", true, false);
                nb.x = 20;
                nb.y = 60 + state.customBinds.size() * 26;
                openBindPopup(nb, true);
            }, CustomButton.Type.DASHED));

            addButtonWidget(new CustomButton(x + 140, contentY, 74, 20, "Ред. HUD", b -> {
                isEditMode = true;
                state.hudEditing = true;
                state.save();
                init();
            }, CustomButton.Type.SECONDARY));

            addButtonWidget(new CustomButton(x + 218, contentY, 72, 20, "Сброс INV", b -> {
                state.hasCustomInvMenuPos = false;
                for (CustomBind cb : state.customBinds) {
                    cb.hasCustomInvPos = false;
                }
                state.save();
                ToastManager.getInstance().show("Позиции в инвентаре сброшены", 0xFF1E293B);
            }, CustomButton.Type.SECONDARY));

            contentY += 20 + GAP;

            int listY = contentY;
            int listH = y + winHeight - 10 - listY;

            int contentH = state.customBinds.size() * DB_ITEM_H;
            int maxScroll = Math.max(0, contentH - listH);
            if (scrollAmount > maxScroll) scrollAmount = maxScroll;
            if (scrollAmount < 0) scrollAmount = 0;

            int startY = listY - (int) scrollAmount;

            for (int i = 0; i < state.customBinds.size(); i++) {
                CustomBind bind = state.customBinds.get(i);
                int rowY = startY + i * DB_ITEM_H;

                if (rowY >= listY - DB_ITEM_H && rowY < listY + listH) {
                    int delX = x + WINDOW_WIDTH - 24;
                    int editX = delX - 20;
                    int hudX = editX - 30;
                    int invX = hudX - 30;

                    CustomButton invBtn = new CustomButton(invX, rowY + 5, 28, 16, "INV", b -> {
                        bind.showInInventory = !bind.showInInventory;
                        state.save();
                        init();
                    }, bind.showInInventory ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY);
                    listButtons.add(invBtn);

                    CustomButton hudBtn = new CustomButton(hudX, rowY + 5, 28, 16, "HUD", b -> {
                        bind.showOnHud = !bind.showOnHud;
                        state.save();
                        init();
                    }, bind.showOnHud ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY);
                    if (bind.showOnHud) hudBtn.setCustomColor(0xFFD97706);
                    listButtons.add(hudBtn);

                    CustomButton editBtn = new CustomButton(editX, rowY + 5, 18, 16, "✎", b -> {
                        openBindPopup(bind, false);
                    }, CustomButton.Type.SECONDARY);
                    listButtons.add(editBtn);

                    int idx = i;
                    listButtons.add(new CustomButton(delX, rowY + 5, 16, 16, "x", b -> {
                        if (idx >= 0 && idx < state.customBinds.size()) {
                            state.customBinds.remove(idx);
                            state.save();
                            init();
                        }
                    }, CustomButton.Type.TRANSPARENT));
                }
            }
        }
    }

    private String getSortLabel(int mode) {
        return switch (mode) {
            case 1 -> "★↑";
            case 2 -> "А-Я";
            case 3 -> "¤↓";
            case 4 -> "¤↑";
            default -> "↕";
        };
    }

    private String getSortToastName(int mode) {
        return switch (mode) {
            case 1 -> "Сначала избранные";
            case 2 -> "По алфавиту (А–Я)";
            case 3 -> "Цена по убыванию";
            case 4 -> "Цена по возрастанию";
            default -> "По умолчанию";
        };
    }

    private List<ItemPreset> getFilteredPresets(ModState state) {
        List<ItemPreset> list = state.itemDatabase.stream()
            .filter(p -> !state.favoritesOnly || p.isFavorite)
            .filter(p -> state.searchQuery.isEmpty() || p.displayName.toLowerCase().contains(state.searchQuery.toLowerCase()))
            .collect(Collectors.toList());

        switch (state.sortMode) {
            case 1 -> list.sort(Comparator.comparing((ItemPreset p) -> !p.isFavorite));
            case 2 -> list.sort(Comparator.comparing(p -> p.displayName != null ? p.displayName.toLowerCase() : ""));
            case 3 -> list.sort(Comparator.comparingDouble((ItemPreset p) -> p.pricePerItem).reversed());
            case 4 -> list.sort(Comparator.comparingDouble(p -> p.pricePerItem));
            default -> {}
        }
        return list;
    }

    private void addScrollButton(CustomButton b) {
        listButtons.add(b);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (isEditMode && editingPreset == null && editingBind == null) {
            ModState s = ModState.getInstance();
            float delta = verticalAmount > 0 ? 0.1f : -0.1f;
            s.hudScale = Math.round(MathHelper.clamp(s.hudScale + delta, 0.5f, 2.0f) * 10f) / 10f;
            s.save();
            return true;
        }
        int winHeight = 240;
        int x = (this.width - WINDOW_WIDTH) / 2;
        int y = (this.height - winHeight) / 2;
        int listY = (activeTab == 1 || activeTab == 3) ? (y + 36) : (y + 15);
        int listH = (activeTab == 1 || activeTab == 3) ? (winHeight - 46) : (winHeight - 25);

        if (mouseX >= x && mouseX <= x + WINDOW_WIDTH && mouseY >= listY && mouseY <= listY + listH) {
            int contentH = (activeTab == 1)
                ? (getFilteredPresets(ModState.getInstance()).size() * DB_ITEM_H)
                : (activeTab == 3 ? ModState.getInstance().customBinds.size() * DB_ITEM_H : settingsContentHeight);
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

        if (editingBind != null) {
            if (listeningForCustomBindKey) {
                if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                    editingBind.keyCode = -1;
                    editingBind.isMouseKey = false;
                } else {
                    editingBind.keyCode = keyCode;
                    editingBind.isMouseKey = false;
                }
                listeningForCustomBindKey = false;
                if (bindKeyButton != null) {
                    bindKeyButton.setMessage(TextHelper.literal("Клавиша: [ " + editingBind.getKeyDisplayName() + " ]"));
                }
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) { closeBindPopup(); return true; }
            if (bindLabelField != null && bindLabelField.isFocused() && bindLabelField.keyPressed(input)) return true;
            if (bindCmdField != null && bindCmdField.isFocused() && bindCmdField.keyPressed(input)) return true;
            return true;
        }

        if (editingPreset != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) { closePopup(); return true; }
            if (popupPriceField != null && popupPriceField.keyPressed(input)) return true;
            return true;
        }

        if ((activeTab == 1 || activeTab == 2 || activeTab == 3) && (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_DOWN)) {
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

        if (editingBind != null) {
            if (listeningForCustomBindKey) {
                editingBind.keyCode = button;
                editingBind.isMouseKey = true;
                listeningForCustomBindKey = false;
                if (bindKeyButton != null) {
                    bindKeyButton.setMessage(TextHelper.literal("Клавиша: [ " + editingBind.getKeyDisplayName() + " ]"));
                }
                return true;
            }
            if (bindLabelField != null && bindLabelField.mouseClicked(click, doubled)) {
                setFocused(bindLabelField);
                if (bindCmdField != null) bindCmdField.setFocused(false);
                return true;
            }
            if (bindCmdField != null && bindCmdField.mouseClicked(click, doubled)) {
                setFocused(bindCmdField);
                if (bindLabelField != null) bindLabelField.setFocused(false);
                return true;
            }
            for (CustomButton btn : bindPopupButtons) {
                if (btn.mouseClicked(click, doubled)) return true;
            }
            return true;
        }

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

        if (activeTab == 1 || activeTab == 2 || activeTab == 3) {
            int listY = (activeTab == 1 || activeTab == 3) ? (y + 36) : (y + 15);
            int listH = (activeTab == 1 || activeTab == 3) ? (winHeight - 46) : (winHeight - 25);

            int contentH = settingsContentHeight;
            if (activeTab == 1) {
                contentH = getFilteredPresets(ModState.getInstance()).size() * DB_ITEM_H;
            } else if (activeTab == 3) {
                contentH = ModState.getInstance().customBinds.size() * DB_ITEM_H;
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
            float hs = Math.max(0.5f, Math.min(2.0f, s.hudScale));
            int scaledH = Math.round(22 * hs);
            // Widget Clicks
            for (ItemPreset p : s.itemDatabase) {
                if (!p.isVisible) continue;
                int w = Math.round(getWidgetWidth(p) * hs);
                if (mouseX >= p.x && mouseX <= p.x + w && mouseY >= p.y && mouseY <= p.y + scaledH) {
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
            // CustomBind HUD Widget Clicks
            for (CustomBind b : s.customBinds) {
                if (!b.showOnHud) continue;
                int w = Math.round(OverlayRenderer.getBindWidgetWidth(textRenderer, b) * hs);
                if (mouseX >= b.x && mouseX <= b.x + w && mouseY >= b.y && mouseY <= b.y + scaledH) {
                    if (button == 0) {
                        draggedBind = b;
                        draggedPreset = null;
                        dragX = mouseX - b.x;
                        dragY = mouseY - b.y;
                        isDraggingWidget = true;
                        return true;
                    } else if (button == 1) {
                        openBindPopup(b, false);
                        return true;
                    }
                }
            }
            return super.mouseClicked(click, doubled);
        }

        int listY = (activeTab == 1 || activeTab == 3) ? (y + 36) : (y + 15);
        int listH = (activeTab == 1 || activeTab == 3) ? (winHeight - 46) : (winHeight - 25);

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
            // Click on item icon/name to open /ah search, or on "AH: ..." to copy min price
            if (activeTab == 1 && button == 0) {
                ModState s = ModState.getInstance();
                List<ItemPreset> filtered = getFilteredPresets(s);
                int startY = listY - (int) scrollAmount;
                for (int i = 0; i < filtered.size(); i++) {
                    ItemPreset p = filtered.get(i);
                    int ry = startY + i * DB_ITEM_H;
                    if (mouseY < ry || mouseY >= ry + DB_ITEM_H) continue;

                    // 1. Click on "AH: ..." subtitle -> apply min price
                    if (p.hasAuctionMin() && mouseX >= x + 28 && mouseX <= x + 138 && mouseY >= ry + 14 && mouseY <= ry + 26) {
                        double minP = p.getDisplayedAuctionMin();
                        p.pricePerItem = minP;
                        p.priceInput = s.formatInput(minP);
                        s.save();
                        ToastManager.getInstance().show("Подставлена цена AH: " + s.formatInput(minP), 0xFF166534);
                        init();
                        return true;
                    }

                    // 2. Click on item icon or name -> open /ah search <item>
                    if (mouseX >= x + 8 && mouseX <= x + 138) {
                        String query = p.displayName != null ? p.displayName.replaceAll("§.", "").trim() : "";
                        if (!query.isEmpty() && client != null) {
                            String cmd = "/ah search " + query;
                            if (s.safeMode) {
                                client.setScreen(new SafeCommandScreen(cmd));
                            } else {
                                client.setScreen(null);
                                AucHelperClient.sendCommand(client, cmd);
                            }
                            return true;
                        }
                    }
                }
            }
            // Click on custom bind icon/name in tab 3 -> execute command
            if (activeTab == 3 && button == 0) {
                ModState s = ModState.getInstance();
                int startY = listY - (int) scrollAmount;
                for (int i = 0; i < s.customBinds.size(); i++) {
                    CustomBind bind = s.customBinds.get(i);
                    int ry = startY + i * DB_ITEM_H;
                    if (mouseY >= ry && mouseY < ry + DB_ITEM_H && mouseX >= x + 8 && mouseX <= x + 178) {
                        if (bind.command != null && !bind.command.trim().isEmpty() && client != null) {
                            AucHelperClient.executeBindCommand(client, bind.command);
                            return true;
                        }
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
            int listH = (activeTab == 1 || activeTab == 3) ? (winHeight - 46) : (winHeight - 25);

            int contentH = settingsContentHeight;
            if (activeTab == 1) {
                contentH = getFilteredPresets(ModState.getInstance()).size() * DB_ITEM_H;
            } else if (activeTab == 3) {
                contentH = ModState.getInstance().customBinds.size() * DB_ITEM_H;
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

        if (isEditMode && isDraggingWidget && button == 0) {
            if (draggedPreset != null) {
                draggedPreset.x = (int) (mouseX - dragX);
                draggedPreset.y = (int) (mouseY - dragY);
                return true;
            }
            if (draggedBind != null) {
                draggedBind.x = (int) (mouseX - dragX);
                draggedBind.y = (int) (mouseY - dragY);
                return true;
            }
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        isScrolling = false;
        if (isEditMode && isDraggingWidget) {
            isDraggingWidget = false;
            draggedPreset = null;
            draggedBind = null;
            ModState.getInstance().save();
            return true;
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (editingBind != null) {
            if (bindLabelField != null && bindLabelField.isFocused()) return bindLabelField.charTyped(input);
            if (bindCmdField != null && bindCmdField.isFocused()) return bindCmdField.charTyped(input);
            return true;
        }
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
            ModState s = ModState.getInstance();
            float hs = Math.max(0.5f, Math.min(2.0f, s.hudScale));
            int scaledH = Math.round(22 * hs);
            context.drawCenteredTextWithShadow(textRenderer,
                "Редактор HUD (Масштаб: " + Math.round(hs * 100) + "%, колёсико — размер). ESC — сохранить.",
                this.width / 2, 10, 0xFFFBBF24);
            for (ItemPreset p : s.itemDatabase) {
                if (!p.isVisible) continue;
                int w = Math.round(getWidgetWidth(p) * hs);
                context.fill(p.x, p.y, p.x + w, p.y + scaledH, 0x40000000);
                renderDashedBorder(context, p.x, p.y, w, scaledH, 0xFFFBBF24);
            }
            for (CustomBind b : s.customBinds) {
                if (!b.showOnHud) continue;
                int w = Math.round(OverlayRenderer.getBindWidgetWidth(textRenderer, b) * hs);
                context.fill(b.x, b.y, b.x + w, b.y + scaledH, 0x40000000);
                renderDashedBorder(context, b.x, b.y, w, scaledH, 0xFF38BDF8);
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
            if (editingBind != null) {
                renderBindPopup(context, mx, my, delta);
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

            } else if (activeTab == 1 || activeTab == 2 || activeTab == 3) {
                if (activeTab == 1 && searchField != null) {
                    searchField.render(context, mx, my, delta);
                    if (searchField.getText().isEmpty() && !searchField.isFocused()) {
                        context.drawText(textRenderer, TextHelper.literal("Поиск..."), searchField.getX() + 4, searchField.getY() + 6, 0xFF64748B, false);
                    }
                }

                int listY = (activeTab == 1 || activeTab == 3) ? (y + 36) : (y + 15);
                int listH = (activeTab == 1 || activeTab == 3) ? (winHeight - 46) : (winHeight - 25);

                context.enableScissor(x, listY, x + WINDOW_WIDTH, listY + listH);

                ItemStack tooltipStack = null;
                int contentH = 0;

                if (activeTab == 1) {
                    List<ItemPreset> filtered = getFilteredPresets(s);
                    contentH = filtered.size() * DB_ITEM_H;

                    if (filtered.isEmpty() && s.favoritesOnly) {
                        context.drawCenteredTextWithShadow(textRenderer, "Нет избранных товаров (нажмите ☆)", x + WINDOW_WIDTH / 2, listY + 30, 0xFF64748B);
                    }

                    int startY = listY - (int) scrollAmount;
                    for (int i = 0; i < filtered.size(); i++) {
                        ItemPreset p = filtered.get(i);
                        int ry = startY + i * DB_ITEM_H;
                        if (ry >= listY - DB_ITEM_H && ry < listY + listH) {
                            ItemStack stack = p.getStack();
                            context.drawItem(stack, x + 10, ry + 5);
                            if (mx >= x + 10 && mx <= x + 26 && my >= ry + 5 && my <= ry + 21) tooltipStack = stack;

                            String name = p.displayName.length() > 15 ? p.displayName.substring(0, 15) + ".." : p.displayName;
                            boolean hoveredAh = p.hasAuctionMin() && mx >= x + 28 && mx <= x + 138 && my >= ry + 14 && my <= ry + 26;
                            boolean hoveredItem = !hoveredAh && mx >= x + 8 && mx <= x + 138 && my >= ry && my < ry + DB_ITEM_H && my >= listY && my <= listY + listH;
                            context.drawText(textRenderer, TextHelper.literal(name), x + 30, ry + 3, hoveredItem ? 0xFF38BDF8 : 0xFFE2E8F0, false);

                            // Auction min price subtitle (clickable to apply)
                            String ahText;
                            int ahColor;
                            if (p.hasAuctionMin()) {
                                double minVal = p.getDisplayedAuctionMin();
                                String age = AuctionTracker.formatAge(p.lastAuctionUpdateTime);
                                ahText = "AH: " + TextHelper.formatK(minVal) + (age.isEmpty() ? "" : " · " + age);
                                if (hoveredAh) ahColor = 0xFFFFFFFF;
                                else ahColor = (p.pricePerItem > 0 && minVal < p.pricePerItem) ? 0xFF4ADE80 : 0xFFFBBF24;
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
                } else if (activeTab == 3) {
                    contentH = s.customBinds.size() * DB_ITEM_H;
                    if (s.customBinds.isEmpty()) {
                        context.drawCenteredTextWithShadow(textRenderer, "Нажмите «+ Добавить бинд» выше", x + WINDOW_WIDTH / 2, listY + 30, 0xFF64748B);
                    }
                    int startY = listY - (int) scrollAmount;
                    for (int i = 0; i < s.customBinds.size(); i++) {
                        CustomBind bind = s.customBinds.get(i);
                        int ry = startY + i * DB_ITEM_H;
                        if (ry >= listY - DB_ITEM_H && ry < listY + listH) {
                            context.drawItem(bind.getIconStack(), x + 10, ry + 5);
                            String lbl = bind.label != null ? bind.label : "";
                            if (lbl.length() > 14) lbl = lbl.substring(0, 14) + "..";
                            boolean hoveredBind = mx >= x + 8 && mx <= x + 178 && my >= ry && my < ry + DB_ITEM_H && my >= listY && my <= listY + listH;
                            context.drawText(textRenderer, TextHelper.literal(lbl), x + 30, ry + 3, hoveredBind ? 0xFF38BDF8 : 0xFFE2E8F0, false);

                            String cmdSub = (bind.command != null ? bind.command : "")
                                    + (bind.keyCode != -1 ? " [" + bind.getKeyDisplayName() + "]" : "");
                            if (cmdSub.length() > 22) cmdSub = cmdSub.substring(0, 22) + "..";
                            matrices.pushMatrix();
                            matrices.translate(x + 30, ry + 15);
                            matrices.scale(0.75f, 0.75f);
                            context.drawText(textRenderer, TextHelper.literal(cmdSub), 0, 0, 0xFF94A3B8, false);
                            matrices.popMatrix();

                            context.fill(x + 10, ry + DB_ITEM_H - 1, x + WINDOW_WIDTH - 10, ry + DB_ITEM_H, 0x22FFFFFF);
                        }
                    }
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

            if (editingBind != null) {
                renderBindPopup(context, mx, my, delta);
            }
        }
    }

    private void renderBindPopup(DrawContext context, int mx, int my, float delta) {
        context.fill(0, 0, this.width, this.height, 0xB0000000);
        int w = 216;
        int h = 166;
        int px = (this.width - w) / 2;
        int py = (this.height - h) / 2;

        context.fill(px, py, px + w, py + h, 0xFF1E293B);
        renderDashedBorder(context, px, py, w, h, 0xFF3B82F6);

        context.drawCenteredTextWithShadow(textRenderer, isNewBind ? "Новый бинд" : "Редактировать бинд", px + w / 2, py + 8, 0xFFFFFFFF);

        context.drawText(textRenderer, TextHelper.literal("Название:"), px + 14, py + 24, 0xFF94A3B8, false);
        if (bindLabelField != null) bindLabelField.render(context, mx, my, delta);

        context.drawText(textRenderer, TextHelper.literal("Команда:"), px + 14, py + 54, 0xFF94A3B8, false);
        if (bindCmdField != null) bindCmdField.render(context, mx, my, delta);

        // Icon preview box
        context.fill(px + 14, py + 86, px + 34, py + 106, 0xFF0F172A);
        context.drawItem(editingBind.getIconStack(), px + 16, py + 88);

        for (CustomButton btn : bindPopupButtons) btn.render(context, mx, my, delta);
    }

    private void openBindPopup(CustomBind bind, boolean isNew) {
        this.editingBind = bind;
        this.isNewBind = isNew;
        this.listeningForCustomBindKey = false;
        this.bindPopupButtons.clear();

        int w = 216;
        int h = 166;
        int px = (this.width - w) / 2;
        int py = (this.height - h) / 2;

        bindLabelField = new TextFieldWidget(textRenderer, px + 14, py + 34, w - 28, 16, TextHelper.literal("Название"));
        bindLabelField.setMaxLength(20);
        bindLabelField.setText(bind.label != null ? bind.label : "");

        bindCmdField = new TextFieldWidget(textRenderer, px + 14, py + 64, w - 28, 16, TextHelper.literal("Команда"));
        bindCmdField.setMaxLength(120);
        bindCmdField.setText(bind.command != null ? bind.command : "");

        // Icon from held item
        bindPopupButtons.add(new CustomButton(px + 40, py + 86, 76, 20, "Из руки", b -> {
            if (client != null && client.player != null && !client.player.getMainHandStack().isEmpty()) {
                bind.iconItemId = Registries.ITEM.getId(client.player.getMainHandStack().getItem()).toString();
            } else {
                ToastManager.getInstance().show("Возьмите предмет в руку!", 0xFF991B1B);
            }
        }, CustomButton.Type.SECONDARY));

        // Cycle preset icons
        bindPopupButtons.add(new CustomButton(px + 120, py + 86, 82, 20, "↻ Иконка", b -> {
            bind.cyclePresetIcon();
        }, CustomButton.Type.SECONDARY));

        // Hotkey button
        bindKeyButton = new CustomButton(px + 14, py + 112, w - 28, 18, "Клавиша: [ " + bind.getKeyDisplayName() + " ]", b -> {
            listeningForCustomBindKey = true;
            b.setMessage(TextHelper.literal("Нажмите клавишу (ESC = сброс)"));
        }, CustomButton.Type.SECONDARY);
        bindPopupButtons.add(bindKeyButton);

        // Save button
        bindPopupButtons.add(new CustomButton(px + 54, py + 138, w - 108, 20, "Сохранить", b -> {
            String lbl = bindLabelField.getText().trim();
            String cmd = bindCmdField.getText().trim();
            if (cmd.isEmpty()) {
                ToastManager.getInstance().show("Введите команду!", 0xFF991B1B);
                return;
            }
            bind.label = lbl.isEmpty() ? cmd : lbl;
            bind.command = cmd;
            ModState state = ModState.getInstance();
            if (isNew && !state.customBinds.contains(bind)) {
                state.customBinds.add(bind);
            }
            state.save();
            closeBindPopup();
            init();
        }, CustomButton.Type.PRIMARY));

        // Close (X)
        bindPopupButtons.add(new CustomButton(px + w - 20, py + 4, 16, 16, "x", b -> closeBindPopup(), CustomButton.Type.TRANSPARENT));
    }

    private void closeBindPopup() {
        this.editingBind = null;
        this.isNewBind = false;
        this.listeningForCustomBindKey = false;
        this.bindLabelField = null;
        this.bindCmdField = null;
        this.bindKeyButton = null;
        this.bindPopupButtons.clear();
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
