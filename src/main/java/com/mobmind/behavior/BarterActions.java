package com.mobmind.behavior;

import com.mobmind.MobMindMod;
import com.mobmind.ai.MobAiService;
import com.mobmind.persona.Personality;
import com.mobmind.state.MobMindState;
import com.mobmind.util.ItemCatalog;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.InventoryCarrier;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 以物易物行为：与村民/生物约定物品交换，玩家扔物品到生物脚边，生物捡起后回赠物品。
 * 砍价(bargain)：村民交易界面价格修改。
 *
 * 关键设计：
 * - 玩家必须把物品扔给生物，生物实际捡起（进入手持/背包）才算支付完成
 * - 地面上的物品不算支付，不会被直接消耗（避免物品凭空消失）
 * - 只有当生物手持+背包中有足够约定物品时，才执行交易
 * - 交易从生物手持/背包扣除玩家支付的物品，然后给玩家回赠物品
 */
public class BarterActions {

	private BarterActions() {}

	/** 把砍价结果写回村民/流浪商人商品：同商品只能砍一次；砍太狠会被拒绝 */
	public static void applyBargain(net.minecraft.world.item.trading.Merchant merchant, ServerPlayer player,
								   Personality persona, String itemName, boolean agree) {
		if (merchant.getOffers().isEmpty()) return;
		if (!agree) return;
		String itemLower = itemName.toLowerCase();
		net.minecraft.world.entity.Entity entity = (net.minecraft.world.entity.Entity) merchant;
		// o item vem como id ("bread") ou nome; o nome da oferta está no idioma do jogo, então compara pelo item
		Item target = com.mobmind.ai.TradeService.resolve(itemName);

		MerchantOffers offers = merchant.getOffers();
		for (int i = 0; i < offers.size(); i++) {
			MerchantOffer offer = offers.get(i);
			String rName = offer.getResult().getHoverName().getString().toLowerCase();
			if (target != null ? !offer.getResult().is(target) : !rName.contains(itemLower)) continue;

			int origCostA = offer.getBaseCostA().getCount();
			int curCostA = offer.getCostA().getCount();
			if (curCostA < origCostA) {
				entity.level().playSound(null, entity.blockPosition(),
						SoundEvents.VILLAGER_NO, entity.getSoundSource(), 1.0F, 1.0F);
				return;
			}

			boolean cruelOrEvil = persona.temper > 70 || "邪恶".equals(persona.alignment)
					|| "暴躁".equals(persona.alignment) || "狡诈".equals(persona.alignment);
			double successRate = cruelOrEvil ? 0.35 : 0.7;
			int friendship = MobMindState.friendship((net.minecraft.world.entity.Mob) entity, player.getUUID());
			if (friendship > 50) successRate += 0.2;
			if (friendship < 0) successRate -= 0.2;
			if (player.getRandom().nextDouble() > Math.max(0.1, successRate)) {
				entity.level().playSound(null, entity.blockPosition(),
						SoundEvents.VILLAGER_NO, entity.getSoundSource(), 1.0F, 1.0F);
				return;
			}

			int newCostA = Math.max(1, curCostA - Math.max(1, curCostA / 5));
			ItemStack newCostStack = offer.getCostA().copy();
			newCostStack.setCount(newCostA);
			offer.addToSpecialPriceDiff(newCostA - curCostA);
			offer.setSpecialPriceDiff(newCostA - origCostA);

			entity.level().playSound(null, entity.blockPosition(),
					SoundEvents.VILLAGER_YES, entity.getSoundSource(), 1.0F, 1.0F);

			MobMindMod.LOGGER.info("[MobMind] Bargain success: {} item original {}→new {}",
					entity.getType().getDescription().getString(), origCostA, newCostA);
			return;
		}
	}

	// ---------- 以物易物（trocas combinadas） ----------
	//
	// Fork pt-BR: o pagamento é conferido pelo livro de entregas (Deliveries), não pelo que o mob
	// tem na mão/inventário. Assim: (1) há um caminho só para completar uma troca (antes eram três
	// cópias); (2) cada jogador tem a sua troca; (3) item entregue antes de a troca ser combinada
	// conta como pagamento; (4) item que o mob já tinha não conta.

	/** Chave do item no livro de entregas: id, mais o tipo de poção quando houver. */
	public static String ledgerKey(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return null;
		String key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		PotionContents pc = stack.get(DataComponents.POTION_CONTENTS);
		if (pc != null && pc.potion().isPresent()) {
			key += "#" + net.minecraft.core.registries.BuiltInRegistries.POTION.getKey(pc.potion().get().value());
		}
		return key;
	}

	public static String ledgerKey(MobMindState.BarterDeal.ItemRequirement req) {
		String key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(req.item()).toString();
		if (req.potion() != null) {
			key += "#" + net.minecraft.core.registries.BuiltInRegistries.POTION.getKey(req.potion().value());
		}
		return key;
	}

	/**
	 * O mob pegou do chão um item jogado por um jogador (pegada normal do jogo).
	 * @param picked quantos itens ele realmente pegou
	 */
	public static void onMobPickedUp(Mob mob, ItemEntity itemEntity, ItemStack pickedStack, int picked) {
		try {
			if (picked <= 0 || pickedStack == null || pickedStack.isEmpty()) return;
			if (!(itemEntity.getOwner() instanceof ServerPlayer player)) return;
			com.mobmind.state.Deliveries.received(mob.getUUID(), player.getUUID(), ledgerKey(pickedStack),
					pickedStack.getHoverName().getString(), picked);
			tryComplete(mob, player);
		} catch (Exception ex) {
			MobMindMod.LOGGER.warn("[MobMind] onMobPickedUp exception", ex);
		}
	}

	/** 在pickUpItem HEAD时检测欺骗行为（此时物品还在ItemEntity中未被捡起） */
	public static void checkCheatOnPickup(Mob mob, ItemEntity itemEntity) {
		try {
			if (!(itemEntity.getOwner() instanceof ServerPlayer player)) return;
			UUID entityId = mob.getUUID();
			UUID playerId = player.getUUID();
			MobMindState.BarterDeal deal = MobMindState.getBarterDeal(entityId, playerId);
			if (deal == null) return;

			ServerLevel level = (ServerLevel) mob.level();
			long now = level.getLevelData().getGameTime();
			if (now > deal.expireGameTime()) {
				MobMindState.clearBarterDeal(entityId, playerId);
				return;
			}
			if (player.distanceTo(mob) > 24) return;

			ItemStack picked = itemEntity.getItem();
			if (picked.isEmpty()) return;

			CheatCheck cheat = detectCheat(picked, deal.gives());
			// Fork pt-BR: item diferente do combinado não é golpe (o jogador pode estar só dando um
			// presente); golpe é a poção errada no lugar da combinada
			if (cheat.isCheat && MobMindState.isPlayerPortuguese(playerId) && !isPotionMismatch(picked, deal.gives())) {
				return;
			}
			if (cheat.isCheat) {
				MobMindMod.LOGGER.info("[MobMind] Player cheated! Agreed: {} actually threw: {}", describe(deal.gives()), cheat.actualDesc());
				MobAiService.onPlayerCheatedBarter(mob, player, describe(deal.gives()), cheat.actualDesc());
			}
		} catch (Exception ex) {
			MobMindMod.LOGGER.warn("[MobMind] checkCheatOnPickup exception", ex);
		}
	}

	private static boolean isPotionMismatch(ItemStack given, List<MobMindState.BarterDeal.ItemRequirement> expected) {
		for (MobMindState.BarterDeal.ItemRequirement req : expected) {
			if (given.is(req.item()) && req.potion() != null) return true;
		}
		return false;
	}

	/** 有活跃交易约定时，主动帮生物接收匹配的掉落物（模拟捡起），并检查交易是否完成。
	 *  解决女巫等没有原版拾取AI的生物无法捡起交易物品的问题。 */
	public static boolean tryAcceptBarterItem(Mob mob, ServerPlayer player, ItemStack stack, ItemEntity ie) {
		try {
			UUID entityId = mob.getUUID();
			UUID playerId = player.getUUID();
			MobMindState.BarterDeal deal = MobMindState.getBarterDeal(entityId, playerId);
			if (deal == null || !mob.isAlive()) return false;

			long gameTime = mob.level().getLevelData().getGameTime();
			if (gameTime > deal.expireGameTime() || player.distanceTo(mob) > 24) {
				MobMindState.clearBarterDeal(entityId, playerId);
				return false;
			}

			// 检查掉落物是否匹配 gives 中的任意一项
			boolean matches = false;
			for (MobMindState.BarterDeal.ItemRequirement req : deal.gives()) {
				boolean needPotionCheck = req.potion() != null
						&& (req.item() == Items.POTION || req.item() == Items.SPLASH_POTION || req.item() == Items.LINGERING_POTION);
				if (matchesRequirement(stack, req, needPotionCheck)) {
					matches = true;
					break;
				}
			}
			if (!matches) return false;

			// 将物品放入生物手持栏（模拟捡起）；mãos cheias: guarda no inventário ou só registra
			ItemStack mainHand = mob.getItemInHand(InteractionHand.MAIN_HAND);
			if (mainHand.isEmpty()) {
				mob.setItemInHand(InteractionHand.MAIN_HAND, stack.copy());
			} else if (mainHand.is(stack.getItem()) && mainHand.getCount() + stack.getCount() <= mainHand.getMaxStackSize()) {
				mainHand.grow(stack.getCount());
			} else if (mob instanceof InventoryCarrier carrier) {
				carrier.getInventory().addItem(stack.copy());
			}

			String name = stack.getHoverName().getString();
			int count = stack.getCount();
			String key = ledgerKey(stack);
			mob.setPersistenceRequired();
			ie.discard();
			com.mobmind.state.Deliveries.received(entityId, playerId, key, name, count);
			MobMindMod.LOGGER.info("[MobMind] Barter item auto-accepted: {} received {}×{}",
				mob.getType().getDescription().getString(), name, count);

			tryComplete(mob, player);
			return true;
		} catch (Exception ex) {
			MobMindMod.LOGGER.warn("[MobMind] tryAcceptBarterItem exception", ex);
			return false;
		}
	}

	/**
	 * Único caminho para completar uma troca: se o jogador já entregou (agora ou antes) tudo o que
	 * foi combinado, usa esse crédito, entrega a parte do mob e encerra a troca.
	 * @return true se a troca foi concluída agora
	 */
	public static boolean tryComplete(Mob mob, ServerPlayer player) {
		UUID entityId = mob.getUUID();
		UUID playerId = player.getUUID();
		MobMindState.BarterDeal deal = MobMindState.getBarterDeal(entityId, playerId);
		if (deal == null || !mob.isAlive()) return false;
		long gameTime = mob.level().getLevelData().getGameTime();
		if (gameTime > deal.expireGameTime()) {
			MobMindState.clearBarterDeal(entityId, playerId);
			return false;
		}
		if (player.distanceTo(mob) > 24) return false;

		Map<String, Integer> need = new java.util.LinkedHashMap<>();
		for (MobMindState.BarterDeal.ItemRequirement req : deal.gives()) {
			need.merge(ledgerKey(req), req.count(), Integer::sum);
		}
		if (!com.mobmind.state.Deliveries.takeCredit(entityId, playerId, need)) return false;

		// pago: tira os itens do mob (o que ele tiver; o pagamento já foi conferido pelo livro)
		consumeFromMob(mob, deal.gives());
		MobMindState.clearBarterDeal(entityId, playerId);
		MobMindState.clearGiftPromise(entityId);
		MobMindState.clearOrder(mob);
		MobMindState.adjustFriendship(mob, playerId, 20);
		VillageReputation.spread(mob, playerId, 10, "fez uma troca honesta com");
		MobMindState.calm(mob, playerId, gameTime + 12000);
		ServerLevel level = (ServerLevel) mob.level();
		for (MobMindState.BarterDeal.ItemRequirement take : deal.takes()) {
			dropRewardToPlayer(level, player, mob, rewardStack(take));
		}
		String giveDesc = describe(deal.gives());
		String takeDesc = describe(deal.takes());
		com.mobmind.state.Deliveries.tradeDone(entityId, playerId, tradeSignature(deal.gives(), deal.takes()),
				"ele te deu " + giveDesc + " e você deu " + takeDesc);
		MobMindMod.LOGGER.info("[MobMind] Barter delivery: {} ↔ {}", giveDesc, takeDesc);
		MobAiService.notifyBarterCompleted(player, mob, giveDesc, takeDesc);
		return true;
	}

	/** Identidade de uma troca: o que o jogador paga e o que o mob entrega, com quantidades. */
	public static String tradeSignature(List<MobMindState.BarterDeal.ItemRequirement> gives,
										List<MobMindState.BarterDeal.ItemRequirement> takes) {
		StringBuilder sb = new StringBuilder();
		for (var r : gives) sb.append(ledgerKey(r)).append('*').append(r.count()).append(',');
		sb.append('>');
		for (var r : takes) sb.append(ledgerKey(r)).append('*').append(r.count()).append(',');
		return sb.toString();
	}

	/** 提供给GiftActions判断物品是否正在以物易物中（避免当礼物误处理） */
	public static boolean isBarterItemForPlayer(ServerPlayer player, Item item) {
		UUID pid = player.getUUID();
		Iterator<MobMindState.BarterDeal> it = MobMindState.barterDeals();
		while (it.hasNext()) {
			MobMindState.BarterDeal deal = it.next();
			if (!deal.playerId().equals(pid)) continue;
			for (MobMindState.BarterDeal.ItemRequirement req : deal.gives()) {
				if (req.item() == item) return true;
			}
		}
		return false;
	}

	/**
	 * Registra uma troca: o jogador entrega {@code gives}, o mob devolve {@code takes}; vale 10 minutos.
	 * Se o jogador já tinha entregado o combinado (pagamento adiantado), a troca se completa na hora.
	 * @return true se a troca já foi concluída
	 */
	public static boolean createDeal(Mob mob, ServerPlayer player,
								  List<ItemCatalog.MatchedItem> gives, List<ItemCatalog.MatchedItem> takes) {
		List<MobMindState.BarterDeal.ItemRequirement> giveReqs = toRequirements(gives);
		List<MobMindState.BarterDeal.ItemRequirement> takeReqs = toRequirements(takes);
		MobMindMod.LOGGER.info("[MobMind] createDeal raw: gives={} takes={} -> converted gives={} takes={}",
				describeMatched(gives), describeMatched(takes), describe(giveReqs), describe(takeReqs));
		if (giveReqs.isEmpty() || takeReqs.isEmpty()) {
			MobMindMod.LOGGER.warn("[MobMind] createDeal empty deal, skipping");
			return false;
		}
		long now = ((ServerLevel) mob.level()).getLevelData().getGameTime();
		MobMindState.setBarterDeal(new MobMindState.BarterDeal(
				mob.getUUID(), player.getUUID(), giveReqs, takeReqs, now + 12000));
		if (tryComplete(mob, player)) {
			MobMindMod.LOGGER.info("[MobMind] Troca paga adiantado: concluída na hora");
			return true;
		}
		MobAiService.notifyBarterDealMade(player, mob, describe(giveReqs), describe(takeReqs));
		return false;
	}

	private static List<MobMindState.BarterDeal.ItemRequirement> toRequirements(List<ItemCatalog.MatchedItem> list) {
		List<MobMindState.BarterDeal.ItemRequirement> reqs = new ArrayList<>();
		for (ItemCatalog.MatchedItem m : list) {
			if (m != null && m.item() != null && m.item() != Items.AIR) {
				reqs.add(new MobMindState.BarterDeal.ItemRequirement(m.item(),
						Math.max(1, Math.min(64, m.count())), m.potion()));
			}
		}
		return reqs;
	}

	private static String describe(List<MobMindState.BarterDeal.ItemRequirement> reqs) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < reqs.size(); i++) {
			if (i > 0) sb.append("+");
			MobMindState.BarterDeal.ItemRequirement r = reqs.get(i);
			sb.append(rewardStack(r).getHoverName().getString()).append("×").append(r.count());
		}
		return sb.toString();
	}

	private static String describeMatched(List<ItemCatalog.MatchedItem> list) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < list.size(); i++) {
			if (i > 0) sb.append("+");
			ItemCatalog.MatchedItem m = list.get(i);
			sb.append(m.name()).append("×").append(m.count());
		}
		return sb.toString();
	}

	private static ItemStack rewardStack(MobMindState.BarterDeal.ItemRequirement req) {
		ItemStack stack = new ItemStack(req.item(), req.count());
		if (req.item() == Items.POTION || req.item() == Items.SPLASH_POTION || req.item() == Items.LINGERING_POTION) {
			try {
				net.minecraft.core.Holder<net.minecraft.world.item.alchemy.Potion> potion = req.potion();
				if (potion == null) {
					potion = Potions.WATER;
					MobMindMod.LOGGER.warn("[MobMind] rewardStack: unknown potion type, will give water bottle");
				}
				stack.set(DataComponents.POTION_CONTENTS, new PotionContents(potion));
			} catch (Exception e) {
				MobMindMod.LOGGER.warn("[MobMind] Failed to set potion NBT: {}", e.getMessage());
			}
		}
		return stack;
	}

	/** 每20tick扫描：检查生物是否已收集足够约定物品（手持+背包中），是则完成交易 */
	public static void tickDeals(MinecraftServer server) {
		long now = server.overworld().getLevelData().getGameTime();

		if (!MobMindState.barterDealsEmpty()) {
			// confere pagamento (pegadas normais do jogo) e validade; uma lista à parte evita
			// mexer no mapa enquanto ele é percorrido
			List<MobMindState.BarterDeal> deals = new ArrayList<>();
			MobMindState.barterDeals().forEachRemaining(deals::add);
			for (MobMindState.BarterDeal deal : deals) {
				try {
					Mob mob = findMob(server, deal.mobId());
					if (mob == null || !mob.isAlive() || now > deal.expireGameTime()) {
						MobMindState.clearBarterDeal(deal.mobId(), deal.playerId());
						continue;
					}
					ServerPlayer player = server.getPlayerList().getPlayer(deal.playerId());
					if (player != null) tryComplete(mob, player);
				} catch (Exception ex) {
					MobMindMod.LOGGER.warn("[MobMind] tickDeals exception", ex);
				}
			}
		}

		Iterator<Map.Entry<UUID, MobMindState.GiftPromise>> promiseIt = MobMindState.giftPromiseEntries();
		while (promiseIt.hasNext()) {
			try {
				Map.Entry<UUID, MobMindState.GiftPromise> pe = promiseIt.next();
				MobMindState.GiftPromise promise = pe.getValue();
				Mob mob = findMob(server, pe.getKey());
				if (mob == null || !mob.isAlive() || now > promise.expireGameTime()) {
					promiseIt.remove();
					continue;
				}
				ServerPlayer player = server.getPlayerList().getPlayer(promise.playerId());
				if (player == null || player.distanceTo(mob) > 24) continue;
				ServerLevel level = (ServerLevel) mob.level();
				UUID playerId = player.getUUID();

				if (!promise.requiresPayment() && mob.getTarget() == null
						&& !MobMindState.hasAnyBarterDeal(pe.getKey())) {
					promiseIt.remove();
					MobMindState.adjustFriendship(mob, playerId, 10);
					for (MobMindState.BarterDeal.ItemRequirement promised : promise.promisedItems()) {
						ItemStack reward = rewardStack(promised);
						dropRewardToPlayer(level, player, mob, reward);
						MobMindMod.LOGGER.info("[MobMind] Free gift (tick): {} gave {} {}",
							mob.getType().getDescription().getString(),
							player.getGameProfile().name(),
							reward.getHoverName().getString());
					}
					MobAiService.notifyBarterCompleted(player, mob, "免费", describe(promise.promisedItems()));
					continue;
				}
			} catch (Exception ex) {
				MobMindMod.LOGGER.warn("[MobMind] tickPromises exception", ex);
			}
		}
	}

	private static boolean matchesRequirement(ItemStack stack, MobMindState.BarterDeal.ItemRequirement req, boolean needPotionCheck) {
		if (stack.isEmpty() || !stack.is(req.item())) return false;
		if (!needPotionCheck) return true;
		PotionContents actual = stack.get(DataComponents.POTION_CONTENTS);
		if (actual == null || !actual.potion().isPresent()) return false;
		var expectedKey = net.minecraft.core.registries.BuiltInRegistries.POTION.getKey(req.potion().value());
		var actualKey = net.minecraft.core.registries.BuiltInRegistries.POTION.getKey(actual.potion().get().value());
		return expectedKey != null && expectedKey.equals(actualKey);
	}

	private static void consumeFromMob(Mob mob, List<MobMindState.BarterDeal.ItemRequirement> reqs) {
		for (MobMindState.BarterDeal.ItemRequirement req : reqs) {
			int remaining = req.count();
			boolean needPotionCheck = req.potion() != null
					&& (req.item() == Items.POTION || req.item() == Items.SPLASH_POTION || req.item() == Items.LINGERING_POTION);

			for (InteractionHand hand : InteractionHand.values()) {
				if (remaining <= 0) break;
				ItemStack stack = mob.getItemInHand(hand);
				if (!matchesRequirement(stack, req, needPotionCheck)) continue;
				int take = Math.min(remaining, stack.getCount());
				stack.shrink(take);
				if (stack.isEmpty()) mob.setItemInHand(hand, ItemStack.EMPTY);
				remaining -= take;
			}
			if (remaining <= 0) continue;

			if (mob instanceof InventoryCarrier carrier) {
				SimpleContainer inv = carrier.getInventory();
				for (int i = 0; i < inv.getContainerSize() && remaining > 0; i++) {
					ItemStack stack = inv.getItem(i);
					if (!matchesRequirement(stack, req, needPotionCheck)) continue;
					int take = Math.min(remaining, stack.getCount());
					stack.shrink(take);
					if (stack.isEmpty()) inv.setItem(i, ItemStack.EMPTY);
					remaining -= take;
				}
			}
		}
	}

	private static void dropRewardToPlayer(ServerLevel level, ServerPlayer player, Mob mob, ItemStack reward) {
		if (mob != null && !reward.isEmpty()) {
			com.mobmind.state.Deliveries.given(mob.getUUID(), player.getUUID(), ledgerKey(reward),
					reward.getHoverName().getString(), reward.getCount());
		}
		// Fork pt-BR: quantidades acima de um pack (ex.: 2 packs de pão = 128) viram vários montes de 64;
		// e se o inventário couber só uma parte, só o RESTO cai no chão (antes caía tudo de novo = itens duplicados)
		int left = reward.getCount();
		int max = Math.max(1, reward.getMaxStackSize());
		while (left > 0) {
			ItemStack part = reward.copyWithCount(Math.min(left, max));
			left -= part.getCount();
			player.addItem(part); // part fica com o que não coube
			if (!part.isEmpty()) {
				// 背包满了才丢地上：不设thrower，pickUpDelay=0让玩家立刻能捡，markRewardItem保护60秒防止生物捡回
				ItemEntity drop = new ItemEntity(level, player.getX(), player.getY() + 0.3, player.getZ(), part);
				drop.setPickUpDelay(0);
				long gameTime = level.getLevelData().getGameTime();
				MobMindState.markRewardItem(drop.getUUID(), gameTime);
				level.addFreshEntity(drop);
			}
		}
	}

	private static Mob findMob(MinecraftServer server, UUID entityId) {
		for (ServerLevel level : server.getAllLevels()) {
			if (level.getEntity(entityId) instanceof Mob mob) return mob;
		}
		return null;
	}

	public record CheatCheck(boolean isCheat, String actualDesc) {}

	public static CheatCheck detectCheat(ItemStack given, List<MobMindState.BarterDeal.ItemRequirement> expected) {
		String actualName = given.getHoverName().getString();
		boolean typeMatched = false;
		boolean potionMismatch = false;

		for (MobMindState.BarterDeal.ItemRequirement req : expected) {
			if (!given.is(req.item())) continue;
			typeMatched = true;

			if (req.item() != Items.POTION && req.item() != Items.SPLASH_POTION && req.item() != Items.LINGERING_POTION) {
				return new CheatCheck(false, actualName);
			}

			PotionContents actualPotion = given.get(DataComponents.POTION_CONTENTS);
			if (req.potion() == null) {
				return new CheatCheck(false, actualName);
			}
			if (actualPotion != null && actualPotion.potion().isPresent()) {
				var expectedKey = net.minecraft.core.registries.BuiltInRegistries.POTION.getKey(req.potion().value());
				var actualKey = net.minecraft.core.registries.BuiltInRegistries.POTION.getKey(actualPotion.potion().get().value());
				if (expectedKey != null && expectedKey.equals(actualKey)) {
					return new CheatCheck(false, actualName);
				}
				potionMismatch = true;
			} else {
				potionMismatch = true;
			}
		}

		if (!typeMatched) {
			MobMindMod.LOGGER.info("[MobMind] Cheat detection: item type mismatch, gave {}", actualName);
			return new CheatCheck(true, actualName);
		}

		if (potionMismatch) {
			MobMindMod.LOGGER.info("[MobMind] Cheat detection: potion effect mismatch, gave {}", actualName);
			return new CheatCheck(true, actualName);
		}

		return new CheatCheck(false, actualName);
	}
}
