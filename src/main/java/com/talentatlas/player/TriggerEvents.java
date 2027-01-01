package com.talentatlas.player;

import com.talentatlas.TalentAtlas;
import com.talentatlas.data.TalentTrigger;
import com.talentatlas.network.ModNetwork;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerXpEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/** Forge-bus listeners that translate gameplay into page point rules and trigger prerequisites. */
@Mod.EventBusSubscriber(modid = TalentAtlas.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TriggerEvents {
    /** Missing damage-type ids are logged once instead of on every hit. */
    private static boolean warnedDamageType = false;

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
        // A player dying counts for that player only; the killer (if any) gets entity_kill below.
        if (event.getEntity() instanceof ServerPlayer dead) {
            TalentTriggers.fire(dead, TalentTrigger.PLAYER_DEATH, TalentTrigger.ANY, 1);
        }
        Entity killer = event.getSource().getEntity();
        if (!(killer instanceof ServerPlayer)) killer = event.getSource().getDirectEntity();
        if (!(killer instanceof ServerPlayer player)) return;
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(event.getEntity().getType());
        if (key != null) TalentTriggers.fire(player, TalentTrigger.ENTITY_KILL, key.toString(), 1);
    }

    @SubscribeEvent
    public static void onItemPickup(PlayerEvent.ItemPickupEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ItemStack stack = event.getStack();
        if (stack == null || stack.isEmpty()) return;
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (key != null) TalentTriggers.fire(player, TalentTrigger.ITEM_PICKUP, key.toString(), 1);
    }

    @SubscribeEvent
    public static void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ItemStack stack = event.getCrafting();
        if (stack == null || stack.isEmpty()) return;
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (key != null) TalentTriggers.fire(player, TalentTrigger.ITEM_CRAFTED, key.toString(), 1);
    }

    @SubscribeEvent
    public static void onItemSmelted(PlayerEvent.ItemSmeltedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ItemStack stack = event.getSmelting();
        if (stack == null || stack.isEmpty()) return;
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (key != null) TalentTriggers.fire(player, TalentTrigger.ITEM_SMELTED, key.toString(), 1);
    }

    @SubscribeEvent
    public static void onBlockInteract(PlayerInteractEvent.RightClickBlock event) {
        if (event.isCanceled() || event.getLevel().isClientSide) return;
        // The event fires once per hand; only the main hand counts, so one interaction is one match.
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ResourceLocation key = ForgeRegistries.BLOCKS.getKey(
                event.getLevel().getBlockState(event.getPos()).getBlock());
        if (key != null) TalentTriggers.fire(player, TalentTrigger.BLOCK_INTERACT, key.toString(), 1);
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.isCanceled() || event.getLevel().isClientSide) return;
        // EntityInteractSpecific is a separate event; counting only the main hand of this one
        // keeps each interaction to a single match.
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(event.getTarget().getType());
        if (key != null) TalentTriggers.fire(player, TalentTrigger.ENTITY_INTERACT, key.toString(), 1);
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (event.getTo() == null) return;
        TalentTriggers.fire(player, TalentTrigger.DIMENSION_ENTER, event.getTo().location().toString(), 1);
    }

    @SubscribeEvent
    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ItemStack to = event.getTo();
        if (to == null || to.isEmpty()) return;
        ItemStack from = event.getFrom();
        // Ignore clearing a slot and same-item refreshes (e.g. durability updates).
        if (from != null && !from.isEmpty() && ItemStack.isSameItem(from, to)) return;
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(to.getItem());
        if (key != null) TalentTriggers.fire(player, TalentTrigger.ITEM_EQUIP, key.toString(), 1);
    }

    /** Player attacks (hits) an entity; one event per attack, so each hit counts once. */
    @SubscribeEvent
    public static void onAttackEntity(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Entity target = event.getTarget();
        if (target == null) return;
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(target.getType());
        if (key != null) TalentTriggers.fire(player, TalentTrigger.ENTITY_HIT, key.toString(), 1);
    }

    /** Server player took damage; count once per hurt event regardless of the damage amount. */
    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        if (event.isCanceled() || event.getAmount() <= 0) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ResourceLocation key = null;
        try {
            // DamageType lives in the dynamic registry in 1.20.1; typeHolder().unwrapKey()
            // resolves its id (e.g. minecraft:lava) without relying on the message id.
            key = event.getSource().typeHolder().unwrapKey().map(ResourceKey::location).orElse(null);
        } catch (Throwable t) {
            if (!warnedDamageType) {
                warnedDamageType = true;
                TalentAtlas.LOGGER.warn("[天赋星图] Unable to read the damage type id; damage_taken is skipped: {}",
                        t.toString());
            }
        }
        if (key == null) {
            if (!warnedDamageType) {
                warnedDamageType = true;
                TalentAtlas.LOGGER.warn("[天赋星图] Damage source has no registered damage type id; damage_taken is skipped");
            }
            return;
        }
        TalentTriggers.fire(player, TalentTrigger.DAMAGE_TAKEN, key.toString(), 1);
    }

    /**
     * Level-up notification. Forge fires this before {@code experienceLevel} is updated, so the
     * refresh is queued on the server thread and observes the final level. A periodic tick check
     * below also covers levels set directly by other mods.
     */
    @SubscribeEvent
    public static void onXpLevelChange(PlayerXpEvent.LevelChange event) {
        if (event.getLevels() <= 0) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.server == null) return;
        player.server.execute(() -> {
            if (player.hasDisconnected()) return;
            if (TalentTriggers.updatePlayerLevel(player)) ModNetwork.sendSync(player);
        });
    }

    /**
     * Low-frequency server player tick: refreshes the player_level threshold and watches the
     * current biome. The biome lookup only runs when the dataset configures biome_visit.
     */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        if (player.tickCount % 20 != 0) return;

        if (TalentTriggers.updatePlayerLevel(player)) ModNetwork.sendSync(player);

        if (!TalentTriggers.isConfigured(TalentTrigger.BIOME_VISIT)) return;
        Holder<Biome> biome = player.serverLevel().getBiome(player.blockPosition());
        ResourceLocation biomeId = biome.unwrapKey().map(ResourceKey::location).orElse(null);
        if (biomeId == null) return;
        String current = biomeId.toString();
        PlayerTalentData pd = TalentService.data(player);
        if (current.equals(pd.lastBiome)) return;
        pd.lastBiome = current;
        WorldTalentData.get(player.server).setDirty();
        // First sighting (empty lastBiome) counts as entering the current biome; later changes
        // count only when the biome actually differs, so staying put never repeats.
        TalentTriggers.fire(player, TalentTrigger.BIOME_VISIT, current, 1);
    }
}
