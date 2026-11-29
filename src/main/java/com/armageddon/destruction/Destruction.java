package com.armageddon.destruction;

import com.armageddon.registry.ModGameRules;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.explosion.Explosion;
import net.minecraft.world.explosion.ExplosionBehavior;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Single choke point for every terrain edit the mod makes. Enforces protected regions and the
 * block-damage game rule, clamps radii to the configured maximum, and (optionally) records a
 * journal so {@code /armageddon restore} can undo destruction.
 */
public final class Destruction {
	private static final int JOURNAL_LIMIT = 4_000_000;

	private record Entry(ServerWorld world, long pos, BlockState original) {
	}

	private static final Deque<Entry> JOURNAL = new ArrayDeque<>();

	public static boolean enabled(ServerWorld world) {
		return world.getGameRules().getBoolean(ModGameRules.BLOCK_DAMAGE);
	}

	/** Clamps a requested destruction radius to the world's {@code armageddonMaxRadius} game rule. */
	public static float radius(ServerWorld world, float requested) {
		int max = world.getGameRules().getInt(ModGameRules.MAX_RADIUS);
		return Math.min(requested, max);
	}

	public static int radius(ServerWorld world, int requested) {
		return MathHelper.floor(radius(world, (float) requested));
	}

	public static boolean isProtected(ServerWorld world, BlockPos pos) {
		ProtectedRegions regions = ProtectedRegions.get(world);
		return regions.isProtected(pos);
	}

	/** Sets a block unless protected or disabled. Records the original for restoration. */
	public static boolean set(ServerWorld world, BlockPos pos, BlockState state, int flags) {
		if (!enabled(world) || isProtected(world, pos) || !editable(world, pos.getX(), pos.getZ())) {
			return false;
		}
		BlockState old = world.getBlockState(pos);
		if (old == state) {
			return false;
		}
		if (old.getHardness(world, pos) < 0) {
			return false;
		}
		record(world, pos, old);
		return world.setBlockState(pos, state, flags);
	}

	/** Records the original state of a position (used by jobs that write blocks directly for speed). */
	public static void record(ServerWorld world, BlockPos pos, BlockState original) {
		if (!world.getGameRules().getBoolean(ModGameRules.RECORD_RESTORE)) {
			return;
		}
		if (JOURNAL.size() >= JOURNAL_LIMIT) {
			JOURNAL.pollFirst();
		}
		JOURNAL.addLast(new Entry(world, pos.asLong(), original));
	}

	/** Restores up to {@code max} recorded edits, newest first. Returns how many were restored. */
	public static int restore(int max) {
		int n = 0;
		BlockPos.Mutable p = new BlockPos.Mutable();
		while (n < max && !JOURNAL.isEmpty()) {
			Entry e = JOURNAL.pollLast();
			p.set(e.pos);
			e.world.setBlockState(p, e.original, net.minecraft.block.Block.NOTIFY_LISTENERS);
			n++;
		}
		return n;
	}

	public static int journalSize() {
		return JOURNAL.size();
	}

	/**
	 * Whether the column at {@code (x, z)} can be edited without the server stalling: its chunk is loaded and, for a
	 * column on a chunk's edge, so is the chunk next to it (a block change updates the blocks beside it, and one
	 * in a chunk that is not loaded would be loaded, or generated, there and then).
	 */
	public static boolean editable(World world, int x, int z) {
		if (!ready(world, x >> 4, z >> 4)) {
			return false;
		}
		int lx = x & 15, lz = z & 15;
		return (lx != 0 || ready(world, (x - 1) >> 4, z >> 4)) && (lx != 15 || ready(world, (x + 1) >> 4, z >> 4))
				&& (lz != 0 || ready(world, x >> 4, (z - 1) >> 4)) && (lz != 15 || ready(world, x >> 4, (z + 1) >> 4));
	}

	/**
	 * Whether the chunk is loaded and fully generated now. Not {@code isChunkLoaded}: that is true as soon as a chunk
	 * is due to be loaded, while it may still be generating, and touching it then makes the server wait for it. The
	 * chunk manager's {@code getWorldChunk} hands back only a chunk that is ready, without loading anything.
	 */
	public static boolean ready(World world, int cx, int cz) {
		return world.getChunkManager().getWorldChunk(cx, cz) != null;
	}

	/**
	 * The heightmap's top at a column, without loading anything: a chunk that is not ready yet is taken to be at sea
	 * level (reading its heightmap would load, or generate, it on the spot and stall the server).
	 */
	public static int topY(World world, net.minecraft.world.Heightmap.Type type, int x, int z) {
		if (!ready(world, x >> 4, z >> 4)) {
			return world.getSeaLevel();
		}
		return world.getTopY(type, x, z);
	}

	/** {@link #ready} for the chunk holding a block position. */
	public static boolean readyAt(World world, net.minecraft.util.math.BlockPos pos) {
		return ready(world, pos.getX() >> 4, pos.getZ() >> 4);
	}

	/** How far (blocks) an explosion's rays can reach per unit of power, with a margin. */
	private static final double REACH = 2.4;

	/**
	 * The largest radius, up to {@code max}, round {@code (x, z)} within which every chunk is loaded (in steps of a
	 * chunk); 0 if the chunk at the centre is not.
	 */
	public static double loadedRadius(ServerWorld world, double x, double z, double max) {
		int cx = net.minecraft.util.math.MathHelper.floor(x) >> 4, cz = net.minecraft.util.math.MathHelper.floor(z) >> 4;
		int rings = (int) Math.ceil(max / 16.0);
		for (int r = 0; r <= rings; r++) {
			for (int dx = -r; dx <= r; dx++) {
				for (int dz = -r; dz <= r; dz++) {
					if ((Math.abs(dx) == r || Math.abs(dz) == r) && !ready(world, cx + dx, cz + dz)) {
						return Math.max(0, r * 16 - 16);
					}
				}
			}
		}
		return max;
	}

	/** Vanilla-style explosion that respects protected regions and the block-damage rule. */
	public static void explode(ServerWorld world, @Nullable Entity source, double x, double y, double z, float power, boolean fire) {
		// An explosion's rays read every block they cross; one reaching into chunks that are not loaded would make
		// the server load (or generate) them there and then, freezing the game for a second or more. Shrink it to
		// what is loaded round it instead.
		power = (float) Math.min(power, loadedRadius(world, x, z, power * REACH) / REACH);
		if (power < 0.5F) {
			return;
		}
		boolean grief = enabled(world);
		world.createExplosion(source, null, grief ? BEHAVIOR : null, x, y, z, power, fire && grief,
				grief ? World.ExplosionSourceType.TNT : World.ExplosionSourceType.NONE);
	}

	private static final ExplosionBehavior BEHAVIOR = new ExplosionBehavior() {
		@Override
		public boolean canDestroyBlock(Explosion explosion, BlockView world, BlockPos pos, BlockState state, float power) {
			if (world instanceof ServerWorld server && isProtected(server, pos)) {
				return false;
			}
			if (world instanceof ServerWorld server) {
				record(server, pos, state);
			}
			return true;
		}
	};

	private Destruction() {
	}
}
