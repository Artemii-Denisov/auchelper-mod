package com.auchelper.core;

import com.auchelper.client.AucHelperClient;
import com.auchelper.client.MainTradingScreen;
import com.auchelper.client.ModState;
import com.auchelper.client.ToastManager;
import com.auchelper.config.ItemPreset;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AuctionTracker {

    public record LotPrice(double totalPrice, double unitPrice) {}

    public record LotEvaluation(ItemPreset preset, LotPrice lotPrice, boolean isGoodDeal, double diffPercent) {
        public double comparedPrice() {
            return preset.isTotalPrice ? lotPrice.totalPrice() : lotPrice.unitPrice();
        }
    }

    private enum ScanState {
        IDLE,
        DELAY_BEFORE_CMD,
        WAITING_FOR_SCREEN,
        SETTLING_SLOTS
    }

    private static final AuctionTracker INSTANCE = new AuctionTracker();

    // Matches numbers like "470 291", "10,937", "1.5m", "500k"
    private static final Pattern NUMBER_PATTERN = Pattern.compile("([0-9][0-9\\s\\u00A0.,]*[kKmMкКмМ]?)");

    private final Queue<ItemPreset> scanQueue = new ArrayDeque<>();
    private final Random random = new Random();

    private ScanState scanState = ScanState.IDLE;
    private ItemPreset currentTarget = null;
    private long stateTimestamp = 0;
    private long nextDelayMs = 0;
    private int totalRequested = 0;
    private int updatedCount = 0;
    private boolean reopenMenuAfterScan = true;

    private long lastPassiveScanMs = 0;

    public static AuctionTracker getInstance() {
        return INSTANCE;
    }

    public boolean isScanning() {
        return scanState != ScanState.IDLE;
    }

    public String getScanStatusText() {
        if (!isScanning()) return "";
        int done = totalRequested - scanQueue.size() - (currentTarget != null ? 1 : 0);
        String name = currentTarget != null ? currentTarget.displayName : "...";
        if (name.length() > 12) name = name.substring(0, 12) + "..";
        return "Скан " + Math.max(1, done + 1) + "/" + Math.max(1, totalRequested) + ": " + name;
    }

    public void refreshSingle(ItemPreset preset) {
        if (preset == null) return;
        stopScan(false);
        scanQueue.clear();
        scanQueue.add(preset);
        totalRequested = 1;
        updatedCount = 0;
        reopenMenuAfterScan = true;
        startNextFromQueue(0);
    }

    public void refreshAll(List<ItemPreset> presets) {
        if (presets == null || presets.isEmpty()) return;
        stopScan(false);
        scanQueue.clear();
        scanQueue.addAll(presets);
        totalRequested = presets.size();
        updatedCount = 0;
        reopenMenuAfterScan = true;
        startNextFromQueue(0);
    }

    public void stopScan(boolean notify) {
        scanQueue.clear();
        currentTarget = null;
        scanState = ScanState.IDLE;
        if (notify) {
            ToastManager.getInstance().show("AucHelper: Сканирование остановлено", 0xFF334155);
        }
    }

    private void startNextFromQueue(long delayMs) {
        currentTarget = scanQueue.poll();
        if (currentTarget == null) {
            finishScan();
            return;
        }
        scanState = ScanState.DELAY_BEFORE_CMD;
        stateTimestamp = System.currentTimeMillis();
        nextDelayMs = delayMs;
    }

    private void finishScan() {
        scanState = ScanState.IDLE;
        currentTarget = null;
        MinecraftClient client = MinecraftClient.getInstance();
        ModState.getInstance().save();

        if (totalRequested == 1) {
            ToastManager.getInstance().show(
                updatedCount > 0 ? "AucHelper: Цена обновлена" : "AucHelper: Лоты не найдены на /ah",
                updatedCount > 0 ? 0xFF166534 : 0xFF991B1B
            );
        } else {
            ToastManager.getInstance().show(
                "AucHelper: Обновлено " + updatedCount + " из " + totalRequested,
                0xFF1E3A8A
            );
        }

        if (reopenMenuAfterScan && client.player != null) {
            client.setScreen(new MainTradingScreen());
        }
    }

    public void onClientTick(MinecraftClient client) {
        if (client.player == null) {
            if (isScanning()) stopScan(false);
            return;
        }

        long now = System.currentTimeMillis();

        // 1. Active Refresh State Machine
        if (scanState != ScanState.IDLE) {
            switch (scanState) {
                case DELAY_BEFORE_CMD -> {
                    if (now - stateTimestamp >= nextDelayMs) {
                        if (client.currentScreen != null) {
                            client.setScreen(null);
                        }
                        String query = cleanSearchQuery(currentTarget.displayName);
                        AucHelperClient.sendCommand(client, "/ah search " + query);
                        scanState = ScanState.WAITING_FOR_SCREEN;
                        stateTimestamp = now;
                    }
                }
                case WAITING_FOR_SCREEN -> {
                    if (client.currentScreen instanceof HandledScreen<?> screen && isAuctionScreen(screen)) {
                        scanState = ScanState.SETTLING_SLOTS;
                        stateTimestamp = now;
                    } else if (now - stateTimestamp > 3500) {
                        // Timeout — move on to next item
                        startNextFromQueue(1400 + random.nextInt(500));
                    }
                }
                case SETTLING_SLOTS -> {
                    if (!(client.currentScreen instanceof HandledScreen<?> screen) || !isAuctionScreen(screen)) {
                        // Screen closed externally
                        startNextFromQueue(1400 + random.nextInt(500));
                        return;
                    }
                    // Wait ~450ms for all slot packets to arrive
                    if (now - stateTimestamp >= 450) {
                        boolean found = scanScreenForTarget(screen, currentTarget);
                        if (found) updatedCount++;

                        if (client.player != null) {
                            client.player.closeHandledScreen();
                        }

                        if (!scanQueue.isEmpty()) {
                            // Safe delay between /ah search commands (1.6 - 2.1s)
                            startNextFromQueue(1600 + random.nextInt(500));
                        } else {
                            finishScan();
                        }
                    }
                }
                default -> {}
            }
            return;
        }

        // 2. Passive scan whenever the user has an auction screen open
        if (client.currentScreen instanceof HandledScreen<?> screen && isAuctionScreen(screen)) {
            if (now - lastPassiveScanMs >= 400) {
                lastPassiveScanMs = now;
                passiveScanScreen(screen);
            }
        }
    }

    private String cleanSearchQuery(String name) {
        if (name == null) return "";
        return name.replaceAll("§.", "").trim();
    }

    private boolean scanScreenForTarget(HandledScreen<?> screen, ItemPreset target) {
        ScreenHandler handler = screen.getScreenHandler();
        int limit = getAuctionSlotLimit(handler);

        double minUnit = Double.MAX_VALUE;
        double minTotal = Double.MAX_VALUE;
        boolean found = false;

        for (int i = 0; i < limit; i++) {
            Slot slot = handler.slots.get(i);
            ItemStack stack = slot.getStack();
            if (stack.isEmpty()) continue;
            if (!target.matches(stack)) continue;

            LotPrice price = parseLotPrice(stack);
            if (price == null) continue;

            if (price.unitPrice() > 0 && price.unitPrice() < minUnit) {
                minUnit = price.unitPrice();
            }
            if (price.totalPrice() > 0 && price.totalPrice() < minTotal) {
                minTotal = price.totalPrice();
            }
            found = true;
        }

        if (found) {
            ModState state = ModState.getInstance();
            target.lastAuctionMinPerItem = minUnit < Double.MAX_VALUE ? minUnit : -1;
            target.lastAuctionMinTotal = minTotal < Double.MAX_VALUE ? minTotal : -1;
            target.lastAuctionUpdateTime = System.currentTimeMillis();

            if (state.autoApplyMinPrice) {
                double newPrice = target.getDisplayedAuctionMin();
                if (newPrice > 0) {
                    target.pricePerItem = newPrice;
                    target.priceInput = state.formatInput(newPrice);
                }
            }
            state.save();
        }
        return found;
    }

    private void passiveScanScreen(HandledScreen<?> screen) {
        ModState state = ModState.getInstance();
        if (state.itemDatabase.isEmpty()) return;

        ScreenHandler handler = screen.getScreenHandler();
        int limit = getAuctionSlotLimit(handler);

        Map<ItemPreset, double[]> pageMins = new HashMap<>();

        for (int i = 0; i < limit; i++) {
            Slot slot = handler.slots.get(i);
            ItemStack stack = slot.getStack();
            if (stack.isEmpty()) continue;

            ItemPreset preset = state.getMatchingPreset(stack);
            if (preset == null) continue;

            LotPrice price = parseLotPrice(stack);
            if (price == null) continue;

            double[] cur = pageMins.computeIfAbsent(preset, k -> new double[]{Double.MAX_VALUE, Double.MAX_VALUE});
            if (price.unitPrice() > 0 && price.unitPrice() < cur[0]) cur[0] = price.unitPrice();
            if (price.totalPrice() > 0 && price.totalPrice() < cur[1]) cur[1] = price.totalPrice();
        }

        if (pageMins.isEmpty()) return;

        long now = System.currentTimeMillis();
        boolean changed = false;

        for (Map.Entry<ItemPreset, double[]> entry : pageMins.entrySet()) {
            ItemPreset p = entry.getKey();
            double pageUnit = entry.getValue()[0] < Double.MAX_VALUE ? entry.getValue()[0] : -1;
            double pageTotal = entry.getValue()[1] < Double.MAX_VALUE ? entry.getValue()[1] : -1;

            boolean stale = (now - p.lastAuctionUpdateTime) > 30_000;
            if (stale || p.lastAuctionMinPerItem <= 0 || (pageUnit > 0 && pageUnit < p.lastAuctionMinPerItem)) {
                if (pageUnit > 0) p.lastAuctionMinPerItem = pageUnit;
                if (pageTotal > 0) p.lastAuctionMinTotal = pageTotal;
                p.lastAuctionUpdateTime = now;
                changed = true;
            }
        }

        if (changed) {
            state.save();
        }
    }

    public static boolean isAuctionScreen(HandledScreen<?> screen) {
        if (screen == null) return false;
        String title = screen.getTitle().getString().replaceAll("§.", "").toLowerCase(Locale.ROOT);
        return title.contains("аукцион")
                || title.contains("auction")
                || title.contains("поиск:")
                || title.contains("товары игрока")
                || title.contains("рынок");
    }

    public static int getAuctionSlotLimit(ScreenHandler handler) {
        if (handler == null || handler.slots == null) return 0;
        int totalSlots = handler.slots.size();
        // Player inventory is always the last 36 slots in container screens
        int containerSlots = Math.max(0, totalSlots - 36);
        // On HolyWorld 6-row auction chest (54 slots), row 6 (45..53) is navigation buttons
        if (containerSlots >= 54) return 45;
        return containerSlots;
    }

    public static LotPrice parseLotPrice(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        LoreComponent lore = stack.get(DataComponentTypes.LORE);
        if (lore == null || lore.lines().isEmpty()) return null;

        double totalPrice = -1;
        double unitPrice = -1;

        for (Text line : lore.lines()) {
            String clean = line.getString().replaceAll("§.", "").trim();
            if (clean.isEmpty()) continue;
            String lower = clean.toLowerCase(Locale.ROOT);

            // HolyWorld format: "| Цена за 1 ед.: 10 937¤"
            if (lower.contains("цена за 1") || lower.contains("за 1 ед") || lower.contains("за 1 шт")) {
                double val = extractPriceAfterColon(clean);
                if (val > 0) unitPrice = val;
            }
            // HolyWorld format: "| Цена: 470 291¤"
            else if (lower.contains("цена:") || lower.contains("стоимость:") || lower.contains("price:")) {
                double val = extractPriceAfterColon(clean);
                if (val > 0) totalPrice = val;
            }
        }

        if (totalPrice <= 0 && unitPrice <= 0) return null;

        int count = Math.max(1, stack.getCount());
        if (totalPrice > 0 && unitPrice <= 0) {
            unitPrice = totalPrice / count;
        } else if (unitPrice > 0 && totalPrice <= 0) {
            totalPrice = unitPrice * count;
        }

        return new LotPrice(totalPrice, unitPrice);
    }

    private static double extractPriceAfterColon(String line) {
        int colon = line.indexOf(':');
        String part = colon >= 0 ? line.substring(colon + 1) : line;
        // Strip currency symbols and leading/trailing punctuation
        part = part.replace("¤", "").replace("$", "").replace("₽", "").trim();
        Matcher m = NUMBER_PATTERN.matcher(part);
        if (m.find()) {
            String numStr = m.group(1).trim();
            return parsePriceString(numStr);
        }
        return -1;
    }

    private static double parsePriceString(String raw) {
        if (raw == null || raw.isEmpty()) return -1;
        String v = raw.toLowerCase(Locale.ROOT)
                .replaceAll("[\\s\\u00A0]+", "")
                .replace("к", "k")
                .replace("м", "m");

        // Handle thousands commas vs decimal point
        if (v.contains(",") && !v.contains(".")) {
            // e.g. "470,291" -> thousands separator if 3 digits after last comma
            int lastComma = v.lastIndexOf(',');
            if (v.length() - lastComma - 1 == 3) {
                v = v.replace(",", "");
            } else {
                v = v.replace(",", ".");
            }
        } else {
            v = v.replace(",", "");
        }

        double mul = 1;
        if (v.endsWith("kk")) { mul = 1_000_000; v = v.substring(0, v.length() - 2); }
        else if (v.endsWith("k")) { mul = 1_000; v = v.substring(0, v.length() - 1); }
        else if (v.endsWith("m")) { mul = 1_000_000; v = v.substring(0, v.length() - 1); }

        try {
            return Double.parseDouble(v) * mul;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    public static LotEvaluation evaluateLot(ItemStack stack) {
        ModState state = ModState.getInstance();
        if (state.itemDatabase.isEmpty()) return null;

        LotPrice lotPrice = parseLotPrice(stack);
        if (lotPrice == null) return null;

        ItemPreset preset = state.getMatchingPreset(stack);
        if (preset == null || preset.pricePerItem <= 0) return null;

        double actual = preset.isTotalPrice ? lotPrice.totalPrice() : lotPrice.unitPrice();
        double diffPercent = ((actual - preset.pricePerItem) / preset.pricePerItem) * 100.0;
        boolean isGoodDeal = actual <= preset.pricePerItem;

        return new LotEvaluation(preset, lotPrice, isGoodDeal, diffPercent);
    }

    public static String formatAge(long timestampMs) {
        if (timestampMs <= 0) return "";
        long sec = Math.max(0, (System.currentTimeMillis() - timestampMs) / 1000);
        if (sec < 60) return sec + "с";
        long min = sec / 60;
        if (min < 60) return min + "м";
        long hrs = min / 60;
        return hrs + "ч";
    }
}
