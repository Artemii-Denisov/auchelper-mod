package com.auchelper.client;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.LiteralText;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class OverlayScreen extends Screen {

    // Calculation Tab Widgets
    private TextFieldWidget pricePerItemField;
    private TextFieldWidget quantityPerItemField;
    private List<ButtonWidget> calculationWidgets = new ArrayList<>();

    // Calculator Tab Widgets
    private List<ButtonWidget> calculatorWidgets = new ArrayList<>();
    
    // Tab Control
    private ButtonWidget tabCalculation;
    private ButtonWidget tabCalculator;
    private boolean isCalculationTab = true;

    private boolean isDragging = false;
    private int dragOffsetX = 0;
    private int dragOffsetY = 0;

    public OverlayScreen() {
        super(new LiteralText("AucHelper Pro"));
    }

    @Override
    protected void init() {
        // Clear previous widgets to prevent duplication on resize/re-init
        this.buttons.clear();
        this.children.clear();
        this.calculationWidgets.clear();
        this.calculatorWidgets.clear();
        
        ModState state = ModState.getInstance();
        int x = state.x;
        int y = state.y;
        int width = state.width;
        int padding = 10;
        
        // --- Tabs ---
        tabCalculation = new ButtonWidget(x + padding, y + 30, (width - 2 * padding) / 2 - 2, 20, new LiteralText("Calc"), button -> switchTab(true));
        tabCalculator = new ButtonWidget(x + padding + (width - 2 * padding) / 2 + 2, y + 30, (width - 2 * padding) / 2 - 2, 20, new LiteralText("Calculator"), button -> switchTab(false));
        
        addButton(tabCalculation);
        addButton(tabCalculator);

        // --- Tab: Calculation Content ---
        // Price Input
        pricePerItemField = new TextFieldWidget(textRenderer, x + padding, y + 60, width - 2 * padding, 20, new LiteralText("Price"));
        pricePerItemField.setMaxLength(32);
        pricePerItemField.setText(state.pricePerItemInput);
        pricePerItemField.setChangedListener(s -> { state.pricePerItemInput = s; });
        addChild(pricePerItemField); // Makes it focusable
        
        // Quantity Input
        quantityPerItemField = new TextFieldWidget(textRenderer, x + padding, y + 90, (width - 2 * padding) / 2, 20, new LiteralText("Qty"));
        quantityPerItemField.setMaxLength(32);
        quantityPerItemField.setText(state.quantityPerItemInput);
        quantityPerItemField.setChangedListener(s -> { state.quantityPerItemInput = s; });
        addChild(quantityPerItemField);
        
        // Qty Shortcuts
        ButtonWidget btn64 = new ButtonWidget(x + padding + (width - 2 * padding) / 2 + 5, y + 90, 30, 20, new LiteralText("64"), button -> {
            quantityPerItemField.setText("64");
            state.quantityPerItemInput = "64";
        });
        addButton(btn64);
        calculationWidgets.add(btn64);

        // Sell Button
        ButtonWidget sellBtn = new ButtonWidget(x + padding, y + 150, width - 2 * padding, 20, new LiteralText("SELL"), button -> {
             long price = state.getResultPrice();
             if (client.player != null && price > 0) {
                 client.player.sendChatMessage("/ah sell " + price);
                 client.openScreen(null); // Close screen
             }
        });
        addButton(sellBtn);
        calculationWidgets.add(sellBtn);


        // --- Tab: Calculator Content ---
        int calcY = y + 60;
        int btnSize = (width - 2 * padding) / 4 - 2;
        String[] calcKeys = {
            "7", "8", "9", "/",
            "4", "5", "6", "*",
            "1", "2", "3", "-",
            "C", "0", "=", "+"
        };

        for (int i = 0; i < calcKeys.length; i++) {
            String key = calcKeys[i];
            int r = i / 4;
            int c = i % 4;
            ButtonWidget btn = new ButtonWidget(x + padding + c * (btnSize + 2), calcY + r * (btnSize + 2), btnSize, btnSize, new LiteralText(key), button -> handleCalcInput(key));
            addButton(btn);
            calculatorWidgets.add(btn);
        }

        switchTab(isCalculationTab);
    }
    
    // IMPORTANT: Required for TextFields to update cursor and handle input correctly
    @Override
    public void tick() {
        super.tick();
        if (pricePerItemField != null) pricePerItemField.tick();
        if (quantityPerItemField != null) quantityPerItemField.tick();
    }

    private void switchTab(boolean isCalc) {
        this.isCalculationTab = isCalc;
        
        // Toggle visibility for text fields
        if (pricePerItemField != null) {
            pricePerItemField.setVisible(isCalc);
            pricePerItemField.setEditable(isCalc);
            // If hidden, remove focus to avoid typing in hidden field
            if (!isCalc) pricePerItemField.setTextFieldFocused(false);
        }
        if (quantityPerItemField != null) {
            quantityPerItemField.setVisible(isCalc);
            quantityPerItemField.setEditable(isCalc);
            if (!isCalc) quantityPerItemField.setTextFieldFocused(false);
        }
        
        // Toggle visibility for buttons
        for (ButtonWidget w : calculationWidgets) w.visible = isCalc;
        for (ButtonWidget w : calculatorWidgets) w.visible = !isCalc;
    }

    private void handleCalcInput(String key) {
        ModState state = ModState.getInstance();
        
        if ("C".equals(key)) {
            state.calcDisplay = "0";
            state.calcOperand = 0;
            state.calcOperator = null;
            state.calcResetOnNext = false;
            return;
        }
        
        if ("+".equals(key) || "-".equals(key) || "*".equals(key) || "/".equals(key)) {
            try {
                state.calcOperand = Double.parseDouble(state.calcDisplay);
            } catch (Exception e) {}
            state.calcOperator = key;
            state.calcResetOnNext = true;
            return;
        }
        
        if ("=".equals(key)) {
            if (state.calcOperator != null) {
                double current = 0;
                try { current = Double.parseDouble(state.calcDisplay); } catch(Exception e){}
                
                double result = 0;
                switch (state.calcOperator) {
                    case "+": result = state.calcOperand + current; break;
                    case "-": result = state.calcOperand - current; break;
                    case "*": result = state.calcOperand * current; break;
                    case "/": result = current != 0 ? state.calcOperand / current : 0; break;
                }
                
                // Format nicely (remove .0 if integer)
                if (result % 1 == 0) {
                    state.calcDisplay = String.format("%.0f", result);
                } else {
                    state.calcDisplay = String.valueOf(result);
                }
                state.calcOperator = null;
                state.calcResetOnNext = true;
            }
            return;
        }

        // Numbers
        if (state.calcDisplay.equals("0") || state.calcResetOnNext) {
            state.calcDisplay = key;
            state.calcResetOnNext = false;
        } else {
            state.calcDisplay += key;
        }
    }

    @Override
    public void render(MatrixStack matrices, int mouseX, int mouseY, float delta) {
        // Draw standard background (dimmed world)
        // this.renderBackground(matrices); // Optional: if you want the game world to be dark behind
        
        ModState state = ModState.getInstance();
        
        // Window Background
        fill(matrices, state.x, state.y, state.x + state.width, state.y + state.height, 0xEE1E293B);
        
        // Header
        fill(matrices, state.x, state.y, state.x + state.width, state.y + 25, 0xFF0F172A);
        textRenderer.draw(matrices, new LiteralText("AucHelper Pro"), state.x + 10, state.y + 8, 0xFFFFFF);
        
        if (isCalculationTab) {
            textRenderer.drawWithShadow(matrices, new LiteralText("Total: " + formatNumber(state.getResultPrice())), state.x + 10, state.y + 120, 0x4ADE80);
            
            // Render Text Fields manually
            pricePerItemField.render(matrices, mouseX, mouseY, delta);
            quantityPerItemField.render(matrices, mouseX, mouseY, delta);
        } else {
            // Calc Display Background
            fill(matrices, state.x + 10, state.y + 60 - 25, state.x + state.width - 10, state.y + 60 - 5, 0xFF000000);
            // Calc Display Text (Right aligned)
            String disp = state.calcDisplay;
            int textWidth = textRenderer.getWidth(disp);
            int displayRightEdge = state.x + state.width - 15;
            textRenderer.draw(matrices, new LiteralText(disp), displayRightEdge - textWidth, state.y + 60 - 20, 0xFFFFFF);
        }

        // Render buttons
        super.render(matrices, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        ModState state = ModState.getInstance();
        // Drag check (Header area)
        if (mouseX >= state.x && mouseX <= state.x + state.width && mouseY >= state.y && mouseY <= state.y + 25) {
            isDragging = true;
            dragOffsetX = (int)mouseX - state.x;
            dragOffsetY = (int)mouseY - state.y;
            return true;
        }
        
        // Handle clicking inside text fields (to focus them)
        if (isCalculationTab) {
            if (pricePerItemField.mouseClicked(mouseX, mouseY, button)) {
                quantityPerItemField.setTextFieldFocused(false);
                return true;
            }
            if (quantityPerItemField.mouseClicked(mouseX, mouseY, button)) {
                pricePerItemField.setTextFieldFocused(false);
                return true;
            }
        }
        
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        isDragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (isDragging) {
            ModState state = ModState.getInstance();
            state.x = (int)mouseX - dragOffsetX;
            state.y = (int)mouseY - dragOffsetY;
            
            // Re-init to update button positions relative to window
            this.init(); 
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }
    
    // Pass key presses to text fields
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (isCalculationTab) {
            if (pricePerItemField.keyPressed(keyCode, scanCode, modifiers) || pricePerItemField.isActive()) {
                return true;
            }
            if (quantityPerItemField.keyPressed(keyCode, scanCode, modifiers) || quantityPerItemField.isActive()) {
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (isCalculationTab) {
            if (pricePerItemField.charTyped(chr, modifiers)) return true;
            if (quantityPerItemField.charTyped(chr, modifiers)) return true;
        }
        return super.charTyped(chr, modifiers);
    }

    private String formatNumber(long number) {
        return String.format("%,d", number);
    }
}