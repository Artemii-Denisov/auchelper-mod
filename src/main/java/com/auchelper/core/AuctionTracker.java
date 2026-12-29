package com.auchelper.core;

import com.auchelper.client.AucHelperClient;
import com.auchelper.client.MainTradingScreen;
import com.auchelper.client.ModState;
import com.auchelper.client.ToastManager;
import com.auchelper.config.ItemPreset;
import com.auchelper.util.TextHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.sound.SoundEvents;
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
    private long firstNonEmptySlotTime = 0;
    private long nextDelayMs = 0;
    private int totalRequested = 0;
    private int updatedCount = 0;
    private boolean reopenMenuAfterScan = true;
    private boolean forceApplyPrice = false;
    private ItemPreset lastQuickAddPreset = null;

    private long lastPassiveScanMs = 0;
    private String lastDingPageSignature = "";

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
        forceApplyPrice = false;
        lastQuickAddPreset = null;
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
        forceApplyPrice = false;
        lastQuickAddPreset = null;
        startNextFromQueue(0);
    }

    public void addFromMiddleClick(HandledScreen<?> screen, Slot slot) {
        if (screen == null || slot == null || !slot.hasStack()) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;

        ItemStack stack = slot.getStack();
        ModState state = ModState.getInstance();

        boolean onAuction = isAuctionScreen(screen)
                && slot.id >= 0
                && slot.id < getAuctionSlotLimit(screen.getScreenHandler());
        LotPrice lotPrice = onAuction ? parseLotPrice(stack) : null;

        ItemPreset existing = findAuctionPreset(state, stack);

        // Case 1: Clicked an auction lot that already has a price in its lore
        if (onAuction && lotPrice != null) {
            double unit = Math.round(lotPrice.unitPrice());
            double total = Math.round(lotPrice.totalPrice());
            ItemPreset target;
            if (existing != null) {
                target = existing;
            } else {
                target = new ItemPreset(stack, unit, false);
                state.itemDatabase.add(target);
            }
            double rawApplied = target.isTotalPrice ? total : unit;
            double applied = Math.max(1, Math.round(rawApplied) - 1);
            target.pricePerItem = applied;
            target.priceInput = state.formatInput(applied);
            target.lastAuctionMinPerItem = unit;
            target.lastAuctionMinTotal = total;
            target.lastAuctionUpdateTime = System.currentTimeMillis();
            state.save();

            String suffix = target.isTotalPrice ? "¤ (общ)" : "¤/шт";
            String formatted = state.formatCurrency(Math.round(applied));
            ToastManager.getInstance().show("Добавлено: " + target.displayName + " (" + formatted + suffix + ")", 0xFF166534);
            client.player.sendMessage(TextHelper.literal("§a[AucHelper] В базе с /ah: §f" + target.displayName + " §6(" + formatted + suffix + ")"), false);
            return;
        }

        // Case 2: Clicked an item in inventory/chest -> add to DB and look up price on /ah
        ItemPreset target;
        if (existing != null) {
            target = existing;
        } else {
            target = new ItemPreset(stack, 0, false);
            state.itemDatabase.add(target);
        }
        state.save();

        ToastManager.getInstance().show("Ищу цену на /ah: " + target.displayName + "...", 0xFF1E3A8A);
        client.player.closeHandledScreen();

        stopScan(false);
        scanQueue.clear();
        scanQueue.add(target);
        totalRequested = 1;
        updatedCount = 0;
        reopenMenuAfterScan = false;
        forceApplyPrice = true;
        lastQuickAddPreset = target;
        startNextFromQueue(150);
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
        ModState state = ModState.getInstance();
        state.save();

        if (forceApplyPrice && lastQuickAddPreset != null) {
            ItemPreset p = lastQuickAddPreset;
            if (updatedCount > 0 && p.pricePerItem > 0) {
                String suffix = p.isTotalPrice ? "¤ (общ)" : "¤/шт";
                String formatted = state.formatCurrency(Math.round(p.pricePerItem));
                ToastManager.getInstance().show("В базе: " + p.displayName + " (" + formatted + suffix + ")", 0xFF166534);
                if (client.player != null) {
                    client.player.sendMessage(TextHelper.literal("§a[AucHelper] Добавлено в базу: §f" + p.displayName + " §6(" + formatted + suffix + ")"), false);
                }
            } else {
                ToastManager.getInstance().show("В базе: " + p.displayName + " (на /ah не найдено)", 0xFF991B1B);
                if (client.player != null) {
                    client.player.sendMessage(TextHelper.literal("§e[AucHelper] Добавлено в базу: §f" + p.displayName + " §7(лоты на /ah не найдены)"), false);
                }
            }
            forceApplyPrice = false;
            lastQuickAddPreset = null;
            return;
        }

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
                        firstNonEmptySlotTime = 0;
                    } else if (now - stateTimestamp > 4000) {
                        System.out.println("[AucHelper][Scan] Timeout waiting for /ah screen for '" + currentTarget.displayName + "'");
                        startNextFromQueue(1600 + random.nextInt(500));
                    }
                }
                case SETTLING_SLOTS -> {
                    if (!(client.currentScreen instanceof HandledScreen<?> screen) || !isAuctionScreen(screen)) {
                        System.out.println("[AucHelper][Scan] Screen closed early for '" + currentTarget.displayName + "'");
                        startNextFromQueue(1600 + random.nextInt(500));
                        return;
                    }

                    boolean hasItems = hasAnyAuctionLot(screen);
                    if (hasItems && firstNonEmptySlotTime == 0) {
                        firstNonEmptySlotTime = now;
                    }

                    // Once items arrive, wait 300ms for remaining slot packets; if still empty, wait up to 1600ms
                    boolean ready = (firstNonEmptySlotTime > 0 && now - firstNonEmptySlotTime >= 300)
                            || (now - stateTimestamp >= 1600);

                    if (ready) {
                        boolean found = scanScreenForTarget(screen, currentTarget);
                        if (found) updatedCount++;

                        if (client.player != null) {
                            client.player.closeHandledScreen();
                        }

                        if (!scanQueue.isEmpty()) {
                            // Safe delay between /ah search commands (1.8 - 2.3s)
                            startNextFromQueue(1800 + random.nextInt(500));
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
                passiveScanScreen(client, screen);
            }
        } else {
            lastDingPageSignature = "";
        }
    }

    private String cleanSearchQuery(String name) {
        if (name == null) return "";
        return name.replaceAll("§.", "").trim();
    }

    private boolean hasAnyAuctionLot(HandledScreen<?> screen) {
        ScreenHandler handler = screen.getScreenHandler();
        int limit = getAuctionSlotLimit(handler);
        for (int i = 0; i < limit; i++) {
            if (!handler.slots.get(i).getStack().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private boolean scanScreenForTarget(HandledScreen<?> screen, ItemPreset target) {
        ScreenHandler handler = screen.getScreenHandler();
        int limit = getAuctionSlotLimit(handler);

        double minUnit = Double.MAX_VALUE;
        double minTotal = Double.MAX_VALUE;
        int nonEmpty = 0;
        int matched = 0;
        int priced = 0;
        String firstSample = null;

        for (int i = 0; i < limit; i++) {
            Slot slot = handler.slots.get(i);
            ItemStack stack = slot.getStack();
            if (stack.isEmpty()) continue;
            nonEmpty++;
            if (firstSample == null) {
                firstSample = stack.getItem().toString() + " (" + stack.getName().getString() + ")";
            }
            if (!target.matchesAuctionLot(stack)) continue;
            matched++;

            LotPrice price = parseLotPrice(stack);
            if (price == null) continue;
            priced++;

            if (price.unitPrice() > 0 && price.unitPrice() < minUnit) {
                minUnit = price.unitPrice();
            }
            if (price.totalPrice() > 0 && price.totalPrice() < minTotal) {
                minTotal = price.totalPrice();
            }
        }

        boolean found = priced > 0;
        System.out.println("[AucHelper][Scan] Target='" + target.displayName + "' (" + target.itemId
                + ") | limit=" + limit + " nonEmpty=" + nonEmpty + " matched=" + matched + " priced=" + priced
                + " | minUnit=" + (minUnit < Double.MAX_VALUE ? minUnit : -1)
                + (found ? "" : " | firstSlot=" + firstSample));

        if (found) {
            ModState state = ModState.getInstance();
            target.lastAuctionMinPerItem = minUnit < Double.MAX_VALUE ? minUnit : -1;
            target.lastAuctionMinTotal = minTotal < Double.MAX_VALUE ? minTotal : -1;
            target.lastAuctionUpdateTime = System.currentTimeMillis();

            if (state.autoApplyMinPrice || forceApplyPrice) {
                double newPrice = target.getDisplayedAuctionMin();
                if (newPrice > 0) {
                    double applied = forceApplyPrice ? Math.max(1, Math.round(newPrice) - 1) : newPrice;
                    target.pricePerItem = applied;
                    target.priceInput = state.formatInput(applied);
                }
            }
            state.save();
        }
        return found;
    }

    private void passiveScanScreen(MinecraftClient client, HandledScreen<?> screen) {
        ModState state = ModState.getInstance();
        if (state.itemDatabase.isEmpty()) return;

        ScreenHandler handler = screen.getScreenHandler();
        int limit = getAuctionSlotLimit(handler);

        Map<ItemPreset, double[]> pageMins = new HashMap<>();
        int profitableCount = 0;
        String firstProfitKey = "";

        for (int i = 0; i < limit; i++) {
            Slot slot = handler.slots.get(i);
            ItemStack stack = slot.getStack();
            if (stack.isEmpty()) continue;

            ItemPreset preset = findAuctionPreset(state, stack);
            if (preset == null) continue;

            LotPrice price = parseLotPrice(stack);
            if (price == null) continue;

            double actual = preset.isTotalPrice ? price.totalPrice() : price.unitPrice();
            if (preset.pricePerItem > 0 && actual < preset.pricePerItem) {
                profitableCount++;
                if (firstProfitKey.isEmpty()) {
                    firstProfitKey = i + ":" + Math.round(actual);
                }
            }

            double[] cur = pageMins.computeIfAbsent(preset, k -> new double[]{Double.MAX_VALUE, Double.MAX_VALUE});
            if (price.unitPrice() > 0 && price.unitPrice() < cur[0]) cur[0] = price.unitPrice();
            if (price.totalPrice() > 0 && price.totalPrice() < cur[1]) cur[1] = price.totalPrice();
        }

        if (profitableCount > 0 && state.auctionSoundEnabled && !state.pvpMode && client.player != null) {
            String sig = screen.getTitle().getString() + "|" + profitableCount + "|" + firstProfitKey;
            if (!sig.equals(lastDingPageSignature)) {
                lastDingPageSignature = sig;
                client.player.playSound(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.35f);
            }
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

        ItemPreset preset = findAuctionPreset(state, stack);
        if (preset == null || preset.pricePerItem <= 0) return null;

        double actual = preset.isTotalPrice ? lotPrice.totalPrice() : lotPrice.unitPrice();
        double diffPercent = ((actual - preset.pricePerItem) / preset.pricePerItem) * 100.0;
        boolean isGoodDeal = actual < preset.pricePerItem;

        return new LotEvaluation(preset, lotPrice, isGoodDeal, diffPercent);
    }

    private static ItemPreset findAuctionPreset(ModState state, ItemStack stack) {
        for (ItemPreset p : state.itemDatabase) {
            if (p.matchesAuctionLot(stack)) return p;
        }
        return null;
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
