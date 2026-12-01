package com.mobmind.util;

import com.mobmind.config.MobMindConfig;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Executor global: todas as chamadas HTTP de IA rodam em threads daemon, nunca na thread do jogo.
 *
 * Fila com prioridade:
 * - Falas do jogador esperam na fila (até playerWaitSeconds) e têm preferência.
 * - Eventos automáticos só rodam se houver vaga livre E nenhuma fala do jogador esperando;
 *   caso contrário são descartados. Num PC fraco isso evita que reações automáticas
 *   atrasem a resposta à pessoa que está falando.
 *
 * O número de vagas vem da configuração (1 para IA local, por padrão) e é lido
 * na primeira chamada; mudar exige reiniciar o jogo.
 */
public final class MobMindExecutor {
	private static final ExecutorService POOL = Executors.newCachedThreadPool(r -> {
		Thread t = new Thread(r, "mobmind-ai");
		t.setDaemon(true);
		return t;
	});
	private static volatile Semaphore apiSlots;
	private static final AtomicInteger ACTIVE = new AtomicInteger();
	/** Falas do jogador aguardando vaga */
	private static final AtomicInteger PLAYERS_WAITING = new AtomicInteger();

	private MobMindExecutor() {}

	public static ExecutorService pool() {
		return POOL;
	}

	private static Semaphore slots() {
		Semaphore s = apiSlots;
		if (s == null) {
			synchronized (MobMindExecutor.class) {
				s = apiSlots;
				if (s == null) {
					int n = Math.max(1, MobMindConfig.get().effectiveParallelRequests());
					s = new Semaphore(n, true);
					apiSlots = s;
				}
			}
		}
		return s;
	}

	/**
	 * Vaga para evento automático (não bloqueia). Falha se não houver vaga
	 * ou se alguma fala do jogador estiver esperando.
	 */
	public static boolean tryAcquireApiSlot() {
		if (PLAYERS_WAITING.get() > 0) return false;
		if (!slots().tryAcquire()) return false;
		ACTIVE.incrementAndGet();
		return true;
	}

	/**
	 * Vaga para fala do jogador: espera até timeoutSeconds. Chamar SOMENTE fora da thread do jogo.
	 * @return true se conseguiu a vaga (chamar releaseApiSlot depois)
	 */
	public static boolean acquirePlayerSlot(int timeoutSeconds) throws InterruptedException {
		PLAYERS_WAITING.incrementAndGet();
		try {
			boolean ok = slots().tryAcquire(Math.max(1, timeoutSeconds), TimeUnit.SECONDS);
			if (ok) ACTIVE.incrementAndGet();
			return ok;
		} finally {
			PLAYERS_WAITING.decrementAndGet();
		}
	}

	public static void releaseApiSlot() {
		ACTIVE.decrementAndGet();
		slots().release();
	}

	public static int activeCalls() {
		return ACTIVE.get();
	}

	public static int playersWaiting() {
		return PLAYERS_WAITING.get();
	}

	public static void runAsync(Runnable r) {
		POOL.execute(r);
	}
}
