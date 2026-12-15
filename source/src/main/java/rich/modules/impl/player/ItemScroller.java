package rich.modules.impl.player;

import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import net.minecraft.item.Item;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import rich.events.api.EventHandler;
import rich.events.impl.ClickSlotEvent;
import rich.events.impl.HandledScreenEvent;
import rich.modules.module.ModuleStructure;
import rich.modules.module.category.ModuleCategory;
import rich.modules.module.setting.implement.SliderSettings;
import rich.util.inventory.InventoryUtils;
import rich.util.string.PlayerInteractionHelper;
import rich.util.timer.StopWatch;

import java.util.stream.Stream;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ItemScroller extends ModuleStructure {
    StopWatch stopWatch = new StopWatch();

    SliderSettings scrollerSetting = new SliderSettings("Задержка прокрутки предметов", "Выберите задержку прокрутки предметов")
            .setValue(50).range(0, 200);

    public ItemScroller() {
        super("ItemScroller", "Item Scroller", ModuleCategory.PLAYER);
        settings(scrollerSetting);
    }

    @EventHandler
    public void onHandledScreen(HandledScreenEvent e) {
        if (mc.player == null) return;

        Slot hoverSlot = e.getSlotHover();
        SlotActionType actionType = getActionType();

        if (isHeld(mc.options.sneakKey)
                && !isHeld(mc.options.sprintKey)
                && hoverSlot != null
                && hoverSlot.hasStack()
                && actionType != null
                && stopWatch.every(scrollerSetting.getValue())) {

            InventoryUtils.click(
                    hoverSlot.id,
                    actionType.equals(SlotActionType.THROW) ? 1 : 0,
                    actionType
            );
        }
    }

    private boolean isHeld(KeyBinding binding) {
        InputUtil.Key key = InputUtil.fromTranslationKey(binding.getBoundKeyTranslationKey());
        if (key.getCategory() == InputUtil.Type.SCANCODE) return binding.isPressed();
        return PlayerInteractionHelper.isKey(key.getCategory(), key.getCode());
    }

    private SlotActionType getActionType() {
        return isHeld(mc.options.dropKey)
                ? SlotActionType.THROW
                : isHeld(mc.options.attackKey)
                ? SlotActionType.QUICK_MOVE
                : null;
    }

    @EventHandler
    public void onClickSlot(ClickSlotEvent e) {
        if (mc.player == null) return;

        int slotId = e.getSlotId();
        if (slotId < 0 || slotId >= mc.player.currentScreenHandler.slots.size()) return;

        Slot slot = mc.player.currentScreenHandler.getSlot(slotId);
        Item item = slot.getStack().getItem();

        if (slot.hasStack()
                && (e.getActionType() == SlotActionType.QUICK_MOVE || e.getActionType() == SlotActionType.THROW)
                && isHeld(mc.options.sneakKey)
                && isHeld(mc.options.sprintKey)
                && stopWatch.every(50)) {

            processSlotClick(slot, item, e);
        }
    }

    private void processSlotClick(Slot slot, Item item, ClickSlotEvent e) {
        getSlots()
                .filter(s -> s != slot && s.hasStack() && s.getStack().getItem().equals(item) && s.inventory.equals(slot.inventory))
                .map(s -> s.id).toList()
                .forEach(id -> InventoryUtils.click(id, e.getActionType() == SlotActionType.THROW ? 1 : 0, e.getActionType()));
    }

    private Stream<Slot> getSlots() {
        return mc.player.currentScreenHandler.slots.stream();
    }
}