package com.auchelper.client;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.LiteralText;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class OverlayScreen extends Screen {

    private TextFieldWidget priceField, qtyField, totalField, qtyTotalField, adjField;
    private List<CustomButton> mainWidgets = new ArrayList<>();
    private List<CustomButton> settingsWidgets = new ArrayList<>();
    private List<CustomButton> headerWidgets = new ArrayList<>();
    
    private KeyBinding selectedKeyBinding = null; 

    private boolean isTradeTab = true;
    private boolean isDragging = false;
    private int dragX = 0, dragY = 0;
    private final int HEADER_H = 24;

    public OverlayScreen() {
        super(new LiteralText("AucHelper Pro"));
    }
    
    // --- PUBLIC HELPERS (Declared first to avoid scope issues) ---
    public void updateVisibility() { 
        boolean p = ModState.getInstance().mode == ModState.CalculationMode.PER_ITEM; 
        if(priceField!=null) { priceField.setVisible(p); priceField.setEditable(p); } 
        if(qtyField!=null) { qtyField.setVisible(p); qtyField.setEditable(p); } 
        if(totalField!=null) { totalField.setVisible(!p); totalField.setEditable(!p); } 
        if(qtyTotalField!=null) { qtyTotalField.setVisible(!p); qtyTotalField.setEditable(!p); } 
    }

    @Override
    protected void init() {
        this.buttons.clear(); this.children.clear();
        this.mainWidgets.clear(); this.settingsWidgets.clear(); this.headerWidgets.clear();
        
        ModState state = ModState.getInstance();
        
        if (state.isSettingsOpen) {
            initSettings(state);
            return;
        }

        if (state.isCollapsed) {
            initCollapsed(state);
            return;
        }

        initFull(state);
    }
    
    private void initCollapsed(ModState state) {
        state.width = 180;
        state.height = 100;
        int x = state.x; int y = state.y; int w = state.width;
        
        addHeaderButtons(x, y, w);
        
        int btnY = y + state.height - 24;
        CustomButton btnCopy = new CustomButton(x + 4, btnY, (w - 12)/2, 20, "Копия", b -> state.copyToClipboard(String.valueOf(state.getSellPrice())), CustomButton.Type.SECONDARY);
        addButton(btnCopy); mainWidgets.add(btnCopy);
        
        CustomButton btnSell = new CustomButton(x + 4 + (w - 12)/2 + 4, btnY, (w - 12)/2, 20, "Выставить", b -> {
             long price = state.getSellPrice();
             if (client.player != null && price > 0) {
                 client.player.sendChatMessage("/ah sell " + price);
                 client.openScreen(null);
             }
        }, CustomButton.Type.PRIMARY);
        addButton(btnSell); mainWidgets.add(btnSell);
    }
    
    private void initFull(ModState state) {
        state.width = 200;
        state.height = 260;
        int x = state.x; int y = state.y; int w = state.width; int p = 8;
        
        addHeaderButtons(x, y, w);
        
        int tY = y + HEADER_H + 6;
        int tW = (w - 2*p)/2;
        CustomButton t1 = new CustomButton(x+p, tY, tW-2, 20, "Торг", b -> { isTradeTab=true; init(); }, isTradeTab ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY);
        CustomButton t2 = new CustomButton(x+p+tW+2, tY, tW-2, 20, "Калькулятор", b -> { isTradeTab=false; init(); }, !isTradeTab ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY);
        addButton(t1); addButton(t2); mainWidgets.add(t1); mainWidgets.add(t2);
        
        int cY = tY + 25;
        
        if (isTradeTab) {
            CustomButton mBtn = new CustomButton(x+p, cY, w-2*p, 20, state.mode == ModState.CalculationMode.PER_ITEM ? "Режим: За штуку" : "Режим: Общая цена", b -> {
                state.mode = (state.mode == ModState.CalculationMode.PER_ITEM) ? ModState.CalculationMode.TOTAL_PRICE : ModState.CalculationMode.PER_ITEM;
                b.setMessage(new LiteralText(state.mode == ModState.CalculationMode.PER_ITEM ? "Режим: За штуку" : "Режим: Общая цена"));
                updateVisibility();
            }, CustomButton.Type.SECONDARY);
            addButton(mBtn); mainWidgets.add(mBtn);
            
            int fY = cY + 25;
            priceField = createField(x+p, fY, w-2*p, "Цена за шт", state.pricePerItemInput, s -> state.pricePerItemInput=s);
            qtyField = createField(x+p, fY+22, (w-2*p)/2, "Кол-во", state.quantityPerItemInput, s -> state.quantityPerItemInput=s);
            totalField = createField(x+p, fY, w-2*p, "Общая цена", state.totalPriceInput, s -> state.totalPriceInput=s);
            qtyTotalField = createField(x+p, fY+22, (w-2*p)/2, "Всего шт", state.quantityTotalInput, s -> state.quantityTotalInput=s);
            
            int hX = x+p+(w-2*p)/2 + 4;
            CustomButton bHand = new CustomButton(hX, fY+21, 20, 20, "#", b -> setQtyFromHand(state), CustomButton.Type.SECONDARY);
            CustomButton b64 = new CustomButton(hX+24, fY+21, 20, 20, "64", b -> setQty(state, "64"), CustomButton.Type.SECONDARY);
            addButton(bHand); addButton(b64); mainWidgets.add(bHand); mainWidgets.add(b64);
            
            int aY = fY + 50;
            CustomButton bMinus = new CustomButton(x+p, aY, 20, 20, "-", b -> state.applyAdjustment(-1), CustomButton.Type.SECONDARY);
            adjField = createField(x+p+24, aY+1, 40, "", state.adjustmentInput, s -> state.adjustmentInput=s);
            CustomButton bUnit = new CustomButton(x+p+68, aY, 20, 20, state.adjustmentIsPercent ? "%" : "$", b -> { state.adjustmentIsPercent=!state.adjustmentIsPercent; b.setMessage(new LiteralText(state.adjustmentIsPercent?"%":"$")); }, CustomButton.Type.SECONDARY);
            CustomButton bPlus = new CustomButton(x+p+92, aY, 20, 20, "+", b -> state.applyAdjustment(1), CustomButton.Type.SECONDARY);
            addButton(bMinus); addButton(bUnit); addButton(bPlus);
            mainWidgets.add(bMinus); mainWidgets.add(bUnit); mainWidgets.add(bPlus);
            
            int acY = aY + 30;
            CustomButton copy = new CustomButton(x+p, acY, (w-2*p)/2-2, 22, "Копия", b -> state.copyToClipboard(String.valueOf(state.getSellPrice())), CustomButton.Type.SECONDARY);
            CustomButton sell = new CustomButton(x+p+(w-2*p)/2+2, acY, (w-2*p)/2-2, 22, "В /ah", b -> {
                 long price = state.getSellPrice();
                 if(client.player!=null && price>0) { client.player.sendChatMessage("/ah sell "+price); client.openScreen(null); }
            }, CustomButton.Type.PRIMARY);
            addButton(copy); addButton(sell); mainWidgets.add(copy); mainWidgets.add(sell);
            updateVisibility();
        } else {
            int calcY = cY + 40;
            int bW=32; int bH=20; int g=3;
            int sX = x + (w - (4*bW+3*g))/2;
            String[] keys = {"7","8","9","/","4","5","6","*","1","2","3","-","C","0","=","+"};
            for(int i=0; i<keys.length; i++) {
                String k = keys[i];
                CustomButton b = new CustomButton(sX + (i%4)*(bW+g), calcY + (i/4)*(bH+g), bW, bH, k, btn -> handleCalc(state, k), CustomButton.Type.SECONDARY);
                addButton(b); mainWidgets.add(b);
            }
        }
    }
    
    private void initSettings(ModState state) {
        state.width = 240; state.height = 200;
        int x = state.x; int y = state.y; int w = state.width;
        addHeaderButtons(x, y, w);
        int cY = y + HEADER_H + 10;
        
        addKeybindRow(x+10, cY, w, "Меню (Вкл/Выкл)", AucHelperClient.toggleKey);
        addKeybindRow(x+10, cY+30, w, "Фокус (Курсор)", AucHelperClient.focusKey);
        addKeybindRow(x+10, cY+60, w, "Быстрая продажа", AucHelperClient.sellKey);
        
        CustomButton back = new CustomButton(x+10, y+state.height-30, w-20, 20, "Назад", b -> { state.isSettingsOpen=false; init(); }, CustomButton.Type.PRIMARY);
        addButton(back); settingsWidgets.add(back);
    }
    
    private void addKeybindRow(int x, int y, int w, String label, KeyBinding binding) {
        String keyName = selectedKeyBinding == binding ? "> ... <" : binding.getBoundKeyLocalizedText().getString();
        CustomButton btn = new CustomButton(x + w - 110, y, 100, 20, keyName, b -> {
            selectedKeyBinding = binding;
            b.setMessage(new LiteralText("> ... <"));
        }, selectedKeyBinding == binding ? CustomButton.Type.PRIMARY : CustomButton.Type.SECONDARY);
        addButton(btn); settingsWidgets.add(btn);
    }
    
    private void addHeaderButtons(int x, int y, int w) {
        int sz = 16; int rx = x + w - 4; int hy = y + 4;
        CustomButton bX = new CustomButton(rx-sz, hy, sz, sz, "x", b -> {
            ModState.getInstance().isWindowVisible = false; ModState.getInstance().save(); client.openScreen(null);
        }, CustomButton.Type.TRANSPARENT);
        CustomButton bS = new CustomButton(rx-sz*2-2, hy, sz, sz, "S", b -> { ModState.getInstance().isSettingsOpen = !ModState.getInstance().isSettingsOpen; init(); }, CustomButton.Type.TRANSPARENT);
        CustomButton bP = new CustomButton(rx-sz*3-4, hy, sz, sz, ModState.getInstance().isPinned?"P":"p", b -> { ModState s=ModState.getInstance(); s.isPinned=!s.isPinned; b.setMessage(new LiteralText(s.isPinned?"P":"p")); s.save(); }, CustomButton.Type.TRANSPARENT);
        CustomButton bC = new CustomButton(rx-sz*4-6, hy, sz, sz, ModState.getInstance().isCollapsed?"+":"_", b -> { ModState s=ModState.getInstance(); s.isCollapsed=!s.isCollapsed; init(); s.save(); }, CustomButton.Type.TRANSPARENT);
        addButton(bX); addButton(bS); addButton(bP); addButton(bC);
        headerWidgets.add(bX); headerWidgets.add(bS); headerWidgets.add(bP); headerWidgets.add(bC);
    }
    
    private TextFieldWidget createField(int x, int y, int w, String hint, String val, java.util.function.Consumer<String> consumer) {
        TextFieldWidget f = new TextFieldWidget(textRenderer, x, y, w, 18, new LiteralText(hint));
        f.setMaxLength(32); f.setText(val); f.setChangedListener(consumer);
        addChild(f); return f;
    }
    
    @Override
    public void render(MatrixStack matrices, int mouseX, int mouseY, float delta) {
        ModState state = ModState.getInstance();
        Theme theme = Theme.DARK;
        
        fill(matrices, state.x, state.y, state.x + state.width, state.y + state.height, theme.windowBackground);
        int bx = state.x, by = state.y, bw = state.width, bh = state.height;
        int bc = theme.borderColor;
        fill(matrices, bx, by, bx+bw, by+1, bc); fill(matrices, bx, by+bh-1, bx+bw, by+bh, bc);
        fill(matrices, bx, by, bx+1, by+bh, bc); fill(matrices, bx+bw-1, by, bx+bw, by+bh, bc);
        
        fill(matrices, bx, by, bx+bw, by+HEADER_H, theme.headerBackground);
        textRenderer.draw(matrices, new LiteralText("AucHelper Pro"), bx+8, by+8, theme.textColor);
        
        if (state.isSettingsOpen) {
            textRenderer.draw(matrices, new LiteralText("Меню (Вкл/Выкл)"), bx+10, by+HEADER_H+10+6, theme.textColor);
            textRenderer.draw(matrices, new LiteralText("Фокус (Курсор)"), bx+10, by+HEADER_H+40+6, theme.textColor);
            textRenderer.draw(matrices, new LiteralText("Быстрая продажа"), bx+10, by+HEADER_H+70+6, theme.textColor);
            textRenderer.draw(matrices, new LiteralText("Нажмите кнопку, затем клавишу"), bx+10, by+HEADER_H+110, theme.textSecondaryColor);
        } else if (state.isCollapsed) {
             String price = formatNumber(state.getSellPrice());
             fill(matrices, bx+4, by+HEADER_H+4, bx+bw-4, by+state.height-28, theme.inputBackground);
             float scale = 1.5f;
             matrices.push();
             matrices.translate(bx+10, by+HEADER_H+14, 0);
             matrices.scale(scale, scale, 1.0f);
             textRenderer.draw(matrices, new LiteralText(price), 0, 0, theme.accentColor);
             matrices.pop();
        } else {
             if (isTradeTab) {
                 textRenderer.draw(matrices, new LiteralText("Итог: " + formatNumber(state.getSellPrice())), bx+10, by+135, theme.accentColor);
                 priceField.render(matrices, mouseX, mouseY, delta);
                 qtyField.render(matrices, mouseX, mouseY, delta);
                 totalField.render(matrices, mouseX, mouseY, delta);
                 qtyTotalField.render(matrices, mouseX, mouseY, delta);
                 adjField.render(matrices, mouseX, mouseY, delta);
             } else {
                 int dY = by + HEADER_H + 30;
                 fill(matrices, bx+10, dY, bx+bw-10, dY+20, 0xFF000000);
                 String d = state.calcDisplay;
                 textRenderer.draw(matrices, new LiteralText(d), bx+bw-15-textRenderer.getWidth(d), dY+6, 0xFF00FF00);
             }
        }
        super.render(matrices, mouseX, mouseY, delta);
    }
    
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (selectedKeyBinding != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) { selectedKeyBinding = null; } 
            else {
                selectedKeyBinding.setBoundKey(InputUtil.fromKeyCode(keyCode, scanCode));
                client.options.write(); KeyBinding.updateKeysByCode(); selectedKeyBinding = null;
            }
            init(); return true;
        }
        if (!ModState.getInstance().isSettingsOpen && !ModState.getInstance().isCollapsed) {
             if (isTradeTab) {
                 if (passKey(priceField, keyCode, scanCode, modifiers)) return true;
                 if (passKey(qtyField, keyCode, scanCode, modifiers)) return true;
                 if (passKey(totalField, keyCode, scanCode, modifiers)) return true;
                 if (passKey(qtyTotalField, keyCode, scanCode, modifiers)) return true;
                 if (passKey(adjField, keyCode, scanCode, modifiers)) return true;
             } else {
                 handleCalcKey(keyCode, modifiers);
             }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
    
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (mouseY < ModState.getInstance().y + HEADER_H) {
             boolean btn = headerWidgets.stream().anyMatch(w -> w.isMouseOver(mouseX, mouseY));
             if (!btn) { isDragging=true; dragX=(int)mouseX-ModState.getInstance().x; dragY=(int)mouseY-ModState.getInstance().y; return true; }
        }
        if (isTradeTab && !ModState.getInstance().isSettingsOpen && !ModState.getInstance().isCollapsed) {
            if (checkFocus(priceField, mouseX, mouseY)) return true;
            if (checkFocus(qtyField, mouseX, mouseY)) return true;
            if (checkFocus(totalField, mouseX, mouseY)) return true;
            if (checkFocus(qtyTotalField, mouseX, mouseY)) return true;
            if (checkFocus(adjField, mouseX, mouseY)) return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
    
    @Override public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (isDragging) { ModState.getInstance().x = (int)mouseX - dragX; ModState.getInstance().y = (int)mouseY - dragY; init(); return true; }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }
    @Override public boolean mouseReleased(double x, double y, int b) { isDragging=false; ModState.getInstance().save(); return super.mouseReleased(x,y,b); }
    
    private boolean passKey(TextFieldWidget f, int k, int s, int m) { return f!=null && f.isVisible() && (f.keyPressed(k,s,m) || f.isActive()); }
    private boolean checkFocus(TextFieldWidget f, double x, double y) { if (f!=null && f.isVisible() && f.mouseClicked(x,y,0)) { unfocusAll(); f.setTextFieldFocused(true); return true; } return false; }
    private void unfocusAll() { if(priceField!=null) priceField.setTextFieldFocused(false); if(qtyField!=null) qtyField.setTextFieldFocused(false); if(totalField!=null) totalField.setTextFieldFocused(false); if(qtyTotalField!=null) qtyTotalField.setTextFieldFocused(false); if(adjField!=null) adjField.setTextFieldFocused(false); }
    private void setQtyFromHand(ModState s) { if(client.player!=null) { String c=String.valueOf(client.player.getMainHandStack().getCount()); if(s.mode==ModState.CalculationMode.PER_ITEM) { qtyField.setText(c); s.quantityPerItemInput=c; } else { qtyTotalField.setText(c); s.quantityTotalInput=c; } } }
    private void setQty(ModState s, String v) { if(s.mode==ModState.CalculationMode.PER_ITEM) { qtyField.setText(v); s.quantityPerItemInput=v; } else { qtyTotalField.setText(v); s.quantityTotalInput=v; } }
    private void handleCalc(ModState s, String k) { if("C".equals(k)) { s.calcDisplay="0"; s.calcOperand=0; s.calcOperator=null; s.calcResetOnNext=false; } else if("=".equals(k)) { if(s.calcOperator!=null) { double c=0; try{c=Double.parseDouble(s.calcDisplay);}catch(Exception e){} double r=0; switch(s.calcOperator){case"+":r=s.calcOperand+c;break;case"-":r=s.calcOperand-c;break;case"*":r=s.calcOperand*c;break;case"/":r=c!=0?s.calcOperand/c:0;break;} s.calcDisplay=(r%1==0)?String.format("%.0f",r):String.valueOf(r); s.calcOperator=null; s.calcResetOnNext=true; } } else if("+-*/".contains(k)) { try{s.calcOperand=Double.parseDouble(s.calcDisplay);}catch(Exception e){} s.calcOperator=k; s.calcResetOnNext=true; } else { if(s.calcDisplay.equals("0")||s.calcResetOnNext) { s.calcDisplay=k; s.calcResetOnNext=false; } else s.calcDisplay+=k; } }
    private void handleCalcKey(int k, int m) { String key = null; if (k >= GLFW.GLFW_KEY_0 && k <= GLFW.GLFW_KEY_9) key = String.valueOf(k - GLFW.GLFW_KEY_0); else if (k >= GLFW.GLFW_KEY_KP_0 && k <= GLFW.GLFW_KEY_KP_9) key = String.valueOf(k - GLFW.GLFW_KEY_KP_0); else if (k == GLFW.GLFW_KEY_KP_ADD) key = "+"; else if (k == GLFW.GLFW_KEY_KP_SUBTRACT) key = "-"; else if (k == GLFW.GLFW_KEY_KP_MULTIPLY) key = "*"; else if (k == GLFW.GLFW_KEY_KP_DIVIDE) key = "/"; else if (k == GLFW.GLFW_KEY_ENTER || k == GLFW.GLFW_KEY_KP_ENTER) key = "="; else if (k == GLFW.GLFW_KEY_BACKSPACE) key = "C"; if(key!=null) handleCalc(ModState.getInstance(), key); }
    private String formatNumber(long n) { return String.format("%,d", n); }
    @Override public void tick() { super.tick(); if(priceField!=null) priceField.tick(); if(qtyField!=null) qtyField.tick(); if(totalField!=null) totalField.tick(); if(qtyTotalField!=null) qtyTotalField.tick(); if(adjField!=null) adjField.tick(); }
    @Override public boolean charTyped(char c, int m) { if(isTradeTab && !ModState.getInstance().isSettingsOpen && !ModState.getInstance().isCollapsed) { if(passChar(priceField,c,m))return true; if(passChar(qtyField,c,m))return true; if(passChar(totalField,c,m))return true; if(passChar(qtyTotalField,c,m))return true; if(passChar(adjField,c,m))return true; } return super.charTyped(c,m); }
    private boolean passChar(TextFieldWidget f, char c, int m) { return f!=null && f.isVisible() && f.charTyped(c, m); }
}
