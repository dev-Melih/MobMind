package com.mobmind.ai;

import com.mobmind.MobMindMod;
import com.mobmind.behavior.BarterActions;
import com.mobmind.behavior.BehaviorActions;
import com.mobmind.behavior.ItemValues;
import com.mobmind.state.Deliveries;
import com.mobmind.state.MobMindState;
import com.mobmind.util.ItemCatalog;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Locale;

/**
 * Fork pt-BR: presentes e trocas que a IA decidiu (campo "deal" da resposta).
 *
 * A IA decide O QUE quer fazer; aqui o mod confere SE pode acontecer, e sempre avisa o resultado:
 * - o item existe e o mob tem/pode dar;
 * - a fala diz os itens do acordo (fala e ação não podem divergir);
 * - troca só nasce de conversa com o jogador (não de acontecimento);
 * - valor: o mob não dá muito mais do que recebe (tolerância cresce com a amizade; com medo, cede mais);
 * - presente não paga troca (a troca entrega sozinha quando o jogador paga) e respeita o intervalo.
 * Acordo recusado → aviso no chat para o jogador e uma nota para a próxima fala do mob.
 */
public final class TradeService {
	private TradeService() {}

	/** O que a IA decidiu entregar (give) e, numa troca, o que pede ao jogador (get). */
	public record Deal(String give, int giveCount, String get, int getCount) {
		public boolean isTrade() {
			return get != null && !get.isBlank() && resolve(get) != null;
		}
	}

	/** O que fazer depois de conferir o acordo. giftItem != null = entregar este presente. */
	public record Outcome(String action, Item giftItem, int giftCount, boolean fleeAfterGift) {}

	/**
	 * Confere e aplica o acordo da resposta. Trocas são registradas aqui; presentes voltam no
	 * Outcome para a ação "gift" entregar (e o chamador confere se saiu).
	 */
	public static Outcome handle(Mob mob, ServerPlayer player, String decision, Deal deal, String say, String mood,
								 String action, boolean fromPlayer) {
		// A decisão vem antes da fala; o acordo tem que bater com ela
		if (decision != null) {
			String noGift0 = "gift".equals(action) ? "none" : action;
			switch (decision) {
				case "none" -> {
					if (deal != null) MobMindMod.LOGGER.info("[MobMind] decisão \"nada\": acordo ignorado");
					return new Outcome(noGift0, null, 0, false);
				}
				case "gift" -> {
					if (deal == null) {
						return reject(mob, player, noGift0, "você decidiu dar um presente mas não disse qual (mob_gives)", null);
					}
					if (deal.isTrade()) {
						return reject(mob, player, noGift0,
								"você decidiu dar um presente mas pediu pagamento (player_gives): decisão e acordo não batem", null);
					}
				}
				case "trade" -> {
					if (deal == null || !deal.isTrade()) {
						return reject(mob, player, noGift0,
								"você decidiu trocar mas não disse o que entrega (mob_gives) e o que ele paga (player_gives)", null);
					}
				}
				default -> { }
			}
		}
		if (deal == null) return new Outcome(action, null, 0, false);
		String mobName = mob.getType().getDescription().getString();
		Item give = resolve(deal.give());
		Item get = deal.get() == null || deal.get().isBlank() ? null : resolve(deal.get());
		boolean trade = get != null;
		String noGift = "gift".equals(action) ? "none" : action;

		if (trade && !fromPlayer) {
			MobMindMod.LOGGER.info("[MobMind] troca ignorada: veio de um acontecimento, não de fala do jogador");
			return new Outcome(noGift, null, 0, false);
		}
		if (give == null || !BehaviorActions.canGive(mob, give)) {
			return reject(mob, player, noGift, "você não tem " + deal.give() + " para dar",
					mobName + " não tem esse item para dar.");
		}
		if (!mentions(say, give) || (trade && !mentions(say, get))) {
			return reject(mob, player, noGift, "a sua fala não disse claramente os itens do acordo",
					mobName + " não deixou claro o acordo.");
		}
		return trade
				? trade(mob, player, give, deal.giveCount(), get, deal.getCount(), noGift)
				: gift(mob, player, give, deal.giveCount(), mood, action);
	}

	// ---------- presente ----------

	private static Outcome gift(Mob mob, ServerPlayer player, Item give, int count, String mood, String action) {
		String mobName = mob.getType().getDescription().getString();
		String noGift = "gift".equals(action) ? "none" : action;
		String giveName = new ItemStack(give).getHoverName().getString();
		MobMindState.BarterDeal open = MobMindState.getBarterDeal(mob.getUUID(), player.getUUID());
		if (open != null) {
			for (var t : open.takes()) {
				if (t.item() == give) {
					return reject(mob, player, noGift,
							giveName + " é da troca combinada: sai sozinho quando ele pagar, não como presente",
							mobName + " não deu " + giveName + ": faz parte da troca combinada (sai quando você pagar).");
				}
			}
		}
		if (BehaviorActions.giftOnCooldown(mob, player)) {
			return reject(mob, player, noGift, "você já deu um presente a ele há pouco",
					mobName + " já te deu um presente há pouco.");
		}
		int friendship = MobMindState.friendship(mob, player.getUUID());
		boolean scared = mood != null && mood.toLowerCase(Locale.ROOT).contains("scared");
		double cap = friendship >= 80 ? 3.0 : friendship >= 50 ? 1.0 : 0.35;
		if (scared) cap = Math.max(cap, 1.5); // com medo, cede mais
		double unit = ItemValues.unitValue(mob, give);
		int allowed = (int) Math.floor(cap / unit + 1e-9);
		if (allowed < 1) {
			return reject(mob, player, noGift, giveName + " vale demais para dar de presente a ele agora",
					mobName + " desistiu de dar " + giveName + ".");
		}
		int give0 = Math.max(1, count);
		int finalCount = Math.min(give0, Math.min(16, allowed));
		if (finalCount < give0) {
			Deliveries.note(mob.getUUID(), player.getUUID(), "você só deu " + finalCount + " " + giveName
					+ " (não " + give0 + "): mais que isso seria generoso demais para a amizade de vocês");
		}
		MobMindMod.LOGGER.info("[MobMind] presente decidido pela IA: {} {} (pedido {}, limite {})",
				finalCount, giveName, give0, allowed);
		boolean flee = scared || "flee".equals(action);
		return new Outcome("attack".equals(action) ? "attack" : "gift", give, finalCount, flee);
	}

	// ---------- troca ----------

	private static Outcome trade(Mob mob, ServerPlayer player, Item give, int giveCount, Item get, int getCount,
								 String action) {
		String mobName = mob.getType().getDescription().getString();
		String signature = BarterActions.tradeSignature(
				List.of(new MobMindState.BarterDeal.ItemRequirement(get, getCount, null)),
				List.of(new MobMindState.BarterDeal.ItemRequirement(give, giveCount, null)));
		if (Deliveries.recentlyTraded(mob.getUUID(), player.getUUID(), signature)) {
			return reject(mob, player, action, "essa mesma troca já foi feita há pouco e cada um já recebeu a sua parte",
					"Essa troca com " + mobName + " já foi feita.");
		}
		int friendship = MobMindState.friendship(mob, player.getUUID());
		double gives = ItemValues.value(mob, give, giveCount);
		double gets = ItemValues.value(mob, get, getCount);
		// tolerância: um estranho já aceita um pouco menos que o preço; amigos fazem favores maiores
		double ratio = friendship >= 80 ? 4.0 : friendship >= 50 ? 2.5 : 1.5;
		if (gives > gets * ratio + 0.3) {
			MobMindMod.LOGGER.info("[MobMind] troca recusada por valor: daria {} esm. por {} esm. (limite x{})",
					String.format(Locale.ROOT, "%.2f", gives), String.format(Locale.ROOT, "%.2f", gets), ratio);
			return reject(mob, player, action,
					"a troca era ruim para você (você daria bem mais do que recebe); peça mais ou ofereça menos",
					mobName + " pensou melhor: a troca não valia a pena para ele.");
		}

		MobMindState.BarterDeal old = MobMindState.getBarterDeal(mob.getUUID(), player.getUUID());
		if (old != null) {
			boolean same = old.gives().size() == 1 && old.takes().size() == 1
					&& old.gives().get(0).item() == get && old.gives().get(0).count() == getCount
					&& old.takes().get(0).item() == give && old.takes().get(0).count() == giveCount;
			if (same) {
				MobMindMod.LOGGER.info("[MobMind] troca repetida: já estava combinada");
				BarterActions.tryComplete(mob, player);
				return new Outcome(action, null, 0, false);
			}
			MobMindState.clearBarterDeal(mob.getUUID(), player.getUUID());
			player.sendSystemMessage(Component.literal("§e[MobMind] Troca anterior com " + mobName
					+ " cancelada: " + describe(old.gives()) + " por " + describe(old.takes()) + "."));
		}
		MobMindMod.LOGGER.info("[MobMind] troca decidida pela IA: dá {} {} por {} {}",
				giveCount, BuiltInRegistries.ITEM.getKey(give).getPath(), getCount, BuiltInRegistries.ITEM.getKey(get).getPath());
		BarterActions.createDeal(mob, player,
				List.of(new ItemCatalog.MatchedItem(get, BuiltInRegistries.ITEM.getKey(get).getPath(), getCount)),
				List.of(new ItemCatalog.MatchedItem(give, BuiltInRegistries.ITEM.getKey(give).getPath(), giveCount)));
		return new Outcome(action, null, 0, false);
	}

	// ---------- resultado ----------

	private static Outcome reject(Mob mob, ServerPlayer player, String action, String reasonForMob, String chat) {
		MobMindMod.LOGGER.info("[MobMind] acordo não valeu: {}", reasonForMob);
		Deliveries.note(mob.getUUID(), player.getUUID(),
				"o acordo da sua última resposta NÃO aconteceu: " + reasonForMob + ". Não diga que entregou.");
		if (chat != null) player.sendSystemMessage(Component.literal("§e[MobMind] " + chat));
		return new Outcome(action, null, 0, false);
	}

	/** O presente anunciado não saiu: avisa o jogador agora e o mob na próxima fala. */
	public static void giftFailed(Mob mob, ServerPlayer player, Item item) {
		String name = item == null ? "o presente" : new ItemStack(item).getHoverName().getString();
		player.sendSystemMessage(Component.literal("§e[MobMind] " + mob.getType().getDescription().getString()
				+ " não conseguiu te dar " + name + "."));
		Deliveries.note(mob.getUUID(), player.getUUID(),
				"o presente da sua última resposta (" + name + ") NÃO foi entregue. Não diga que entregou.");
	}

	private static String describe(List<MobMindState.BarterDeal.ItemRequirement> reqs) {
		StringBuilder sb = new StringBuilder();
		for (var r : reqs) {
			if (sb.length() > 0) sb.append(" + ");
			sb.append(r.count()).append(' ').append(new ItemStack(r.item()).getHoverName().getString());
		}
		return sb.toString();
	}

	// ---------- itens ----------

	/**
	 * Nome de item que a IA escreveu → item do jogo. Aceita o id em inglês ("bread", "iron_ingot",
	 * "iron ingot", "minecraft:bread") ou o nome em português.
	 */
	public static Item resolve(String name) {
		if (name == null) return null;
		String n = name.strip().toLowerCase(Locale.ROOT);
		if (n.isEmpty() || n.equals("none") || n.equals("nada") || n.equals("null")) return null;
		String path = n.replaceAll("^minecraft:", "").replaceAll("[\\s-]+", "_");
		for (String cand : new String[]{path, path.replaceAll("e?s$", "")}) {
			try {
				Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse("minecraft:" + cand));
				if (item != null && item != Items.AIR) return item;
			} catch (Exception ignored) {
			}
		}
		if (n.equals("iron") || n.equals("gold") || n.equals("copper") || n.equals("netherite")) {
			return resolve(n + "_ingot");
		}
		List<PtTrade.Item> pt = PtTrade.findItems(n);
		if (!pt.isEmpty()) {
			try {
				Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(pt.get(0).id()));
				if (item != null && item != Items.AIR) return item;
			} catch (Exception ignored) {
			}
		}
		return null;
	}

	/** A fala cita este item? (português, com plural; ou o nome em inglês) */
	static boolean mentions(String say, Item item) {
		if (say == null || item == null) return false;
		String id = BuiltInRegistries.ITEM.getKey(item).toString();
		for (PtTrade.Item it : PtTrade.findItems(say)) {
			if (it.id().equals(id)) return true;
		}
		String n = PtTrade.norm(say);
		if (n.contains(PtTrade.norm(BuiltInRegistries.ITEM.getKey(item).getPath().replace('_', ' ')))) return true;
		String pt = PtTrade.norm(new ItemStack(item).getHoverName().getString());
		for (String w : pt.split(" ")) {
			if (w.length() >= 4 && n.contains(w.substring(0, Math.max(4, w.length() - 2)))) return true;
		}
		return false;
	}
}
