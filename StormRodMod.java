package com.example.stormrod;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class StormRodMod implements ModInitializer {
    public static final String KEY = "stormrod_strikes";
    private static final double RANGE = 128.0;

    @Override
    public void onInitialize() {
        // Reeling in = right-click while your bobber is already out.
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer sp)) {
                return InteractionResult.PASS;
            }
            ItemStack stack = player.getItemInHand(hand);
            if (!isStormRod(stack) || player.fishing == null) {
                return InteractionResult.PASS; // casting, or not our rod
            }

            HitResult hit = player.pick(RANGE, 1.0F, false);
            if (hit.getType() == HitResult.Type.MISS) {
                sp.displayClientMessage(Component.literal("No target in range."), true);
                return InteractionResult.PASS;
            }

            Vec3 target = hit.getLocation();
            int count = getStrikes(stack);
            for (int i = 0; i < count; i++) {
                LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(serverLevel, EntitySpawnReason.TRIGGERED);
                if (bolt != null) {
                    bolt.snapTo(target);
                    bolt.setCause(sp);
                    serverLevel.addFreshEntity(bolt);
                }
            }
            return InteractionResult.PASS; // let vanilla reel the line in
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(Commands.literal("stormrod")
                .then(Commands.literal("give")
                    .executes(ctx -> give(ctx, 1))
                    .then(Commands.argument("strikes", IntegerArgumentType.integer(1, 100))
                        .executes(ctx -> give(ctx, IntegerArgumentType.getInteger(ctx, "strikes")))))
                .then(Commands.literal("strikes")
                    .then(Commands.argument("amount", IntegerArgumentType.integer(1, 100))
                        .executes(ctx -> setHeld(ctx, IntegerArgumentType.getInteger(ctx, "amount"))))))
        );
    }

    private static int give(CommandContext<CommandSourceStack> ctx, int strikes) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ItemStack rod = new ItemStack(Items.FISHING_ROD);
        applyStrikes(rod, strikes);
        if (!player.getInventory().add(rod)) {
            player.drop(rod, false);
        }
        ctx.getSource().sendSuccess(() -> Component.literal("Gave a Storm Rod (" + strikes + " strikes)."), false);
        return 1;
    }

    private static int setHeld(CommandContext<CommandSourceStack> ctx, int strikes) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ItemStack stack = player.getMainHandItem();
        if (!isStormRod(stack)) {
            ctx.getSource().sendFailure(Component.literal("Hold a Storm Rod in your main hand first."));
            return 0;
        }
        applyStrikes(stack, strikes);
        ctx.getSource().sendSuccess(() -> Component.literal("Storm Rod now strikes " + strikes + " time(s)."), false);
        return 1;
    }

    private static void applyStrikes(ItemStack stack, int strikes) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(KEY, strikes));
        stack.set(DataComponents.CUSTOM_NAME,
            Component.literal("Storm Rod (x" + strikes + ")").withStyle(ChatFormatting.AQUA));
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
    }

    private static boolean isStormRod(ItemStack stack) {
        if (!stack.is(Items.FISHING_ROD)) return false;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.contains(KEY);
    }

    private static int getStrikes(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        int n = data == null ? 1 : data.copyTag().getIntOr(KEY, 1);
        return Math.max(1, Math.min(100, n));
    }
}
