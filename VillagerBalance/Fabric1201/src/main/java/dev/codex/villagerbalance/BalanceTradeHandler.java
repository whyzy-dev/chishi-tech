package dev.codex.villagerbalance;

import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.entity.passive.MerchantEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.screen.MerchantScreenHandler;
import net.minecraft.screen.Property;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.stat.Stats;
import net.minecraft.text.Text;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.TradeOfferList;

import java.util.List;
import java.util.function.IntSupplier;

public final class BalanceTradeHandler extends MerchantScreenHandler {
    static final int DIAMONDS_PER_EMERALD = 300;
    private static final int SOLD_OUT = 0;
    private static final int IN_STOCK = 1;
    private static final int PAYABLE = 2;

    private record Entry(ItemStack first, int firstCount, ItemStack second, int secondCount, ItemStack result,
                         int merchantExperience, int currencySlot, int diamondCost) {
        private Entry(PacketByteBuf buf) {
            this(buf.readItemStack(), buf.readVarInt(), buf.readItemStack(), buf.readVarInt(), buf.readItemStack(),
                    buf.readVarInt(), buf.readByte(), buf.readVarInt());
        }

        private void write(PacketByteBuf buf) {
            buf.writeItemStack(first);
            buf.writeVarInt(firstCount);
            buf.writeItemStack(second);
            buf.writeVarInt(secondCount);
            buf.writeItemStack(result);
            buf.writeVarInt(merchantExperience);
            buf.writeByte(currencySlot);
            buf.writeVarInt(diamondCost);
        }
    }

    // These offers exist only in the client display. Their stacks never occupy a slot or cross the network.
    private static final class DisplayOffer extends TradeOffer {
        private final Property availability;
        private final int currencySlot;
        private final int diamondCost;

        private DisplayOffer(Entry entry, Property availability) {
            super(entry.first().copyWithCount(entry.firstCount()), entry.second().copyWithCount(entry.secondCount()),
                    entry.result(), 1, entry.merchantExperience(), 0.0F);
            this.availability = availability;
            this.currencySlot = entry.currencySlot();
            this.diamondCost = entry.diamondCost();
        }

        @Override
        public ItemStack getAdjustedFirstBuyItem() {
            return getOriginalFirstBuyItem();
        }

        @Override
        public boolean isDisabled() {
            return availability.get() == SOLD_OUT;
        }

        private boolean canTake() {
            return availability.get() == PAYABLE;
        }
    }

    private record Deal(TradeOffer offer, ItemStack first, ItemStack second, ItemStack result) {
        private static Deal from(TradeOffer offer) {
            ItemStack sell = offer.copySellItem();
            ItemStack result = sell.isOf(Items.EMERALD) ? new ItemStack(Items.GREEN_DYE, sell.getCount()) : sell;
            EmeraldPurge.cleanStack(result);
            return new Deal(offer, offer.getAdjustedFirstBuyItem().copy(), offer.getSecondBuyItem().copy(), result);
        }

        private boolean canList() {
            return !result.isEmpty() && allowedInput(first) && allowedInput(second);
        }

        private static boolean allowedInput(ItemStack item) {
            return item.isOf(Items.EMERALD) || !EmeraldPurge.isForbidden(item);
        }

        private Entry entry() {
            return new Entry(icon(first), amount(first), icon(second), amount(second), result.copy(),
                    offer.getMerchantExperience(), currencySlot(), TradePayment.diamondCost(first, second));
        }

        private int currencySlot() {
            if (first.isOf(Items.EMERALD)) {
                return INPUT_1_ID;
            }
            return second.isOf(Items.EMERALD) ? INPUT_2_ID : -1;
        }

        private static ItemStack icon(ItemStack item) {
            return item.isOf(Items.EMERALD) ? new ItemStack(Items.DIAMOND) : item.copy();
        }

        private static int amount(ItemStack item) {
            return item.getCount() * (item.isOf(Items.EMERALD) ? DIAMONDS_PER_EMERALD : 1);
        }
    }

    private final MerchantEntity merchant;
    private final PlayerEntity player;
    private final List<Deal> deals;
    private final TradeOfferList displayOffers = new TradeOfferList();
    private final int offerCount;
    private final Property depositedDiamonds = addProperty(Property.create());
    private final Property depositedBlocks = addProperty(Property.create());
    private final Property experience;
    private int selectedTrade;

    public BalanceTradeHandler(int syncId, PlayerInventory inventory, PacketByteBuf buf) {
        this(syncId, inventory, null, List.of(), buf.readList(Entry::new), buf.readVarInt(), buf.readBoolean());
    }

    private BalanceTradeHandler(int syncId, PlayerInventory inventory, MerchantEntity merchant,
                                List<Deal> deals, List<Entry> entries, int level, boolean leveled) {
        super(syncId, inventory);
        this.merchant = merchant;
        this.player = inventory.player;
        this.deals = deals;
        this.offerCount = entries.size();
        setLevelProgress(level);
        setLeveled(leveled);
        boolean client = merchant == null;
        this.experience = addProperty(client ? Property.create() : readOnly(merchant::getExperience));
        for (int i = 0; i < deals.size(); i++) {
            int index = i;
            Deal deal = deals.get(index);
            addProperty(readOnly(() -> offerAvailability(index, deal)));
        }
        if (client) {
            for (Entry entry : entries) {
                Property available = addProperty(Property.create());
                displayOffers.add(new DisplayOffer(entry, available));
            }
        }
    }

    private static Property readOnly(IntSupplier supplier) {
        return new Property() {
            @Override public int get() { return supplier.getAsInt(); }
            @Override public void set(int value) { }
        };
    }

    private int offerAvailability(int index, Deal deal) {
        if (deal.offer().isDisabled()) {
            return SOLD_OUT;
        }
        return index == selectedTrade && merchant.getOffers().contains(deal.offer())
                && reservePayment(deal) != null ? PAYABLE : IN_STOCK;
    }

    private TradePayment.Payment reservePayment(Deal deal) {
        return TradePayment.reserve(deal.first(), deal.second(), getSlot(INPUT_1_ID).getStack(),
                getSlot(INPUT_2_ID).getStack(), count(depositedDiamonds), count(depositedBlocks));
    }

    @Override
    public ScreenHandlerType<?> getType() {
        return ModMain.TRADE_SCREEN;
    }

    @Override
    public TradeOfferList getRecipes() {
        return displayOffers;
    }

    @Override
    public void setOffers(TradeOfferList offers) {
        // Never let an unconverted vanilla offer populate these trade slots.
    }

    TradeOffer selectedOffer() {
        return displayOffers.isEmpty() ? null : displayOffers.get(selectedTrade);
    }

    ItemStack availableOutput() {
        if (depositedValue() == 0 && getSlot(INPUT_1_ID).getStack().isEmpty() && getSlot(INPUT_2_ID).getStack().isEmpty()) {
            return ItemStack.EMPTY;
        }
        return selectedOffer() instanceof DisplayOffer offer && offer.canTake() ? offer.getSellItem() : ItemStack.EMPTY;
    }

    @Override
    public int getExperience() {
        return experience.get();
    }

    @Override
    public int getMerchantRewardedExperience() {
        return availableOutput().isEmpty() ? 0 : selectedOffer().getMerchantExperience();
    }

    private int currencySlot() {
        if (merchant != null) {
            return deals.get(selectedTrade).currencySlot();
        }
        return selectedOffer() instanceof DisplayOffer offer ? offer.currencySlot : -1;
    }

    private int diamondCost() {
        if (merchant != null) {
            Deal deal = deals.get(selectedTrade);
            return TradePayment.diamondCost(deal.first(), deal.second());
        }
        return selectedOffer() instanceof DisplayOffer offer ? offer.diamondCost : 0;
    }

    ItemStack depositedCurrency(int slot) {
        if (slot != currencySlot() || depositedValue() == 0) {
            return ItemStack.EMPTY;
        }
        if (count(depositedDiamonds) == 0) {
            return new ItemStack(Items.DIAMOND_BLOCK, count(depositedBlocks));
        }
        return new ItemStack(Items.DIAMOND, depositedValue());
    }

    private static int count(Property deposited) {
        // Screen properties use a signed short on the wire. A double-currency offer can cost up to 38,400 diamonds.
        return deposited.get() & 0xffff;
    }

    private int depositedValue() {
        return count(depositedDiamonds) + count(depositedBlocks) * TradePayment.DIAMONDS_PER_BLOCK;
    }

    public static void open(MerchantEntity merchant, PlayerEntity player, Text title, int level) {
        if (!(player instanceof ServerPlayerEntity serverPlayer) || !EmeraldPurge.isActive(serverPlayer.getServerWorld())) {
            merchant.sendOffers(player, title, level);
            return;
        }
        List<Deal> deals = merchant.getOffers().stream().map(Deal::from).filter(Deal::canList).toList();
        List<Entry> entries = deals.stream().map(Deal::entry).toList();
        boolean leveled = merchant.isLeveledMerchant();
        if (deals.isEmpty() || player.openHandledScreen(new ExtendedScreenHandlerFactory() {
            @Override
            public void writeScreenOpeningData(ServerPlayerEntity player, PacketByteBuf buf) {
                buf.writeCollection(entries, (buffer, entry) -> entry.write(buffer));
                buf.writeVarInt(level);
                buf.writeBoolean(leveled);
            }

            @Override
            public Text getDisplayName() {
                return title;
            }

            @Override
            public ScreenHandler createMenu(int syncId, PlayerInventory inventory, PlayerEntity player) {
                return new BalanceTradeHandler(syncId, inventory, merchant, deals, entries, level, leveled);
            }
        }).isEmpty()) {
            merchant.setCustomer(null);
        }
    }

    @Override
    public void switchTo(int index) {
        if (index >= 0 && index < offerCount) {
            if (index != selectedTrade) {
                for (int id = INPUT_1_ID; id <= INPUT_2_ID; id++) {
                    Slot slot = getSlot(id);
                    ItemStack stack = slot.getStack();
                    slot.setStack(ItemStack.EMPTY);
                    refundStack(player, stack);
                }
                refundDeposits(player);
            }
            selectedTrade = index;
        }
    }

    @Override
    public void onSlotClick(int slot, int button, SlotActionType action, PlayerEntity player) {
        if (slot == OUTPUT_ID) {
            if ((action == SlotActionType.PICKUP || action == SlotActionType.QUICK_MOVE) && getCursorStack().isEmpty()) {
                trade(player);
            }
            return;
        }
        if (slot >= INPUT_1_ID && slot <= INPUT_2_ID && slot == currencySlot()
                && clickCurrency(getSlot(slot), button, action, player)) {
            return;
        }
        super.onSlotClick(slot, button, action, player);
    }

    @Override
    public boolean canInsertIntoSlot(Slot slot) {
        return acceptsNativeItems(slot) && super.canInsertIntoSlot(slot);
    }

    @Override
    public boolean canInsertIntoSlot(ItemStack stack, Slot slot) {
        return acceptsNativeItems(slot) && super.canInsertIntoSlot(stack, slot);
    }

    private boolean acceptsNativeItems(Slot slot) {
        return slot.id != OUTPUT_ID && (slot.id != currencySlot() || depositedValue() == 0);
    }

    private boolean clickCurrency(Slot slot, int button, SlotActionType action, PlayerEntity player) {
        ItemStack cursor = getCursorStack();
        if (action == SlotActionType.PICKUP && (button == 0 || button == 1)) {
            if (isPlainCurrency(cursor) && (slot.getStack().isEmpty() || isPlainCurrency(slot.getStack()))) {
                depositCurrency(slot, cursor, button == 1 ? 1 : cursor.getCount());
                return true;
            }
            if (cursor.isEmpty() && depositedValue() > 0) {
                boolean blocks = count(depositedBlocks) > 0;
                Property source = blocks ? depositedBlocks : depositedDiamonds;
                Item item = blocks ? Items.DIAMOND_BLOCK : Items.DIAMOND;
                int amount = Math.min(count(source), button == 1 ? 1 : item.getMaxCount());
                source.set(count(source) - amount);
                setCursorStack(new ItemStack(item, amount));
                return true;
            }
        } else if (action == SlotActionType.QUICK_MOVE && depositedValue() > 0) {
            refundDeposits(player);
            return true;
        }
        return depositedValue() > 0;
    }

    private void depositCurrency(Slot slot, ItemStack cursor, int requested) {
        boolean blocks = cursor.isOf(Items.DIAMOND_BLOCK);
        int unitValue = blocks ? TradePayment.DIAMONDS_PER_BLOCK : 1;
        ItemStack slotted = slot.getStack();
        int remaining = Math.max(0, diamondCost() - depositedValue() - TradePayment.diamondValue(slotted));
        int amount = Math.min(requested, (remaining + unitValue - 1) / unitValue);
        if (amount == 0) {
            return;
        }
        if (!slotted.isEmpty()) {
            addDeposit(slotted.isOf(Items.DIAMOND_BLOCK), slotted.getCount());
            slot.setStack(ItemStack.EMPTY);
        }
        addDeposit(blocks, amount);
        cursor.decrement(amount);
        if (cursor.isEmpty()) {
            setCursorStack(ItemStack.EMPTY);
        }
    }

    private static boolean isPlainCurrency(ItemStack stack) {
        return !stack.hasNbt() && TradePayment.diamondValue(stack) > 0;
    }

    private void addDeposit(boolean blocks, int amount) {
        Property deposit = blocks ? depositedBlocks : depositedDiamonds;
        deposit.set(count(deposit) + amount);
    }

    private void refundDeposits(PlayerEntity player) {
        int diamonds = count(depositedDiamonds);
        int blocks = count(depositedBlocks);
        depositedDiamonds.set(0);
        depositedBlocks.set(0);
        if (merchant != null) {
            refundCurrency(player, Items.DIAMOND, diamonds);
            refundCurrency(player, Items.DIAMOND_BLOCK, blocks);
        }
    }

    private void refundCurrency(PlayerEntity player, Item item, int count) {
        for (int remaining = count; remaining > 0; remaining -= item.getMaxCount()) {
            refundStack(player, new ItemStack(item, Math.min(remaining, item.getMaxCount())));
        }
    }

    private void refundStack(PlayerEntity player, ItemStack stack) {
        if (merchant == null || stack.isEmpty()) {
            return;
        }
        if (!player.isAlive() || player instanceof ServerPlayerEntity serverPlayer && serverPlayer.isDisconnected()) {
            player.dropItem(stack, false);
        } else {
            player.getInventory().offerOrDrop(stack);
        }
    }

    private void trade(PlayerEntity player) {
        if (merchant == null || !canUse(player)) {
            return;
        }
        Deal deal = deals.get(selectedTrade);
        if (!merchant.getOffers().contains(deal.offer()) || deal.offer().isDisabled()) {
            return;
        }
        TradePayment.Payment payment = reservePayment(deal);
        if (payment == null) {
            return;
        }

        Slot first = getSlot(INPUT_1_ID);
        Slot second = getSlot(INPUT_2_ID);
        first.setStack(first.getStack().copyWithCount(payment.firstRemaining()));
        second.setStack(second.getStack().copyWithCount(payment.secondRemaining()));
        depositedDiamonds.set(payment.diamondsRemaining());
        depositedBlocks.set(payment.blocksRemaining());
        if (payment.change() > 0) {
            player.getInventory().offerOrDrop(new ItemStack(Items.DIAMOND, payment.change()));
        }
        player.getInventory().offerOrDrop(deal.result().copy());
        merchant.trade(deal.offer());
        merchant.playSound(merchant.getYesSound(), 1.0F, 1.0F);
        player.incrementStat(Stats.TRADED_WITH_VILLAGER);
    }

    @Override
    public boolean canUse(PlayerEntity player) {
        return merchant == null || (merchant.getCustomer() == player && merchant.isAlive()
                && player.getWorld() == merchant.getWorld() && player.squaredDistanceTo(merchant) <= 16.0);
    }

    @Override
    public void onClosed(PlayerEntity player) {
        super.onClosed(player);
        refundDeposits(player);
        if (merchant != null && merchant.getCustomer() == player) {
            merchant.setCustomer(null);
        }
    }
}
