package com.mobmind.ai;

import java.text.Normalizer;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Fork pt-BR: confere a mudança de amizade sugerida pela IA.
 *
 * Modelos pequenos (3B) erram o sinal com frequência: baixam a amizade quando o jogador é educado
 * ou só está negociando. Aqui o mod decide a faixa permitida pelo que o jogador disse:
 * - insulto ou ameaça: sempre negativo (de -3 a -10);
 * - gentileza: sempre positivo (de +1 a +4);
 * - conversa normal (pedir troca, perguntar algo): no máximo -1, no máximo +3.
 * Eventos automáticos (ataques, presentes, trocas concluídas) já têm regras próprias no mod;
 * aqui só limitamos a reação da IA a ±5.
 *
 * Sem dependências do Minecraft, para poder ser testada isoladamente.
 */
public final class AffinityPt {
	private AffinityPt() {}

	/** Ofensas e ameaças (sem acento, minúsculas, palavras inteiras). */
	private static final List<String> INSULTS = List.of(
			"idiota", "burro", "burra", "otario", "otaria", "imbecil", "estupido", "estupida", "babaca",
			"lixo", "feio", "feia", "nojento", "nojenta", "fedorento", "fedorenta", "inutil", "retardado",
			"cretino", "cretina", "palhaco", "trouxa", "merda", "porra", "caralho", "desgraca", "desgracado",
			"desgracada", "maldito", "maldita", "verme", "vagabundo", "vagabunda", "corno", "arrombado",
			"vai se ferrar", "vai tomar no", "cala a boca", "cala boca", "te odeio", "odeio voce",
			"vou te matar", "vou matar voce", "te mato", "vou te bater", "vou te quebrar", "morre",
			"vai morrer", "seu lerdo", "sua lerda");

	/** Gentilezas (sem acento, minúsculas, palavras inteiras). */
	private static final List<String> POLITE = List.of(
			"obrigado", "obrigada", "brigado", "brigada", "valeu", "por favor", "pfv", "bom dia", "boa tarde",
			"boa noite", "ola", "oi", "e ai", "eai", "amigo", "amiga", "parceiro", "parceira", "tudo bem",
			"tudo bom", "legal", "gosto de voce", "te adoro", "adoro voce", "incrivel", "lindo", "linda",
			"fofo", "fofa", "desculpa", "desculpe", "perdao", "foi mal", "gentil", "querido", "querida",
			"meu chapa", "meu caro", "prazer");

	private static final Pattern INSULT_RE = wordsPattern(INSULTS);
	private static final Pattern POLITE_RE = wordsPattern(POLITE);

	/** Ameaças de violência (sem acento, minúsculas). Só para lembrança e fama na vila: a reação é da IA. */
	private static final Pattern THREAT_RE = Pattern.compile(
			"(?<![a-z])(vou te (matar|bater|quebrar|socar|furar|machucar|explodir|queimar|espancar)|te (mato|quebro|furo|espanco)"
			+ "|vou matar (voce|vc)|(eu )?(acabo|acabar) com (voce|vc)|(a )?sua vida ou|ou (eu )?te (mato|bato|quebro)"
			+ "|ou (voce|vc) morre|vai morrer|se (voce|vc) nao .{0,40}(eu )?vou te)");

	public static boolean isThreat(String userText) {
		if (userText == null || userText.isBlank()) return false;
		String t = userText.strip();
		if (t.startsWith("(") || t.startsWith("（") || t.startsWith(EventsPt.PREFIX.strip())) return false;
		return THREAT_RE.matcher(norm(t)).find();
	}

	public enum Tone { INSULT, POLITE, NEUTRAL, EVENT }

	public static Tone tone(String userText) {
		if (userText == null || userText.isBlank()) return Tone.NEUTRAL;
		String t = userText.strip();
		// Eventos automáticos chegam como descrição entre parênteses, não como fala do jogador
		if (t.startsWith("(") || t.startsWith("（") || t.startsWith(EventsPt.PREFIX.strip())) return Tone.EVENT;
		String n = norm(t);
		if (INSULT_RE.matcher(n).find() || THREAT_RE.matcher(n).find()) return Tone.INSULT;
		if (POLITE_RE.matcher(n).find()) return Tone.POLITE;
		return Tone.NEUTRAL;
	}

	/** Mudança de amizade que o mod realmente aplica. */
	public static int adjust(int modelDelta, String userText) {
		return adjust(modelDelta, tone(userText));
	}

	/** Mudança de amizade que o mod realmente aplica, com o tom já conhecido. */
	public static int adjust(int modelDelta, Tone tone) {
		return switch (tone) {
			case INSULT -> Math.max(-10, Math.min(modelDelta, -3));
			case POLITE -> modelDelta <= 0 ? 1 : Math.min(modelDelta, 4);
			case NEUTRAL -> Math.max(-1, Math.min(modelDelta, 3));
			case EVENT -> Math.max(-5, Math.min(modelDelta, 5));
		};
	}

	private static Pattern wordsPattern(List<String> words) {
		StringBuilder sb = new StringBuilder("(?<![a-z])(?:");
		for (int i = 0; i < words.size(); i++) {
			if (i > 0) sb.append('|');
			sb.append(Pattern.quote(words.get(i)).replace(" ", "\\E\\s+\\Q"));
		}
		return Pattern.compile(sb.append(")(?![a-z])").toString());
	}

	static String norm(String s) {
		String n = Normalizer.normalize(s.toLowerCase(java.util.Locale.ROOT), Normalizer.Form.NFD)
				.replaceAll("\\p{M}+", "");
		return n.replaceAll("[^a-z0-9 ]+", " ").replaceAll("\\s+", " ").strip();
	}
}
