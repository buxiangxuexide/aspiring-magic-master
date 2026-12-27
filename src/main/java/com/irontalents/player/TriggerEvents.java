package com.irontalents.player;

import com.irontalents.IronTalents;
import com.irontalents.data.TalentTrigger;
import io.redspace.ironsspellbooks.api.events.SpellOnCastEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerXpEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/** Forge-bus listeners that translate gameplay into page point rules and trigger prerequisites. */
@Mod.EventBusSubscriber(modid = IronTalents.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TriggerEvents {
    private TriggerEvents() {
    }

    @SubscribeEvent
    public static void onAdvancement(AdvancementEvent.AdvancementEarnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (event.getAdvancement() == null || event.getAdvancement().getId() == null) return;
        TalentTriggers.fire(player, TalentTrigger.ADVANCEMENT, event.getAdvancement().getId().toString(), 1);
    }

    @SubscribeEvent
    public static void onXpChange(PlayerXpEvent.XpChange event) {
        if (event.getAmount() <= 0) return;
        if (event.getEntity() instanceof ServerPlayer player) {
            TalentTriggers.fire(player, TalentTrigger.XP_GAIN, TalentTrigger.ANY, event.getAmount());
        }
    }

    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ResourceLocation key = ForgeRegistries.BLOCKS.getKey(event.getPlacedBlock().getBlock());
        if (key != null) TalentTriggers.fire(player, TalentTrigger.BLOCK_PLACE, key.toString(), 1);
    }

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled()) return;
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        ResourceLocation key = ForgeRegistries.BLOCKS.getKey(event.getState().getBlock());
        if (key != null) TalentTriggers.fire(player, TalentTrigger.BLOCK_BREAK, key.toString(), 1);
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.isCanceled() || event.getLevel().isClientSide) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ItemStack stack = event.getItemStack();
        if (stack == null || stack.isEmpty()) return;
        // Items with a use duration are counted once, on their Finish event instead.
        if (stack.getUseDuration() > 0) return;
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (key != null) TalentTriggers.fire(player, TalentTrigger.ITEM_USE, key.toString(), 1);
    }

    @SubscribeEvent
    public static void onUseItemFinish(LivingEntityUseItemEvent.Finish event) {
        if (event.isCanceled()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ItemStack stack = event.getItem();
        if (stack == null || stack.isEmpty()) return;
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (key != null) TalentTriggers.fire(player, TalentTrigger.ITEM_USE, key.toString(), 1);
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.isCanceled()) return;
        Entity killer = event.getSource().getEntity();
        if (!(killer instanceof ServerPlayer)) killer = event.getSource().getDirectEntity();
        if (!(killer instanceof ServerPlayer player)) return;
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(event.getEntity().getType());
        if (key != null) TalentTriggers.fire(player, TalentTrigger.ENTITY_KILL, key.toString(), 1);
    }

    @SubscribeEvent
    public static void onSpellCast(SpellOnCastEvent event) {
        if (event.isCanceled()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        String spellId = event.getSpellId();
        if (spellId == null || spellId.isBlank()) return;
        TalentTriggers.fire(player, TalentTrigger.SPELL_CAST, spellId, 1);
    }
}
