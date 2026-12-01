package com.mobmind.util;

/**
 * Fork pt-BR: detecção de idioma que não depende do título da tela de configuração terminar em "Settings"
 * (com a tradução pt_br isso deixaria de funcionar e o mod cairia no modo chinês).
 */
public final class LangUtil {
	private LangUtil() {}

	/** true se o texto traduzido existe e não contém caracteres chineses (= interface não-chinesa). */
	public static boolean isNonChineseText(String translated) {
		if (translated == null || translated.isBlank()) return false;
		return translated.codePoints().noneMatch(c -> c >= 0x4E00 && c <= 0x9FFF);
	}
}
