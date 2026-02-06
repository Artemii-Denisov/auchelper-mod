package com.auchelper.client;

import com.auchelper.config.ItemPreset;
import com.auchelper.core.SniperManager;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.text.LiteralText;
import net.minecraft.util.Identifier;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class MainTradingScreen extends Screen {

    private final int WINDOW_WIDTH = 250;
    private int activeTab = 0; // 0: Calc, 1: Base, 2: Settings
    
    // Components
    private TextFieldWidget priceField, qtyField, adjField;
    // Database components
    private TextFieldWidget searchField;
    private List<TextFieldWidget> managerFields = new ArrayList<>();
    private List<CustomButton> widgets = new ArrayList<>();
    private List<CustomButton> listButtons = new ArrayList<>(); // New list for clipped buttons
    
    // State
    private boolean listeningForSellKey = false;
    private boolean listeningForSearchKey = false;
    private boolean listeningForEditHudKey = false;
    private boolean listeningForChatSearchKey = false;
    private boolean listeningForToggleKey = false;
    private boolean isEditMode = false; 
    
    private boolean isDraggingWidget = false;
    private boolean isScrolling = false;
    private ItemPreset draggedPreset = null;
    private int dragX, dragY;
    
    // Popup Edit State
    private ItemPreset editingPreset = null;
    private TextFieldWidget popupPriceField;
    private List<CustomButton> popupButtons = new ArrayList<>();
    
    private float scrollAmount = 0;

    public MainTradingScreen() { super(new LiteralText("AucHelper Pro")); }

    @Override
    protected void init() {
        this.buttons.clear(); this.children.clear(); this.widgets.clear(); this.managerFields.clear(); this.listButtons.clear();
        ModState state = ModState.getInstance();
        
        if (state.hudEditing && !isEditMode) isEditMode = true;
        else if (!state.hudEditing && isEditMode) isEditMode = false;

        int winHeight = 240; 
        int x = (this.width - WINDOW_WIDTH) / 2;
        int y = (this.height - winHeight) / 2;
        
        if (isEditMode) return;

        // --- TABS ---
        int tabW = 24; int tabH = 24; int tabY = y - 28;
        addButtonWidget(new CustomButton(x, tabY, tabW, tabH, "🧮", b -> { activeTab=0; init(); }, activeTab==0?CustomButton.Type.PRIMARY:CustomButton.Type.SECONDARY));
        addButtonWidget(new CustomButton(x + tabW + 4, tabY, tabW, tabH, "📋", b -> { activeTab=1; init(); }, activeTab==1?CustomButton.Type.PRIMARY:CustomButton.Type.SECONDARY));
        addButtonWidget(new CustomButton(x + (tabW + 4)*2, tabY, tabW, tabH, "⚙", b -> { activeTab=2; init(); }, activeTab==2?CustomButton.Type.PRIMARY:CustomButton.Type.SECONDARY));
        
        // Close Button
        addButtonWidget(new CustomButton(x + WINDOW_WIDTH - 24, tabY, 24, 24, "✖", b -> client.openScreen(null), CustomButton.Type.SECONDARY));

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
            qtyField = addField(startX, contentY, inputWidth, "Кол-во", state.quantityPerItemInput, s -> state.quantityPerItemInput=s);
            
            boolean isPerItem = state.mode == ModState.CalculationMode.PER_ITEM;
            qtyField.setEditable(isPerItem);
            qtyField.active = isPerItem;

            addButtonWidget(new CustomButton(startX + inputWidth + spacing, contentY, iconWidth, 20, "✋", b -> { 
                if(client.player!=null && isPerItem) { String c=String.valueOf(client.player.getMainHandStack().getCount()); qtyField.setText(c); state.quantityPerItemInput=c; }
            }, isPerItem ? CustomButton.Type.SECONDARY : CustomButton.Type.TRANSPARENT));
            
            contentY += 20 + GAP;
            contentY += 20; // Result Space

            // Save to Auto - Pass current mode explicitly!
            boolean isTotalMode = state.mode == ModState.CalculationMode.TOTAL_PRICE;
            double savePrice = isTotalMode ? state.parseNumber(state.totalPriceInput) : state.getPricePerItem();
            addButtonWidget(new CustomButton(x+PADDING, contentY, WINDOW_WIDTH-2*PADDING, 20, "+ В авто-продажу", b -> SniperManager.saveHeldItem(savePrice, isTotalMode), CustomButton.Type.DASHED));
            contentY += 20 + GAP;
            
            // Adjust buttons
            int adjW = 60; int btnS = 20;
            int rowX = x + (WINDOW_WIDTH - (adjW + 2*btnS + 2*GAP + 24))/2;
            addButtonWidget(new CustomButton(rowX, contentY, btnS, 20, "-", b -> { state.applyAdjustment(-1); init(); }, CustomButton.Type.SECONDARY));
            
            TextFieldWidget af = new TextFieldWidget(textRenderer, rowX + btnS + GAP, contentY+1, adjW, 18, new LiteralText(""));
            af.setText(state.adjustmentInput); af.setChangedListener(s -> state.adjustmentInput = s);
            addChild(af); adjField = af; 
            
            addButtonWidget(new CustomButton(rowX + btnS + GAP + adjW + GAP, contentY, 24, 20, state.adjustmentIsPercent?"%":"$", b -> { state.adjustmentIsPercent=!state.adjustmentIsPercent; b.setMessage(new LiteralText(state.adjustmentIsPercent?"%":"$")); }, CustomButton.Type.SECONDARY));
            addButtonWidget(new CustomButton(rowX + btnS + GAP + adjW + GAP + 24 + GAP, contentY, btnS, 20, "+", b -> { state.applyAdjustment(1); init(); }, CustomButton.Type.SECONDARY));
            contentY += 20 + GAP*2;

            int footerY = y + winHeight - 24 - 10;
            int bw = (WINDOW_WIDTH - 2*20 - 2*GAP)/3;
            addButtonWidget(new CustomButton(x+20, footerY, bw, 24, "Копия", b -> state.copyToClipboard(String.valueOf(state.getSellPrice())), CustomButton.Type.SECONDARY));
            
            addButtonWidget(new CustomButton(x+20+bw+GAP, footerY, bw, 24, "Все", b -> {
                 if(client.player!=null) client.player.sendMessage(new LiteralText("§e[Helper] Массовая продажа в разработке!"), false);
            }, CustomButton.Type.SECONDARY));
            
            addButtonWidget(new CustomButton(x+20+2*(bw+GAP), footerY, bw, 24, "Продать", b -> {
                long p=state.getSellPrice(); 
                if(p>0 && client.player!=null){ 
                    client.player.sendChatMessage("/ah sell " + p);
                    ToastManager.getInstance().show("Helper: Команда отправлена (" + p + ")", 0xFFE2E8F0);
                }
            }, CustomButton.Type.PRIMARY));

        } else if (activeTab == 1) {
            // Database Tab
            searchField = addField(x+10, contentY, WINDOW_WIDTH-20, "Поиск...", state.searchQuery, s -> { state.searchQuery=s; init(); });
            contentY += 20 + GAP;

            int listY = contentY;
            int listH = y + winHeight - 10 - listY;
            int itemH = 24;
            
            List<ItemPreset> filtered = state.itemDatabase.stream()
                .filter(p -> state.searchQuery.isEmpty() || p.displayName.toLowerCase().contains(state.searchQuery.toLowerCase()))
                .collect(Collectors.toList());
            
            int contentH = filtered.size() * itemH;
            int maxScroll = Math.max(0, contentH - listH);
            if (scrollAmount > maxScroll) scrollAmount = maxScroll;
            if (scrollAmount < 0) scrollAmount = 0;
            
            int startY = listY - (int)scrollAmount;
            
            for (int i=0; i < filtered.size(); i++) {
                ItemPreset p = filtered.get(i);
                int rowY = startY + i*itemH;
                
                if (rowY >= listY - itemH && rowY < listY + listH) {
                    // Layout: [Name] [Price Input] [Mode Toggle] [Eye] [X]
                    // Adjust widths to fit
                    
                    int delX = x + WINDOW_WIDTH - 24;
                    int eyeX = delX - 22;
                    int modeX = eyeX - 22;
                    int inputX = modeX - 45 - 4;
                    
                    // Price Input
                    TextFieldWidget pf = new TextFieldWidget(textRenderer, inputX, rowY+2, 45, 16, new LiteralText("")); 
                    pf.setText(state.formatInput(p.pricePerItem));
                    pf.setChangedListener(s -> { p.pricePerItem = state.parseNumber(s); state.save(); });
                    addChild(pf); managerFields.add(pf);
                    
                    // Mode Toggle Button (New!)
                    String mTxt = p.isTotalPrice ? "Σ" : "$";
                    int mCol = p.isTotalPrice ? 0xFFFFAA00 : 0xFF55FF55;
                    
                    CustomButton mBtn = new CustomButton(modeX, rowY+2, 20, 16, mTxt, b -> {
                        p.isTotalPrice = !p.isTotalPrice;
                        state.save();
                        init();
                    }, CustomButton.Type.SECONDARY);
                    mBtn.setCustomTextColor(mCol);
                    listButtons.add(mBtn);
                    
                    // Eye
                    listButtons.add(new CustomButton(eyeX, rowY+2, 18, 16, p.isVisible ? "👁" : "Ø", b -> { p.isVisible = !p.isVisible; b.setMessage(new LiteralText(p.isVisible ? "👁" : "Ø")); state.save(); }, CustomButton.Type.TRANSPARENT));
                    
                    // Delete
                    int idx = state.itemDatabase.indexOf(p);
                    listButtons.add(new CustomButton(delX, rowY+2, 16, 16, "x", b -> { state.itemDatabase.remove(idx); state.save(); init(); }, CustomButton.Type.TRANSPARENT));
                }
            }

        } else if (activeTab == 2) {
            contentY += 10;
            int S_PAD = 20;
            addButtonWidget(new CustomButton(x+S_PAD, contentY, WINDOW_WIDTH-2*S_PAD, 20, "Редактировать HUD", b -> { 
                isEditMode = true; state.hudEditing = true; state.save(); init(); 
            }, CustomButton.Type.SECONDARY));
            contentY += 20 + GAP;

            addButtonWidget(new CustomButton(x+S_PAD, contentY, WINDOW_WIDTH-2*S_PAD, 20, "ПвП Режим: " + (state.pvpMode?"ВКЛ":"ВЫКЛ"), b -> { state.pvpMode = !state.pvpMode; init(); state.save(); }, state.pvpMode?CustomButton.Type.PRIMARY:CustomButton.Type.SECONDARY));
            contentY += 20 + GAP;
            
            String keyText = listeningForSellKey ? "[ ... ]" : "[ " + state.sellKeyName + " ]";
            addButtonWidget(new CustomButton(x+S_PAD, contentY, WINDOW_WIDTH-2*S_PAD, 20, "Клавиша продажи: " + keyText, b -> { listeningForSellKey = true; init(); }, CustomButton.Type.SECONDARY));
            contentY += 20 + GAP;
            
            String searchKeyText = listeningForSearchKey ? "[ ... ]" : "[ " + state.searchKeyName + " ]";
            addButtonWidget(new CustomButton(x+S_PAD, contentY, WINDOW_WIDTH-2*S_PAD, 20, "Клавиша поиска (/ah): " + searchKeyText, b -> { listeningForSearchKey = true; init(); }, CustomButton.Type.SECONDARY));
            contentY += 20 + GAP;
            
            String chatSearchText = listeningForChatSearchKey ? "[ ... ]" : "[ " + state.chatSearchKeyName + " ]";
            addButtonWidget(new CustomButton(x+S_PAD, contentY, WINDOW_WIDTH-2*S_PAD, 20, "Клавиша чат-поиска (.): " + chatSearchText, b -> { listeningForChatSearchKey = true; init(); }, CustomButton.Type.SECONDARY));
            contentY += 20 + GAP;
            
            String editHudText = listeningForEditHudKey ? "[ ... ]" : "[ " + state.editHudKeyName + " ]";
            addButtonWidget(new CustomButton(x+S_PAD, contentY, WINDOW_WIDTH-2*S_PAD, 20, "Клавиша редактора HUD: " + editHudText, b -> { listeningForEditHudKey = true; init(); }, CustomButton.Type.SECONDARY));
            contentY += 20 + GAP;
            
            String toggleText = listeningForToggleKey ? "[ ... ]" : "[ " + state.toggleKeyName + " ]";
            addButtonWidget(new CustomButton(x+S_PAD, contentY, WINDOW_WIDTH-2*S_PAD, 20, "Клавиша меню: " + toggleText, b -> { listeningForToggleKey = true; init(); }, CustomButton.Type.SECONDARY));
        }
    }

    private TextFieldWidget addField(int x, int y, int w, String h, String v, java.util.function.Consumer<String> c) {
        TextFieldWidget f = new TextFieldWidget(textRenderer, x, y, w, 20, new LiteralText(h));
        f.setMaxLength(32); f.setText(v); f.setChangedListener(c);
        addChild(f); return f;
    }
    private void addButtonWidget(CustomButton b) { addButton(b); widgets.add(b); }

    @Override
    public void render(MatrixStack matrices, int mx, int my, float delta) {
        if (isEditMode) {
            drawCenteredText(matrices, textRenderer, "Режим редактирования HUD. Нажмите ESC или ALT для сохранения.", this.width/2, 10, 0xFFFBBF24);
            ModState s = ModState.getInstance();
            for (ItemPreset p : s.itemDatabase) {
                if (!p.isVisible) continue;
                fill(matrices, p.x, p.y, p.x+40, p.y+22, 0x80000000);
                renderDashedBorder(matrices, p.x, p.y, 40, 22, 0xFFFBBF24);
                client.getItemRenderer().renderInGuiWithOverrides(p.getStack(), p.x+4, p.y+3);
            }
            
            if (editingPreset != null) {
                fill(matrices, 0, 0, this.width, this.height, 0xA0000000);
                int w = 180; int h = 130;
                int px = (this.width - w) / 2;
                int py = (this.height - h) / 2;
                
                fill(matrices, px, py, px + w, py + h, 0xFF1E293B);
                renderDashedBorder(matrices, px, py, w, h, 0xFF3B82F6);
                
                drawCenteredText(matrices, textRenderer, "Редактирование", px + w/2, py + 10, 0xFFFFFFFF);
                
                if (popupPriceField != null) popupPriceField.render(matrices, mx, my, delta);
                for (CustomButton btn : popupButtons) btn.render(matrices, mx, my, delta);
            }
        } else {
            this.renderBackground(matrices); 
            int winHeight = 240;
            int x = (this.width - WINDOW_WIDTH) / 2;
            int y = (this.height - winHeight) / 2;
            
            fill(matrices, x, y, x + WINDOW_WIDTH, y + winHeight, 0xEE0F172A);
            int borderCol = 0xFF334155;
            fill(matrices, x, y, x+WINDOW_WIDTH, y+1, borderCol);
            fill(matrices, x, y+winHeight-1, x+WINDOW_WIDTH, y+winHeight, borderCol);
            fill(matrices, x, y, x+1, y+winHeight, borderCol);
            fill(matrices, x+WINDOW_WIDTH-1, y, x+WINDOW_WIDTH, y+winHeight, borderCol);

            ModState s = ModState.getInstance();
            Theme t = Theme.DARK;

            if (activeTab == 0) {
                String r = s.formatCurrency(s.getSellPrice());
                float sc = 1.6f;
                int txtW = textRenderer.getWidth(r);
                int centerX = x + WINDOW_WIDTH/2 - (int)(txtW*sc)/2;
                int centerY = y + 68;
                
                matrices.push(); matrices.translate(centerX, centerY, 0); matrices.scale(sc,sc,1);
                textRenderer.drawWithShadow(matrices, new LiteralText(r), 0, 0, t.accentGold);
                matrices.pop();
                
                if(priceField!=null) {
                    double val = s.parseNumber(priceField.getText());
                    int col = (val == 0 && !priceField.getText().trim().isEmpty()) ? 0xFF5555 : 0xE0E0E0;
                    priceField.setEditableColor(col);
                    priceField.render(matrices,mx,my,delta); 
                }
                if(qtyField!=null) qtyField.render(matrices,mx,my,delta);
                if(adjField!=null) adjField.render(matrices,mx,my,delta);
                
            } else if (activeTab == 1) {
                 if(searchField!=null) {
                     searchField.render(matrices,mx,my,delta);
                     if (searchField.getText().isEmpty() && !searchField.isFocused()) {
                        textRenderer.draw(matrices, new LiteralText("Поиск..."), searchField.x + 4, searchField.y + 6, 0xFF64748B);
                     }
                 }
                 
                 int listY = y + 10 + 20 + 6;
                 int listH = y + winHeight - 10 - listY;
                 
                 double scale = client.getWindow().getScaleFactor();
                 int sx = (int)(x * scale);
                 int sy = client.getWindow().getFramebufferHeight() - (int)((listY + listH) * scale);
                 int sw = (int)(WINDOW_WIDTH * scale);
                 int sh = (int)(listH * scale);
                 
                 RenderSystem.enableScissor(sx, sy, sw, sh);
                 
                 int itemH = 24;
                 
                 List<ItemPreset> filtered = s.itemDatabase.stream()
                    .filter(p -> s.searchQuery.isEmpty() || p.displayName.toLowerCase().contains(s.searchQuery.toLowerCase()))
                    .collect(Collectors.toList());
                    
                 int contentH = filtered.size() * itemH;
                 int maxScroll = Math.max(0, contentH - listH);
                 int startY = listY - (int)scrollAmount;
                 
                 ItemStack tooltipStack = null;
                 for(int i=0; i<filtered.size(); i++) {
                     ItemPreset p = filtered.get(i);
                     int ry = startY + i*itemH;
                     if (ry >= listY - itemH && ry < listY + listH) {
                         ItemStack stack = p.getStack();
                         
                         client.getItemRenderer().renderInGuiWithOverrides(stack, x+10, ry);
                         if (mx >= x+10 && mx <= x+26 && my >= ry && my <= ry+16) {
                             tooltipStack = stack;
                         }
                         
                         String name = p.displayName.length()>10 ? p.displayName.substring(0,10)+".." : p.displayName;
                         textRenderer.draw(matrices, new LiteralText(name), x+30, ry+6, 0xFFE2E8F0);
                         
                         // No extra text indicator needed since we have a button now?
                         // The button itself shows $ or Σ.
                     }
                 }
                 for(TextFieldWidget f : managerFields) f.render(matrices,mx,my,delta);
                 for(CustomButton b : listButtons) b.render(matrices, mx, my, delta);
                 
                 RenderSystem.disableScissor();
                 
                 if (tooltipStack != null) renderTooltip(matrices, tooltipStack, mx, my);
                 
                 if (maxScroll > 0) {
                     int barH = (int)((float)listH / contentH * listH);
                     if (barH < 20) barH = 20;
                     int barY = listY + (int)(scrollAmount / maxScroll * (listH - barH));
                     int barX = x + WINDOW_WIDTH - 6;
                     fill(matrices, barX, listY, barX+4, listY+listH, 0x40000000);
                     fill(matrices, barX, barY, barX+4, barY+barH, 0xFF606060);
                 }
            }
            super.render(matrices, mx, my, delta);
        }
    }
    
    @Override
    public boolean mouseScrolled(double x, double y, double amount) {
        if (activeTab == 1) {
            int listH = 240 - 10 - (10 + 20 + 6);
            int contentH = ModState.getInstance().itemDatabase.size() * 24; 
            int maxScroll = Math.max(0, contentH - listH);
            
            scrollAmount -= amount * 20; 
            if (scrollAmount < 0) scrollAmount = 0;
            if (scrollAmount > maxScroll) scrollAmount = maxScroll;
            
            init(); 
            return true;
        }
        return super.mouseScrolled(x, y, amount);
    }

    private void renderDashedBorder(MatrixStack m, int x, int y, int w, int h, int col) {
        int step = 4;
        for (int i = 0; i < w; i += step * 2) fill(m, x + i, y, x + Math.min(i + step, w), y + 1, col);
        for (int i = 0; i < h; i += step * 2) fill(m, x, y + i, x + 1, y + Math.min(i + step, h), col);
        for (int i = 0; i < h; i += step * 2) fill(m, x + w - 1, y + i, x + w, y + Math.min(i + step, h), col);
        for (int i = 0; i < w; i += step * 2) fill(m, x + i, y + h - 1, x + Math.min(i + step, w), y + h, col);
    }

    @Override
    public boolean mouseClicked(double x, double y, int b) {
        if (editingPreset != null) {
             if (popupPriceField != null) popupPriceField.mouseClicked(x, y, b);
             for (CustomButton btn : new ArrayList<>(popupButtons)) btn.mouseClicked(x, y, b);
             return true; 
        }

        if (isEditMode) {
            ModState s = ModState.getInstance();
            for (ItemPreset p : s.itemDatabase) {
                if (!p.isVisible) continue;
                if (x >= p.x && x <= p.x + 40 && y >= p.y && y <= p.y + 22) {
                    if (b == 1) { // Right Click
                        openPopup(p);
                        return true;
                    } else { // Left Click (Drag)
                        draggedPreset = p; dragX = (int)x - p.x; dragY = (int)y - p.y; isDraggingWidget = true;
                        return true;
                    }
                }
            }
            return false;
        }
        
        boolean handled = super.mouseClicked(x, y, b);
        
        if (activeTab == 0) {
            updateFocus(priceField, x, y);
            updateFocus(qtyField, x, y);
            updateFocus(adjField, x, y);
        } else if (activeTab == 1) {
            updateFocus(searchField, x, y);
            
            int winH = 240;
            int winY = (this.height - winH) / 2;
            int winX = (this.width - WINDOW_WIDTH) / 2;
            int listY = winY + 36;
            int listH = winH - 46;
            int barX = winX + WINDOW_WIDTH - 6;
            
            if (x >= barX && x <= barX + 6 && y >= listY && y <= listY + listH) {
                isScrolling = true;
                return true;
            }
            
            for(TextFieldWidget f : managerFields) updateFocus(f, x, y);
            for(CustomButton btn : listButtons) if(btn.mouseClicked(x, y, b)) return true;
        }
        
        return handled;
    }
    
    private void updateFocus(TextFieldWidget f, double x, double y) {
        if (f == null || !f.isVisible()) return;
        if (!f.isMouseOver(x, y)) {
            f.setTextFieldFocused(false);
        }
    }
    
    @Override 
    public boolean mouseReleased(double x, double y, int b) { 
        isScrolling = false;
        if (isDraggingWidget) {
            isDraggingWidget = false; draggedPreset = null; ModState.getInstance().save();
            return true;
        }
        return super.mouseReleased(x,y,b); 
    }
    
    @Override 
    public boolean mouseDragged(double x, double y, int b, double dx, double dy) { 
        if (isDraggingWidget && draggedPreset != null) {
            draggedPreset.x = (int)x - dragX;
            draggedPreset.y = (int)y - dragY;
            return true;
        }
        
        if (isScrolling && activeTab == 1) {
            ModState s = ModState.getInstance();
            List<ItemPreset> filtered = s.itemDatabase.stream()
                .filter(p -> s.searchQuery.isEmpty() || p.displayName.toLowerCase().contains(s.searchQuery.toLowerCase()))
                .collect(Collectors.toList());
            
            int contentH = filtered.size() * 24;
            int listH = 240 - 46;
            int maxScroll = Math.max(0, contentH - listH);
            
            if (maxScroll > 0) {
                float ratio = (float)contentH / listH;
                scrollAmount += dy * ratio;
                if (scrollAmount < 0) scrollAmount = 0;
                if (scrollAmount > maxScroll) scrollAmount = maxScroll;
                init();
            }
            return true;
        }
        
        return super.mouseDragged(x,y,b,dx,dy); 
    }

    @Override
    public boolean keyPressed(int k, int s, int m) {
        if (editingPreset != null) {
            if (k == GLFW.GLFW_KEY_ESCAPE) { closePopup(); return true; }
            if (popupPriceField != null) return popupPriceField.keyPressed(k, s, m);
            return true;
        }
        
        if (isEditMode) {
            if (k == GLFW.GLFW_KEY_ESCAPE || k == ModState.getInstance().toggleKeyCode) {
                isEditMode = false;
                ModState.getInstance().hudEditing = false;
                ModState.getInstance().save();
                init(); 
                return true;
            }
            return false;
        }
    
        if (listeningForSellKey) {
            if (k != GLFW.GLFW_KEY_ESCAPE) {
                ModState st = ModState.getInstance();
                st.sellKeyCode = k;
                st.sellKeyName = getKeyName(k, s);
                st.save();
            }
            listeningForSellKey = false; init(); return true;
        }
        if (listeningForSearchKey) {
            if (k != GLFW.GLFW_KEY_ESCAPE) {
                ModState st = ModState.getInstance();
                st.searchKeyCode = k;
                st.searchKeyName = getKeyName(k, s);
                st.save();
            }
            listeningForSearchKey = false; init(); return true;
        }
        if (listeningForChatSearchKey) {
            if (k != GLFW.GLFW_KEY_ESCAPE) {
                ModState st = ModState.getInstance();
                st.chatSearchKeyCode = k;
                st.chatSearchKeyName = getKeyName(k, s);
                st.save();
            }
            listeningForChatSearchKey = false; init(); return true;
        }
        if (listeningForEditHudKey) {
            if (k != GLFW.GLFW_KEY_ESCAPE) {
                ModState st = ModState.getInstance();
                st.editHudKeyCode = k;
                st.editHudKeyName = getKeyName(k, s);
                st.save();
            }
            listeningForEditHudKey = false; init(); return true;
        }
        if (listeningForToggleKey) {
            if (k != GLFW.GLFW_KEY_ESCAPE) {
                ModState st = ModState.getInstance();
                st.toggleKeyCode = k;
                st.toggleKeyName = getKeyName(k, s);
                st.save();
            }
            listeningForToggleKey = false; init(); return true;
        }
        
        if (activeTab == 1 && searchField.isFocused()) {
            return searchField.keyPressed(k, s, m);
        }
        
        return super.keyPressed(k, s, m);
    }
    
    @Override
    public boolean charTyped(char c, int m) {
        if (editingPreset != null) {
            if (popupPriceField != null) return popupPriceField.charTyped(c, m);
            return true;
        }

        if (activeTab == 1 && searchField.isFocused()) {
            return searchField.charTyped(c, m);
        }
        return super.charTyped(c, m);
    }
    
    private String getKeyName(int k, int s) {
        String n = GLFW.glfwGetKeyName(k, s);
        return n != null ? n.toUpperCase() : "K" + k;
    }
    
    private void openPopup(ItemPreset p) {
        this.editingPreset = p;
        this.popupButtons.clear();
        ModState s = ModState.getInstance();
        
        int w = 180; int h = 130;
        int x = (this.width - w) / 2;
        int y = (this.height - h) / 2;
        
        // Price Field
        popupPriceField = new TextFieldWidget(textRenderer, x + 20, y + 35, w - 40, 20, new LiteralText("Price"));
        popupPriceField.setMaxLength(32);
        popupPriceField.setText(s.formatInput(p.pricePerItem));
        
        // Mode Button
        String mTxt = p.isTotalPrice ? "Цена: Общая (Σ)" : "Цена: За шт ($)";
        CustomButton modeBtn = new CustomButton(x + 20, y + 65, w - 40, 20, mTxt, b -> {
            p.isTotalPrice = !p.isTotalPrice;
            b.setMessage(new LiteralText(p.isTotalPrice ? "Цена: Общая (Σ)" : "Цена: За шт ($)"));
        }, CustomButton.Type.SECONDARY);
        popupButtons.add(modeBtn);
        
        // Save Button
        CustomButton saveBtn = new CustomButton(x + 50, y + 95, w - 100, 20, "Сохранить", b -> {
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
}