package com.mobmind.util;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.function.Predicate;

/**
 * Fork pt-BR: busca rápida de blocos numa área.
 *
 * As buscas antigas liam bloco por bloco (ex.: esfera de raio 16 = ~17 mil blocos POR MOB, todo segundo,
 * para achar TNT). Aqui olhamos primeiro a "paleta" de cada seção de 16×16×16 do chunk: se a seção não
 * tem nenhum bloco do tipo procurado (o caso quase sempre), ela é pulada inteira sem ler nenhum bloco.
 * Também nunca carrega chunks: só olha os que já estão carregados.
 */
public final class BlockScan {
	private BlockScan() {}

	/**
	 * Bloco mais próximo do centro (dentro da caixa centro±(rx,ry,rz)) que passa no teste, ou null.
	 * @param sectionHint teste rápido de paleta (pode ser o mesmo que test); se nenhuma seção passar, nada é lido
	 */
	public static BlockPos nearest(ServerLevel level, BlockPos center, int rx, int ry, int rz,
								   Predicate<BlockState> sectionHint, Predicate<BlockState> test) {
		return nearestAt(level, center, rx, ry, rz, sectionHint, (pos, st) -> test.test(st));
	}

	/** Igual a nearest, mas o teste também recebe a posição (para olhar vizinhos, ex.: água em cima do bloco). */
	public static BlockPos nearestAt(ServerLevel level, BlockPos center, int rx, int ry, int rz,
									 Predicate<BlockState> sectionHint,
									 java.util.function.BiPredicate<BlockPos, BlockState> test) {
		int minX = center.getX() - rx, maxX = center.getX() + rx;
		int minY = Math.max(level.getMinY(), center.getY() - ry);
		int maxY = Math.min(level.getMinY() + level.getHeight() - 1, center.getY() + ry);
		int minZ = center.getZ() - rz, maxZ = center.getZ() + rz;
		if (minY > maxY) return null;

		BlockPos best = null;
		double bestDist = Double.MAX_VALUE;
		for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
			for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
				if (chunk == null) continue;
				for (int sy = minY >> 4; sy <= maxY >> 4; sy++) {
					int idx = level.getSectionIndexFromSectionY(sy);
					if (idx < 0 || idx >= chunk.getSections().length) continue;
					LevelChunkSection section = chunk.getSection(idx);
					if (section == null || section.hasOnlyAir() || !section.maybeHas(sectionHint)) continue;
					int x0 = Math.max(minX, cx << 4), x1 = Math.min(maxX, (cx << 4) + 15);
					int y0 = Math.max(minY, sy << 4), y1 = Math.min(maxY, (sy << 4) + 15);
					int z0 = Math.max(minZ, cz << 4), z1 = Math.min(maxZ, (cz << 4) + 15);
					for (int y = y0; y <= y1; y++) {
						for (int x = x0; x <= x1; x++) {
							for (int z = z0; z <= z1; z++) {
								BlockState st = section.getBlockState(x & 15, y & 15, z & 15);
								if (!sectionHint.test(st)) continue; // barato: descarta a maioria antes do teste completo
								if (!test.test(new BlockPos(x, y, z), st)) continue;
								double dx = x - center.getX(), dy = y - center.getY(), dz = z - center.getZ();
								double d = dx * dx + dy * dy + dz * dz;
								if (d < bestDist) {
									bestDist = d;
									best = new BlockPos(x, y, z);
								}
							}
						}
					}
				}
			}
		}
		return best;
	}

	/** Atalho para caixa cúbica e mesmo teste na paleta e no bloco. */
	public static BlockPos nearest(ServerLevel level, BlockPos center, int radius, Predicate<BlockState> test) {
		return nearest(level, center, radius, radius, radius, test, test);
	}
}
