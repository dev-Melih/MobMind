package com.mobmind.client.setup;

import java.util.List;
import java.util.Locale;

/**
 * Fork pt-BR: regras puras do assistente de instalação (sem Minecraft, sem rede), para dar para testar.
 */
public final class SetupLogic {
	private SetupLogic() {}

	public enum GpuKind {
		/** AMD Radeon/Vega integrada ao processador: precisa de OLLAMA_IGPU_ENABLE=1 para o Ollama usar. */
		AMD_INTEGRATED,
		/** Placa dedicada (NVIDIA, Radeon RX, Intel Arc A/B): o Ollama já usa sozinho. */
		DEDICATED,
		/** Intel integrada ou outra coisa: a IA roda no processador. */
		OTHER
	}

	/** Classifica as placas de vídeo pelos nomes que o Windows informa (Win32_VideoController.Name). */
	public static GpuKind classifyGpus(List<String> names) {
		boolean amdIgpu = false;
		for (String raw : names) {
			if (raw == null) continue;
			String n = raw.toLowerCase(Locale.ROOT);
			if (isDedicated(n)) return GpuKind.DEDICATED;
			if (isAmdIntegrated(n)) amdIgpu = true;
		}
		return amdIgpu ? GpuKind.AMD_INTEGRATED : GpuKind.OTHER;
	}

	static boolean isDedicated(String n) {
		if (n.contains("nvidia") || n.contains("geforce") || n.contains("quadro")) return true;
		if (n.contains("radeon") && (n.matches(".*\\brx\\s*\\d.*") || n.contains("radeon pro"))) return true;
		// Intel Arc dedicada tem número (A380, A770, B580); a "Intel Arc Graphics" dos Core Ultra é integrada
		return n.contains("intel") && n.matches(".*\\barc(\\(tm\\))?\\s*[ab]\\d{3}.*");
	}

	static boolean isAmdIntegrated(String n) {
		if (!(n.contains("amd") || n.contains("radeon"))) return false;
		if (n.contains("vega")) return true;                                  // Vega 3/6/8/11 (Ryzen 2000-5000G)
		if (n.matches(".*radeon(\\(tm\\))?\\s+graphics.*")) return true;        // "AMD Radeon(TM) Graphics"
		return n.matches(".*radeon(\\(tm\\))?\\s+\\d{3}m.*");                   // 680M, 780M, 890M
	}

	/** Lê o valor de "reg query HKCU\Environment /v NOME"; null se a variável não existe. */
	public static String parseRegValue(String output, String name) {
		if (output == null) return null;
		for (String line : output.split("\\R")) {
			String t = line.trim();
			if (!t.regionMatches(true, 0, name, 0, name.length())) continue;
			String[] parts = t.split("\\s{2,}|\\t+");
			if (parts.length >= 3) return parts[2].trim();
			if (parts.length == 2) return "";
		}
		return null;
	}

	/** O modelo está instalado? "gemma3" sem etiqueta equivale a "gemma3:latest". */
	public static boolean modelInstalled(List<String> installed, String wanted) {
		if (wanted == null || wanted.isBlank()) return false;
		String w = withTag(wanted);
		for (String m : installed) {
			if (m != null && withTag(m).equalsIgnoreCase(w)) return true;
		}
		return false;
	}

	private static String withTag(String model) {
		String m = model.trim();
		return m.contains(":") ? m : m + ":latest";
	}

	/** "1,2 GB", "340 MB" */
	public static String humanBytes(long bytes) {
		if (bytes < 0) return "?";
		double mb = bytes / (1024.0 * 1024.0);
		if (mb >= 1024) return String.format(Locale.ROOT, "%.1f GB", mb / 1024.0).replace('.', ',');
		return String.format(Locale.ROOT, "%.0f MB", mb);
	}

	/** Fração 0..1 de um download (ou -1 se o tamanho é desconhecido). */
	public static double fraction(long done, long total) {
		if (total <= 0) return -1;
		return Math.max(0, Math.min(1, done / (double) total));
	}

	/** Pouca RAM para IA local + Minecraft juntos. */
	public static boolean lowMemory(long totalBytes) {
		return totalBytes > 0 && totalBytes < 12L * 1024 * 1024 * 1024;
	}

	/** Escapa um caminho para dentro de aspas simples do PowerShell. */
	public static String psQuote(String s) {
		return "'" + s.replace("'", "''") + "'";
	}
}
