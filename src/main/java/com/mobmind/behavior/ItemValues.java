package com.mobmind.behavior;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.Map;

/**
 * Fork pt-BR: quanto vale um item, em esmeraldas, para o mob não ser enganado numa troca
 * (ou dar demais por ser "bonzinho").
 *
 * Ordem: (1) a lista de vendas do próprio mob, se ele vende ou compra o item; (2) uma tabela
 * com os itens que mais aparecem em conversa, baseada nos preços dos aldeões; (3) a raridade.
 * Não precisa ser exato: serve para barrar absurdos (16 esmeraldas por 1 terra).
 */
public final class ItemValues {
	private ItemValues() {}

	private static final Map<String, Double> TABLE = Map.ofEntries(
			Map.entry("emerald", 1.0), Map.entry("emerald_block", 9.0),
			Map.entry("diamond", 4.0), Map.entry("diamond_block", 36.0),
			Map.entry("netherite_ingot", 24.0), Map.entry("netherite_scrap", 6.0), Map.entry("ancient_debris", 6.0),
			Map.entry("gold_ingot", 0.4), Map.entry("gold_nugget", 0.05), Map.entry("gold_block", 3.6),
			Map.entry("iron_ingot", 0.25), Map.entry("iron_nugget", 0.03), Map.entry("iron_block", 2.25),
			Map.entry("copper_ingot", 0.05), Map.entry("copper_block", 0.45),
			Map.entry("coal", 0.07), Map.entry("charcoal", 0.07), Map.entry("redstone", 0.05),
			Map.entry("lapis_lazuli", 0.1), Map.entry("quartz", 0.08), Map.entry("amethyst_shard", 0.1),
			Map.entry("bread", 0.17), Map.entry("wheat", 0.05), Map.entry("carrot", 0.05), Map.entry("potato", 0.05),
			Map.entry("baked_potato", 0.08), Map.entry("beetroot", 0.07), Map.entry("apple", 0.2),
			Map.entry("golden_apple", 3.0), Map.entry("enchanted_golden_apple", 30.0), Map.entry("golden_carrot", 0.6),
			Map.entry("melon_slice", 0.03), Map.entry("pumpkin", 0.15), Map.entry("cake", 1.0), Map.entry("cookie", 0.06),
			Map.entry("cooked_beef", 0.2), Map.entry("cooked_porkchop", 0.2), Map.entry("cooked_chicken", 0.15),
			Map.entry("cooked_mutton", 0.15), Map.entry("cooked_cod", 0.15), Map.entry("cooked_salmon", 0.15),
			Map.entry("beef", 0.1), Map.entry("porkchop", 0.1), Map.entry("chicken", 0.07), Map.entry("mutton", 0.07),
			Map.entry("cod", 0.1), Map.entry("salmon", 0.1), Map.entry("egg", 0.03), Map.entry("milk_bucket", 0.3),
			Map.entry("sugar", 0.03), Map.entry("sugar_cane", 0.03), Map.entry("honey_bottle", 0.2),
			Map.entry("string", 0.05), Map.entry("feather", 0.03), Map.entry("leather", 0.1), Map.entry("paper", 0.04),
			Map.entry("book", 0.3), Map.entry("bone", 0.03), Map.entry("bone_meal", 0.01), Map.entry("gunpowder", 0.1),
			Map.entry("arrow", 0.06), Map.entry("flint", 0.04), Map.entry("stick", 0.005), Map.entry("glass", 0.05),
			Map.entry("ender_pearl", 0.25), Map.entry("blaze_rod", 0.5), Map.entry("slime_ball", 0.1),
			Map.entry("totem_of_undying", 12.0), Map.entry("name_tag", 2.0), Map.entry("saddle", 1.5),
			Map.entry("poppy", 0.02), Map.entry("dandelion", 0.02), Map.entry("white_wool", 0.06),
			Map.entry("dirt", 0.005), Map.entry("cobblestone", 0.005), Map.entry("stone", 0.01), Map.entry("sand", 0.005),
			Map.entry("gravel", 0.005), Map.entry("oak_log", 0.03), Map.entry("oak_planks", 0.008),
			Map.entry("torch", 0.02), Map.entry("bucket", 0.75), Map.entry("water_bucket", 0.75));

	/** Valor de UMA unidade do item, em esmeraldas (nunca zero). */
	public static double unitValue(Mob mob, Item item) {
		if (item == null || item == Items.AIR) return 0.001;
		if (item == Items.EMERALD) return 1.0;
		Double fromOffers = fromOffers(mob, item);
		if (fromOffers != null) return fromOffers;
		Double fromTable = TABLE.get(BuiltInRegistries.ITEM.getKey(item).getPath());
		if (fromTable != null) return fromTable;
		ItemStack stack = new ItemStack(item);
		double base = switch (stack.getRarity()) {
			case UNCOMMON -> 0.6;
			case RARE -> 2.0;
			case EPIC -> 8.0;
			default -> 0.05;
		};
		// ferramentas, armas e armaduras valem mais que blocos comuns
		if (stack.isDamageableItem()) base = Math.max(base, 1.0);
		return base;
	}

	/** Preço segundo as vendas/compras do próprio mob (só ofertas com esmeralda de um lado). */
	private static Double fromOffers(Mob mob, Item item) {
		if (!(mob instanceof Merchant merchant)) return null;
		try {
			for (MerchantOffer o : merchant.getOffers()) {
				ItemStack result = o.getResult();
				ItemStack cost = o.getCostA();
				if (result.is(item) && cost.is(Items.EMERALD) && o.getCostB().isEmpty() && result.getCount() > 0) {
					return (double) cost.getCount() / result.getCount();     // ele vende: N esmeraldas por M itens
				}
				if (cost.is(item) && result.is(Items.EMERALD) && cost.getCount() > 0) {
					return (double) result.getCount() / cost.getCount();     // ele compra: M itens por N esmeraldas
				}
			}
		} catch (Exception ignored) {
		}
		return null;
	}

	public static double value(Mob mob, Item item, int count) {
		return unitValue(mob, item) * Math.max(0, count);
	}
}
