package com.armageddon.event.events;

import com.armageddon.destruction.Destruction;
import com.armageddon.destruction.city.BlockQueue;
import com.armageddon.destruction.world.TerrainJob;
import com.armageddon.event.Kit;
import com.armageddon.network.Vfx;
import com.armageddon.registry.ModSounds;
import com.armageddon.util.CurioShapes;
import com.armageddon.util.CurioShapes.Bell;
import com.armageddon.util.CurioShapes.Comet;
import com.armageddon.util.CurioShapes.Domino;
import com.armageddon.util.CurioShapes.Gears;
import com.armageddon.util.CurioShapes.Hive;
import com.armageddon.util.CurioShapes.Hourglass;
import com.armageddon.util.CurioShapes.Origami;
import com.armageddon.util.CurioShapes.Quick;
import com.armageddon.util.CurioShapes.Requiem;
import com.armageddon.util.CurioShapes.Rust;
import com.armageddon.util.CurioShapes.Spore;
import com.armageddon.util.CurioShapes.Stars;
import com.armageddon.util.FossilShapes;
import com.armageddon.vfx.VfxIds;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.DyeColor;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleBiFunction;

/**
 * The curiosities: twelve bombs that each undo the world in a way of their own. Five MYTHIC - ORIGAMI (the land folded
 * like paper), the GREAT BELL (the ground rung like a bell), RUST BLOOM (corroded to dust), the HOURGLASS (buried in
 * sand, then drunk back up) and QUICKSILVER (silvered by mercury). Five CELESTIAL - the STAR CHART (a constellation
 * falls), SPOREFALL (a fungal bloom), the GRAZING COMET (a furrow of ice), the HIVE QUEEN (sealed in honeycomb) and the
 * GEARSTORM (ground in a machine). Two CITY DESTRUCTION - the DOMINO EFFECT (every building knocked over in a chain)
 * and the GLASS REQUIEM (the city turned to glass and sung apart).
 */
public final class CurioEvents {
	private CurioEvents() {
	}

	/** Effect ids for {@link com.armageddon.network.FxType#NEW_FX} (client: CurioFx). */
	public static final int FX_ORIGAMI = 76, FX_BELL = 77, FX_RUST = 78, FX_HOURGLASS = 79, FX_QUICK = 80, FX_STARS = 81, FX_SPORE = 82, FX_COMET = 83,
			FX_QUEEN = 84, FX_GEARS = 85, FX_FINGER = 86, FX_CHOIR = 87;

	private static final int SET = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
	private static final Vec3d UP = new Vec3d(0, 1, 0);

	static double[] local(PlasmaEvents.PlasmaBase e, double x, double z) {
		return FossilEvents2.local(e.base, e.heading, x, z);
	}

	/**
	 * Every column within {@code radius} of the bomb, keyed by {@code key} of its heading-frame coordinates (forward,
	 * right); a NaN key leaves the column out.
	 */
	static TerrainJob area(PlasmaEvents.PlasmaBase e, double radius, ToDoubleBiFunction<Double, Double> key, TerrainJob.Painter painter) {
		int r = MathHelper.ceil(radius);
		int cx = MathHelper.floor(e.base.x), cz = MathHelper.floor(e.base.z);
		List<Long> cols = new ArrayList<>();
		List<Float> keys = new ArrayList<>();
		for (int dx = -r; dx <= r; dx++) {
			for (int dz = -r; dz <= r; dz++) {
				if (dx * dx + dz * dz > radius * radius) {
					continue;
				}
				double[] l = local(e, cx + dx + 0.5, cz + dz + 0.5);
				double k = key.applyAsDouble(l[0], l[1]);
				if (!Double.isNaN(k)) {
					cols.add(BlockPos.asLong(cx + dx, 0, cz + dz));
					keys.add((float) k);
				}
			}
		}
		long[] c = new long[cols.size()];
		float[] k = new float[cols.size()];
		for (int i = 0; i < c.length; i++) {
			c[i] = cols.get(i);
			k[i] = keys.get(i);
		}
		return new TerrainJob(e.w(), c, k, painter);
	}

	static boolean alive(LivingEntity e) {
		return e.isAlive() && !Kit.creativeOrSpectator(e);
	}

	static void effect(LivingEntity e, net.minecraft.registry.entry.RegistryEntry<net.minecraft.entity.effect.StatusEffect> type, int ticks, int level) {
		e.addStatusEffect(new StatusEffectInstance(type, ticks, level));
	}

	/** Anything that is not the land itself: trees, plants, buildings - what stands on the ground. */
	static boolean standing(BlockState s) {
		return !s.isAir() && s.getFluidState().isEmpty();
	}

	// ====================================================================== ORIGAMI

	/**
	 * ORIGAMI. Three creases of white light are drawn across the land in a triangle round the bomb. Along each the
	 * outer strip peels up off the world - showing only blank paper underneath - turns over and comes down upside down
	 * on the land inside the crease, grass underneath and stone on top. Whatever stood on it goes up as paper cranes.
	 */
	public static class OrigamiBomb extends PlasmaEvents.PlasmaBase {
		/** A peeled column: where it lands and what it was, top first. */
		private record Peel(int x, int z, BlockState[] stack) {
		}

		private final TerrainJob[] peel = new TerrainJob[Origami.FOLDS];
		private final List<List<Peel>> folded = new ArrayList<>();
		private final int[] laid = new int[Origami.FOLDS];

		@Override
		public boolean tick() {
			int t = age();
			if (t == 0) {
				start("origami");
				for (int k = 0; k < Origami.FOLDS; k++) {
					folded.add(new ArrayList<>());
				}
				Vfx.newFx(world, CurioEvents.FX_ORIGAMI, base, heading, 1.0F, 0xFFFFFF, 0, 0, Origami.END);
				Kit.sound(world, base, SoundEvents.ITEM_BOOK_PAGE_TURN, 64.0F, 0.5F);
			}
			if (t == Origami.CREASE) {
				Kit.sound(world, base, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 128.0F, 0.6F);
			}
			for (int k = 0; k < Origami.FOLDS; k++) {
				final int fold = k;
				if (t == Origami.begin(k)) {
					Kit.sound(world, base, SoundEvents.ITEM_BOOK_PAGE_TURN, 256.0F, 0.3F);
					Kit.sound(world, base, ModSounds.NUKE_RUMBLE, 192.0F, 0.6F);
					Vfx.shake(world, base, 200, 0.8F);
					if (Destruction.enabled(world)) {
						double[] ax = Origami.axes(k);
						peel[k] = area(this, Origami.L + Origami.W + 16, (f, r) -> {
							double along = f * ax[0] + r * ax[1], across = f * ax[2] + r * ax[3] - Origami.offset(fold);
							return Math.abs(along) <= Origami.L && across > 0 && across <= Origami.W ? across : Double.NaN;
						}, c -> peel(c, fold));
					}
					fling(k);
				}
				if (peel[k] != null) {
					peel[k].step(2500);
				}
				if (t == Origami.landed(k)) {
					landed(k);
				}
				if (t >= Origami.landed(k)) {
					lay(k);
				}
			}
			drain();
			boolean done = t >= Origami.END;
			for (int k = 0; k < Origami.FOLDS; k++) {
				done &= TerrainJob.finished(peel[k], t >= Origami.END) && (folded.get(k).isEmpty() || laid[k] >= folded.get(k).size());
			}
			return done;
		}

		/** Peels a column of the outer strip: remembers it, clears it to blank paper, lets what stood on it go. */
		private void peel(TerrainJob.Column c, int k) {
			double[] l = local(this, c.x + 0.5, c.z + 0.5);
			double[] ax = Origami.axes(k);
			double along = l[0] * ax[0] + l[1] * ax[1], across = l[0] * ax[2] + l[1] * ax[3] - Origami.offset(k);
			int surf = FossilEvents2.groundY(c);
			int depth = (int) Origami.DEPTH;
			BlockState[] stack = new BlockState[depth];
			for (int i = 0; i < depth; i++) {
				stack[i] = c.get(surf - i);
			}
			// The mirror point across the crease, where it comes down.
			double tf = along * ax[0] + (Origami.offset(k) - across) * ax[2], tr = along * ax[1] + (Origami.offset(k) - across) * ax[3];
			Vec3d target = at(tf, 0, tr);
			folded.get(k).add(new Peel(MathHelper.floor(target.x), MathHelper.floor(target.z), stack));
			for (int y = Math.min(c.top(), surf + 30); y > surf - depth; y--) {
				if (!c.get(y).isAir()) {
					c.set(y, Blocks.AIR.getDefaultState());
				}
			}
			// Underneath the land there is only paper; the crease itself is scored into it.
			c.set(surf - depth, (across < 1.2 ? Blocks.LIGHT_GRAY_CONCRETE : Blocks.WHITE_CONCRETE).getDefaultState());
		}

		/** Everything standing on the strip is thrown over the crease with it. */
		private void fling(int k) {
			double[] ax = Origami.axes(k);
			for (LivingEntity e : Kit.living(world, base, Origami.L + Origami.W + 16)) {
				double[] l = local(this, e.getX(), e.getZ());
				double across = l[0] * ax[2] + l[1] * ax[3] - Origami.offset(k);
				if (alive(e) && across > 0 && across <= Origami.W + 1) {
					Vec3d n = FossilShapes.frame(heading, ax[2], 0, ax[3]);
					Kit.velocity(e, n.multiply(-across * 2 / 22.0).add(0, 1.3, 0));
				}
			}
		}

		private void landed(int k) {
			double[] ax = Origami.axes(k);
			Kit.sound(world, base, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 192.0F, 0.6F);
			Kit.sound(world, base, SoundEvents.ITEM_BOOK_PUT, 256.0F, 0.4F);
			Vfx.shake(world, base, 300, 1.4F);
			for (int i = -2; i <= 2; i++) {
				double along = i * Origami.L * 0.4;
				Vec3d p = at(along * ax[0] + (Origami.offset(k) - Origami.W * 0.5) * ax[2], 0, along * ax[1] + (Origami.offset(k) - Origami.W * 0.5) * ax[3]);
				Vec3d g = ground(p.x, p.z);
				Vfx.play(world, VfxIds.ORIGAMI_FOLD, g, FossilShapes.frame(heading, ax[0], 0, ax[1]), 1.0F, 0);
				Vfx.play(world, VfxIds.ORIGAMI_CRANES, g.add(0, 2, 0), 1.0F);
			}
			for (LivingEntity e : Kit.living(world, base, Origami.L + Origami.W)) {
				double[] l = local(this, e.getX(), e.getZ());
				double across = l[0] * ax[2] + l[1] * ax[3] - Origami.offset(k);
				if (alive(e) && across < 0 && across > -Origami.W) {
					e.damage(world.getDamageSources().fallingBlock(null), 10.0F);
				}
			}
		}

		/** Lays the peeled land down over the crease, upside down: its surface underneath, its stone on top. */
		private void lay(int k) {
			List<Peel> list = folded.get(k);
			int budget = 260;
			while (laid[k] < list.size() && budget-- > 0) {
				Peel p = list.get(laid[k]++);
				int y0 = Destruction.topY(world, Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, p.x, p.z);
				for (int i = 0; i < p.stack.length; i++) {
					BlockState s = p.stack[i];
					if (s.isAir() || !s.getFluidState().isEmpty()) {
						s = Blocks.DIRT.getDefaultState();
					}
					q().add(p.x, y0 + i, p.z, s, BlockQueue.ANY);
				}
			}
		}
	}

	// ====================================================================== GREAT BELL

	/**
	 * GREAT BELL. A bronze bell as big as a house comes down out of the clouds on its chain and hangs over the land. It
	 * tolls three times; each toll rolls out across the ground as a ring of sound, shattering glass and stripping trees,
	 * knocking everything flat - and the ground rings with it, set in frozen ripples. On the last toll the bell cracks,
	 * drops, and stays where it lands, half buried, a crack down its side.
	 */
	public static class GreatBell extends PlasmaEvents.PlasmaBase {
		private final TerrainJob[] rings = new TerrainJob[Bell.TOLLS.length];
		private final List<Set<Integer>> rung = new ArrayList<>();

		@Override
		public boolean tick() {
			int t = age();
			if (t == 0) {
				start("great_bell");
				for (int k = 0; k < Bell.TOLLS.length; k++) {
					rung.add(new HashSet<>());
				}
				Vfx.newFx(world, CurioEvents.FX_BELL, base, heading, 1.0F, 0xC08040, 0, 0, Bell.END);
				Kit.sound(world, base, SoundEvents.BLOCK_CHAIN_PLACE, 128.0F, 0.4F);
			}
			if (t > 0 && t < Bell.DESCEND && t % 14 == 0) {
				Kit.sound(world, base.add(0, Bell.y(t), 0), SoundEvents.BLOCK_CHAIN_STEP, 128.0F, 0.3F);
			}
			for (int k = 0; k < Bell.TOLLS.length; k++) {
				final int toll = k;
				int t0 = Bell.TOLLS[k];
				if (t == t0) {
					Vec3d mouth = base.add(0, Bell.HOVER, 0);
					Kit.sound(world, mouth, SoundEvents.BLOCK_BELL_USE, 512.0F, 0.5F - k * 0.05F);
					Kit.sound(world, mouth, SoundEvents.BLOCK_BELL_RESONATE, 512.0F, 0.5F);
					Kit.sound(world, base, ModSounds.NUKE_RUMBLE, 256.0F, 0.7F);
					Vfx.play(world, VfxIds.BELL_TOLL, mouth, 1.0F);
					Vfx.shake(world, base, 400, 1.2F + k * 0.4F);
					if (Destruction.enabled(world)) {
						rings[k] = TerrainJob.disc(world, base, Bell.R, c -> ring(c, toll));
						rings[k].limit = 0;
					}
				}
				if (rings[k] != null) {
					rings[k].limit = Bell.ring(k, t);
					rings[k].step(3000);
				}
				if (t >= t0 && Bell.ring(k, t) < Bell.R + 4) {
					double front = Bell.ring(k, t);
					for (LivingEntity e : Kit.living(world, base, front + 1)) {
						double d = Math.hypot(e.getX() - base.x, e.getZ() - base.z);
						if (alive(e) && d > front - 4 && rung.get(k).add(e.getId())) {
							Vec3d out = new Vec3d(e.getX() - base.x, 0, e.getZ() - base.z).normalize();
							Kit.velocity(e, out.multiply(1.1).add(0, 0.6, 0));
							e.damage(world.getDamageSources().magic(), 3.0F + k * 2);
							effect(e, StatusEffects.NAUSEA, 160, 0);
							effect(e, StatusEffects.SLOWNESS, 80, 1);
						}
					}
				}
			}
			if (t == Bell.FALL) {
				Vec3d mouth = base.add(0, Bell.HOVER, 0);
				Kit.sound(world, mouth, SoundEvents.BLOCK_COPPER_BREAK, 512.0F, 0.3F);
				Kit.sound(world, mouth, SoundEvents.BLOCK_ANVIL_BREAK, 512.0F, 0.4F);
				Kit.sound(world, mouth, SoundEvents.BLOCK_CHAIN_BREAK, 256.0F, 0.4F);
			}
			if (t == Bell.LAND) {
				land();
			}
			drain();
			boolean done = t >= Bell.END;
			for (TerrainJob j : rings) {
				done &= TerrainJob.finished(j, t >= Bell.END);
			}
			return done;
		}

		/** The ring passing a column: glass and leaves shattered off, plants gone, the ground left in a ridge or a trough. */
		private void ring(TerrainJob.Column c, int k) {
			int surf = FossilEvents2.groundY(c);
			for (int y = Math.min(c.top(), surf + 30); y > surf; y--) {
				BlockState s = c.get(y);
				if (s.isIn(BlockTags.LEAVES) || FossilEvents2.plant(s) || s.isIn(BlockTags.IMPERMEABLE) || s.isOf(Blocks.GLASS_PANE)) {
					c.set(y, Blocks.AIR.getDefaultState());
				}
			}
			double r = Math.hypot(c.x + 0.5 - base.x, c.z + 0.5 - base.z);
			int ripple = Bell.ripple(k, r);
			BlockState top = c.get(surf);
			if (!FossilEvents2.earth(top)) {
				return;
			}
			if (ripple > 0) {
				c.set(surf + 1, top);
				c.set(surf, (top.isOf(Blocks.GRASS_BLOCK) ? Blocks.DIRT : top.getBlock()).getDefaultState());
			} else if (ripple < 0) {
				BlockState below = c.get(surf - 1);
				c.set(surf, Blocks.AIR.getDefaultState());
				if (below.isOf(Blocks.DIRT) && top.isOf(Blocks.GRASS_BLOCK)) {
					c.set(surf - 1, Blocks.GRASS_BLOCK.getDefaultState());
				}
			}
		}

		/** The bell comes down: a crater, a shock - and the bell itself, half sunk in the ground, cracked down one side. */
		private void land() {
			Kit.sound(world, base, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 512.0F, 0.4F);
			Kit.sound(world, base, SoundEvents.BLOCK_BELL_USE, 512.0F, 0.35F);
			Kit.sound(world, base, SoundEvents.BLOCK_ANVIL_LAND, 512.0F, 0.3F);
			Vfx.play(world, VfxIds.BELL_LAND, base, 1.0F);
			Vfx.shake(world, base, 500, 2.6F);
			PlasmaEvents.blast(this, base, 20, 26.0F, 1.6, 0);
			if (!Destruction.enabled(world)) {
				return;
			}
			int bx = MathHelper.floor(base.x), bz = MathHelper.floor(base.z), by = MathHelper.floor(base.y) - 5;
			int R = (int) Math.ceil(Bell.MOUTH + 1);
			double crack = FossilShapes.hash(bx, bz) * MathHelper.TAU;
			for (int h = 0; h <= Bell.HEIGHT + 2; h++) {
				double prof = Bell.profile(h);
				for (int dx = -R - 1; dx <= R + 1; dx++) {
					for (int dz = -R - 1; dz <= R + 1; dz++) {
						double rr = Math.sqrt(dx * dx + dz * dz);
						BlockPos p = new BlockPos(bx + dx, by + h, bz + dz);
						double ang = Math.atan2(dz, dx);
						boolean cracked = h > 2 && h < Bell.HEIGHT - 1 && Math.abs(MathHelper.wrapDegrees((ang - crack) * MathHelper.DEGREES_PER_RADIAN)) < 5
								+ (Bell.HEIGHT - h) * 0.4;
						if (h > Bell.HEIGHT) {
							// The crown loop on top.
							if (Math.abs(dz) <= 0 && Math.abs(rr - 2.5) < 0.8) {
								q().add(p, Blocks.WAXED_CUT_COPPER.getDefaultState(), BlockQueue.ANY);
							}
							continue;
						}
						if (h == (int) Bell.HEIGHT && rr <= prof) {
							q().add(p, Blocks.WAXED_COPPER_BLOCK.getDefaultState(), BlockQueue.ANY);
						} else if (rr <= prof && rr > prof - 1.4 && !cracked) {
							BlockState s = h < 1 ? Blocks.GOLD_BLOCK.getDefaultState()
									: (h == 4 || h == 9 ? Blocks.WAXED_EXPOSED_CUT_COPPER : FossilShapes.hash(p.getX() * 7 + h, p.getZ()) < 0.25
									? Blocks.WAXED_WEATHERED_COPPER : Blocks.WAXED_CUT_COPPER).getDefaultState();
							q().add(p, s, BlockQueue.ANY);
						} else if (rr <= prof + 2 && (rr <= prof - 1.4 || cracked)) {
							q().add(p, Blocks.AIR.getDefaultState(), BlockQueue.NOT_AIR);
						}
					}
				}
			}
			// A ring of earth heaved up round the lip where it drove into the ground.
			Kit.ringCrack(world, base, Bell.MOUTH + 3, 2, Blocks.COARSE_DIRT.getDefaultState(), 0.6F);
		}
	}

	// ====================================================================== RUST BLOOM

	/**
	 * RUST BLOOM. Veins of glowing corrosion branch out across the ground from the bomb like a crack running through
	 * glass, rotting what they touch to rust. Then the rust blooms out between them until all the land for sixty blocks is
	 * rust - stone, earth, trees and walls, iron eaten away entirely - and then it all crumbles, falling in on itself into
	 * heaps of red dust.
	 */
	public static class RustBloom extends PlasmaEvents.PlasmaBase {
		private TerrainJob veins, bloom, crumble;
		/** For each column: distance to the nearest vein and how far along the veins that point is. */
		private final Map<Long, double[]> near = new HashMap<>();

		@Override
		public boolean tick() {
			int t = age();
			if (t == 0) {
				start("rust_bloom");
				Vfx.newFx(world, CurioEvents.FX_RUST, base, heading, 1.0F, 0xFF6A20, 0, 0, Rust.END);
				Kit.sound(world, base, SoundEvents.BLOCK_POINTED_DRIPSTONE_DRIP_LAVA, 64.0F, 0.5F);
				if (Destruction.enabled(world)) {
					veins = area(this, Rust.R + 3, (f, r) -> {
						double[] v = nearest(f, r);
						return v[0] < 1.7 ? v[1] : Double.NaN;
					}, this::vein);
					veins.limit = 0;
					bloom = area(this, Rust.R, (f, r) -> Math.hypot(f, r) * 0.7 + nearest(f, r)[0] * 1.4, this::rot);
					bloom.limit = 0;
				}
			}
			if (veins != null) {
				veins.limit = Rust.reach(t);
				veins.step(2500);
			}
			if (bloom != null) {
				bloom.limit = Rust.bloom(t);
				bloom.step(2500);
			}
			if (t > Rust.GROW && t < Rust.BLOOM_END && t % 3 == 0) {
				// Flakes lifting off the veins' growing tips.
				double reach = Rust.reach(t);
				for (double[] s : Rust.veins()) {
					if (s[5] > reach - 3 && s[5] <= reach && FossilShapes.hash((int) (s[0] * 7), (int) (s[1] * 7)) < 0.25) {
						Vec3d p = at(s[2], 0, s[3]);
						Vfx.play(world, VfxIds.RUST_FLAKES, ground(p.x, p.z), 1.0F);
					}
				}
				if (t % 15 == 0) {
					Kit.sound(world, base, SoundEvents.BLOCK_POINTED_DRIPSTONE_DRIP_LAVA_INTO_CAULDRON, 128.0F, 0.4F);
				}
			}
			if (t % 20 == 0 && t > Rust.GROW) {
				double r = Math.max(Rust.bloom(t), 8);
				for (LivingEntity e : Kit.living(world, base, r)) {
					if (alive(e)) {
						effect(e, StatusEffects.POISON, 60, 0);
						effect(e, StatusEffects.WEAKNESS, 100, 1);
						effect(e, StatusEffects.HUNGER, 100, 1);
					}
				}
			}
			if (t == Rust.CRUMBLE) {
				Kit.sound(world, base, SoundEvents.BLOCK_GRAVEL_BREAK, 256.0F, 0.4F);
				Kit.sound(world, base, ModSounds.NUKE_RUMBLE, 256.0F, 0.5F);
				Vfx.shake(world, base, 300, 1.4F);
				if (Destruction.enabled(world)) {
					crumble = TerrainJob.disc(world, base, Rust.R, this::crumble);
					crumble.limit = 0;
				}
			}
			if (crumble != null) {
				crumble.limit = Rust.R * CurioShapes.smooth((t - Rust.CRUMBLE) / 60.0);
				crumble.step(2500);
			}
			drain();
			return t >= Rust.END && TerrainJob.finished(veins, t >= Rust.END) && TerrainJob.finished(bloom, t >= Rust.END)
					&& TerrainJob.finished(crumble, t >= Rust.END);
		}

		/** {distance to the nearest vein, how far along the veins that point is}. */
		private double[] nearest(double f, double r) {
			long key = BlockPos.asLong(MathHelper.floor(f * 2), 0, MathHelper.floor(r * 2));
			return near.computeIfAbsent(key, k -> {
				double best = Double.MAX_VALUE, path = 0;
				for (double[] s : Rust.veins()) {
					double dx = s[2] - s[0], dz = s[3] - s[1];
					double l2 = dx * dx + dz * dz;
					double u = l2 < 1.0E-6 ? 0 : MathHelper.clamp(((f - s[0]) * dx + (r - s[1]) * dz) / l2, 0, 1);
					double d = Math.hypot(f - (s[0] + dx * u), r - (s[1] + dz * u));
					if (d < best) {
						best = d;
						path = s[4] + (s[5] - s[4]) * u;
					}
				}
				return new double[]{best, path};
			});
		}

		/** A vein: a seam of hot rust two deep, glowing where it runs thickest. */
		private void vein(TerrainJob.Column c) {
			double[] l = local(this, c.x + 0.5, c.z + 0.5);
			double d = nearest(l[0], l[1])[0];
			int surf = FossilEvents2.groundY(c);
			ElementEvents.sweep(c, surf);
			c.set(surf, (d < 0.7 ? Blocks.MAGMA_BLOCK : Blocks.ORANGE_TERRACOTTA).getDefaultState());
			c.set(surf - 1, (d < 1.0 ? Blocks.RED_TERRACOTTA : Blocks.TERRACOTTA).getDefaultState());
		}

		/** The bloom: the land and everything on it rotted to rust; iron eaten away. */
		private void rot(TerrainJob.Column c) {
			int surf = FossilEvents2.groundY(c);
			double n = c.noise(301);
			for (int y = Math.min(c.top(), surf + 40); y > surf - 3; y--) {
				BlockState s = c.get(y);
				if (s.isAir() || !s.getFluidState().isEmpty() || s.isOf(Blocks.MAGMA_BLOCK) || s.isOf(Blocks.ORANGE_TERRACOTTA)) {
					continue;
				}
				BlockState to = rusted(s, y > surf, n);
				if (to != s) {
					c.set(y, to);
				}
			}
		}

		private static BlockState rusted(BlockState s, boolean above, double n) {
			if (s.isOf(Blocks.IRON_BLOCK) || s.isOf(Blocks.IRON_BARS) || s.isIn(BlockTags.RAILS) || s.isOf(Blocks.IRON_DOOR) || s.isOf(Blocks.IRON_TRAPDOOR)
					|| s.isOf(Blocks.CHAIN) || s.isOf(Blocks.LANTERN) || s.isOf(Blocks.CAULDRON) || s.isIn(BlockTags.ANVIL)) {
				return Blocks.AIR.getDefaultState();
			}
			if (s.isIn(BlockTags.LEAVES) || FossilEvents2.plant(s)) {
				return above && n < 0.08 ? Blocks.DEAD_BUSH.getDefaultState() : Blocks.AIR.getDefaultState();
			}
			if (s.isIn(BlockTags.SAND)) {
				return Blocks.RED_SAND.getDefaultState();
			}
			if (!s.isOpaque()) {
				return s;
			}
			if (s.isIn(BlockTags.LOGS) || s.isIn(BlockTags.PLANKS)) {
				return (n < 0.5 ? Blocks.BROWN_TERRACOTTA : Blocks.STRIPPED_MANGROVE_LOG).getDefaultState();
			}
			if (s.isIn(BlockTags.DIRT) || s.isOf(Blocks.GRASS_BLOCK)) {
				return (n < 0.4 ? Blocks.COARSE_DIRT : n < 0.75 ? Blocks.RED_TERRACOTTA : Blocks.BROWN_TERRACOTTA).getDefaultState();
			}
			return (n < 0.35 ? Blocks.TERRACOTTA : n < 0.7 ? Blocks.BROWN_TERRACOTTA : Blocks.RED_TERRACOTTA).getDefaultState();
		}

		/** The crumbling: whatever stands on the rusted land falls in on itself, a heap of red dust where it stood. */
		private void crumble(TerrainJob.Column c) {
			int surf = FossilEvents2.groundY(c);
			int n = 0;
			for (int y = Math.min(c.top(), surf + 40); y > surf; y--) {
				if (standing(c.get(y))) {
					c.set(y, Blocks.AIR.getDefaultState());
					n++;
				}
			}
			int heap = (n + 1) / 2;
			for (int i = 1; i <= heap; i++) {
				c.set(surf + i, Blocks.RED_SAND.getDefaultState());
			}
			if (heap == 0 && c.noise(311) < 0.45 && c.get(surf).isOpaque()) {
				c.set(surf, Blocks.RED_SAND.getDefaultState());
			}
			if (n >= 6 && c.noise(313) < 0.05) {
				Vfx.play(world, VfxIds.RUST_CRUMBLE, new Vec3d(c.x + 0.5, surf + 1, c.z + 0.5), 1.0F);
			}
		}
	}

	// ====================================================================== HOURGLASS

	/**
	 * HOURGLASS. A great hourglass of glass and brass stands in the sky over the bomb and its sand pours down in a
	 * single stream, building a dune that buries the land - and everything on it - forty blocks across. Then it turns
	 * over, and the sand runs back up into it: the dune, and the land under the dune, drunk up in a spiral, leaving a
	 * deep round pit where it was.
	 */
	public static class HourglassBomb extends PlasmaEvents.PlasmaBase {
		private final Map<Long, Integer> ground = new HashMap<>();
		private TerrainJob dune, drink;

		@Override
		public boolean tick() {
			int t = age();
			if (t == 0) {
				start("hourglass");
				Vfx.newFx(world, CurioEvents.FX_HOURGLASS, base, heading, 1.0F, 0xE0C47E, 0, 0, Hourglass.END);
				Kit.sound(world, base, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, 128.0F, 0.5F);
			}
			if (t >= Hourglass.POUR && t <= Hourglass.POURED) {
				if (t % 4 == 0) {
					Vfx.play(world, VfxIds.SAND_POUR, base.add(0, Hourglass.dune(0, Hourglass.poured(t)), 0), 1.0F);
				}
				if (t % 8 == 0) {
					Kit.sound(world, base, SoundEvents.BLOCK_SAND_FALL, 128.0F, 0.6F);
				}
				if ((t - Hourglass.POUR) % 12 == 0 && Destruction.enabled(world)) {
					// Each pass fills the dune up to the height it has reached by now.
					double p = Hourglass.poured(t + 12);
					dune = TerrainJob.disc(world, base, Hourglass.DUNE_R, c -> fill(c, p));
				}
				for (LivingEntity e : Kit.living(world, base, Hourglass.DUNE_R * Math.sqrt(Hourglass.poured(t)) + 2)) {
					if (alive(e)) {
						effect(e, StatusEffects.SLOWNESS, 40, 2);
						if (t % 10 == 0) {
							effect(e, StatusEffects.BLINDNESS, 30, 0);
						}
					}
				}
			}
			if (dune != null) {
				dune.step(2500);
			}
			if (t == Hourglass.FLIP) {
				Kit.sound(world, base.add(0, Hourglass.SKY, 0), SoundEvents.BLOCK_PISTON_CONTRACT, 512.0F, 0.3F);
				Kit.sound(world, base, ModSounds.NUKE_RUMBLE, 256.0F, 0.4F);
			}
			if (t == Hourglass.DRINK) {
				Kit.sound(world, base, SoundEvents.BLOCK_BEACON_ACTIVATE, 256.0F, 0.4F);
				Vfx.shake(world, base, 300, 1.2F);
				if (Destruction.enabled(world)) {
					drink = TerrainJob.disc(world, base, Hourglass.PIT_R + 4, this::pit);
					drink.limit = 0;
				}
			}
			if (t >= Hourglass.DRINK && t < Hourglass.DRUNK) {
				double r = (Hourglass.PIT_R + 4) * Hourglass.drunk(t);
				if (drink != null) {
					drink.limit = r;
				}
				Vec3d neck = base.add(0, Hourglass.SKY - Hourglass.HALF + 2, 0);
				if (t % 3 == 0 && debris.held.size() < 120) {
					tear(base, Math.max(4, r), 6);
				}
				debris.steer(f -> {
					double d = Math.hypot(f.getX() - base.x, f.getZ() - base.z);
					Vec3d tangent = new Vec3d(-(f.getZ() - base.z), 0, f.getX() - base.x).normalize().multiply(Math.min(0.9, d * 0.06));
					Vec3d in = new Vec3d(base.x - f.getX(), 0, base.z - f.getZ()).multiply(0.03);
					return tangent.add(in).add(0, 0.7 + (f.getY() - base.y) * 0.006, 0);
				});
				debris.eat(f -> f.getY() > neck.y - 4);
				if (t % 5 == 0) {
					Vfx.play(world, VfxIds.SAND_RISE, base, 1.0F);
				}
				if (t % 10 == 0) {
					Kit.sound(world, base, SoundEvents.BLOCK_SAND_BREAK, 192.0F, 0.4F);
				}
				for (LivingEntity e : Kit.living(world, base, r + 2)) {
					if (alive(e)) {
						Kit.velocity(e, new Vec3d((base.x - e.getX()) * 0.04, 0.35, (base.z - e.getZ()) * 0.04));
					}
				}
			}
			if (t == Hourglass.DRUNK) {
				debris.eat(f -> true);
			}
			if (drink != null) {
				drink.step(2500);
			}
			debris.tick(world, 0xE0C47E, p -> impact(p, 0xE0C47E));
			drain();
			return t >= Hourglass.END && TerrainJob.finished(dune, true) && TerrainJob.finished(drink, t >= Hourglass.END) && debris.settled();
		}

		private int groundAt(TerrainJob.Column c) {
			return ground.computeIfAbsent(BlockPos.asLong(c.x, 0, c.z), k -> FossilEvents2.groundY(c));
		}

		/** The dune at a column: sand piled to the height it has reached, burying what stood there. */
		private void fill(TerrainJob.Column c, double p) {
			int g = groundAt(c);
			int h = (int) Math.round(Hourglass.dune(Math.hypot(c.x + 0.5 - base.x, c.z + 0.5 - base.z), p));
			for (int y = g + 1; y <= g + h; y++) {
				BlockState s = c.get(y);
				if (s.isAir() || FossilEvents2.plant(s) || s.isIn(BlockTags.LEAVES) || !s.getFluidState().isEmpty()) {
					c.set(y, (y == g + h && h > 2 ? Blocks.SAND : y < g + h - 3 ? Blocks.SANDSTONE : Blocks.SAND).getDefaultState());
				}
			}
		}

		/** The land drunk away: the dune, and a bowl of the ground under it, gone; smooth sandstone at the bottom. */
		private void pit(TerrainJob.Column c) {
			double r = Math.hypot(c.x + 0.5 - base.x, c.z + 0.5 - base.z);
			int g = groundAt(c);
			double u = Math.min(1, r / Hourglass.PIT_R);
			int bottom = g - (int) Math.round(Hourglass.PIT_D * (1 - u * u));
			for (int y = Math.min(c.top(), g + (int) Hourglass.DUNE_H + 4); y > bottom; y--) {
				if (!c.get(y).isAir()) {
					c.set(y, Blocks.AIR.getDefaultState());
				}
			}
			if (r < Hourglass.PIT_R) {
				c.set(bottom, Blocks.SMOOTH_SANDSTONE.getDefaultState());
			}
		}
	}

	// ====================================================================== QUICKSILVER

	/**
	 * QUICKSILVER. Beads of mercury rain out of a clear sky and everything they hit turns to mirror. They run together
	 * and climb into a trembling sphere of liquid metal over the bomb, which drinks up the land under it, shudders - and
	 * bursts: a ring wave of quicksilver rolls out for seventy blocks and silvers everything it passes, trees and all.
	 */
	public static class Quicksilver extends PlasmaEvents.PlasmaBase {
		private TerrainJob bowl, wave;
		private final Set<Integer> hit = new HashSet<>();

		@Override
		public boolean tick() {
			int t = age();
			if (t == 0) {
				start("quicksilver");
				Vfx.newFx(world, CurioEvents.FX_QUICK, base, heading, 1.0F, 0xD8DEE6, 0, 0, Quick.END);
				Kit.sound(world, base, SoundEvents.WEATHER_RAIN_ABOVE, 128.0F, 1.6F);
			}
			if (t < Quick.RAINED) {
				if (t % 25 == 0) {
					Vfx.play(world, VfxIds.QUICK_RAIN, base, 1.0F);
				}
				for (int i = 0; i < 18; i++) {
					double a = world.random.nextDouble() * MathHelper.TAU, d = Math.sqrt(world.random.nextDouble()) * Quick.R;
					Vec3d g = ground(base.x + Math.cos(a) * d, base.z + Math.sin(a) * d);
					if (i < 2) {
						Vfx.play(world, VfxIds.QUICK_SPLASH, g, 1.0F);
					}
					if (Destruction.enabled(world)) {
						silver(BlockPos.ofFloored(g).down(), world.random.nextDouble());
					}
				}
				if (t % 6 == 0) {
					Kit.sound(world, base, SoundEvents.BLOCK_POINTED_DRIPSTONE_DRIP_WATER, 128.0F, 0.6F);
				}
			}
			Vec3d core = base.add(0, Quick.Y, 0);
			if (t == Quick.GATHER) {
				Kit.sound(world, core, SoundEvents.BLOCK_BEACON_POWER_SELECT, 256.0F, 0.5F);
				if (Destruction.enabled(world)) {
					bowl = TerrainJob.disc(world, base, 11, this::bowl);
				}
			}
			if (bowl != null) {
				bowl.step(800);
			}
			if (t >= Quick.GATHER && t < Quick.BURST) {
				if (t % 4 == 0 && debris.held.size() < 80 && t < Quick.GATHERED) {
					tear(base, Quick.R * 0.6, 3);
				}
				debris.steer(f -> PlasmaEvents.PlasmaBase.toward(f.getPos(), core, 0.07, 1.4));
				debris.eat(f -> f.getPos().distanceTo(core) < Quick.radius(t) + 1);
				for (LivingEntity e : Kit.living(world, core, 30)) {
					if (alive(e)) {
						Kit.push(e, core.subtract(e.getPos()).normalize().multiply(0.06));
						if (t % 20 == 0) {
							effect(e, StatusEffects.NAUSEA, 120, 0);
						}
					}
				}
				if (t > Quick.GATHERED && t % 6 == 0) {
					Kit.sound(world, core, SoundEvents.BLOCK_HONEY_BLOCK_SLIDE, 192.0F, 0.4F);
				}
			}
			if (t == Quick.BURST) {
				debris.eat(f -> true);
				Kit.sound(world, core, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 512.0F, 0.6F);
				Kit.sound(world, core, SoundEvents.ITEM_BUCKET_EMPTY, 512.0F, 0.4F);
				Vfx.play(world, VfxIds.QUICK_BURST, core, 1.0F);
				Vfx.shake(world, base, 500, 2.2F);
				if (Destruction.enabled(world)) {
					wave = TerrainJob.disc(world, base, Quick.WAVE_R, this::coat);
					wave.limit = 0;
				}
			}
			if (wave != null) {
				wave.limit = Quick.wave(t);
				wave.step(3000);
			}
			if (t >= Quick.BURST && Quick.wave(t) < Quick.WAVE_R) {
				double front = Quick.wave(t);
				for (LivingEntity e : Kit.living(world, base, front + 1)) {
					double d = Math.hypot(e.getX() - base.x, e.getZ() - base.z);
					if (alive(e) && d > front - 4 && hit.add(e.getId())) {
						Kit.velocity(e, new Vec3d(e.getX() - base.x, 0, e.getZ() - base.z).normalize().multiply(1.2).add(0, 0.8, 0));
						e.damage(world.getDamageSources().magic(), 8.0F);
						effect(e, StatusEffects.POISON, 120, 1);
						effect(e, StatusEffects.SLOWNESS, 120, 1);
					}
				}
			}
			debris.tick(world, 0xD8DEE6, p -> impact(p, 0xD8DEE6));
			drain();
			return t >= Quick.END && TerrainJob.finished(bowl, true) && TerrainJob.finished(wave, t >= Quick.END) && debris.settled();
		}

		private static BlockState silvered(double n) {
			return (n < 0.4 ? Blocks.IRON_BLOCK : n < 0.8 ? Blocks.LIGHT_GRAY_CONCRETE : Blocks.WHITE_CONCRETE).getDefaultState();
		}

		/** A bead lands: the block it hit turns to mirror. */
		private void silver(BlockPos p, double n) {
			BlockState s = world.getBlockState(p);
			if (s.isIn(BlockTags.LEAVES)) {
				Destruction.set(world, p, Blocks.LIGHT_GRAY_STAINED_GLASS.getDefaultState(), SET);
			} else if (s.isOpaque() && !s.isAir()) {
				Destruction.set(world, p, silvered(n), SET);
			}
		}

		/** Under the sphere: the land drunk up into it, a mirrored bowl left. */
		private void bowl(TerrainJob.Column c) {
			double r = Math.hypot(c.x + 0.5 - base.x, c.z + 0.5 - base.z);
			int surf = FossilEvents2.groundY(c);
			int bottom = surf - (int) Math.round(8 * Math.sqrt(Math.max(0, 1 - (r / 11) * (r / 11))));
			for (int y = Math.min(c.top(), surf + 30); y > bottom; y--) {
				if (!c.get(y).isAir()) {
					c.set(y, Blocks.AIR.getDefaultState());
				}
			}
			c.set(bottom, Blocks.IRON_BLOCK.getDefaultState());
		}

		/** The wave passing: the land and everything standing on it coated in quicksilver. */
		private void coat(TerrainJob.Column c) {
			int surf = FossilEvents2.groundY(c);
			double n = c.noise(401);
			for (int y = Math.min(c.top(), surf + 30); y >= surf; y--) {
				BlockState s = c.get(y);
				if (s.isAir() || !s.getFluidState().isEmpty()) {
					continue;
				}
				if (s.isIn(BlockTags.LEAVES)) {
					c.set(y, Blocks.LIGHT_GRAY_STAINED_GLASS.getDefaultState());
				} else if (FossilEvents2.plant(s)) {
					c.set(y, Blocks.AIR.getDefaultState());
				} else if (s.isOpaque()) {
					c.set(y, silvered((n + y * 0.13) % 1.0));
				}
			}
		}
	}

	// ====================================================================== STAR CHART

	/**
	 * STAR CHART. Night comes down in the middle of the day. Twelve stars light up over the land and lines of light join
	 * them into an archer; the archer draws and looses an arrow of starlight that strikes the bomb in a pillar of light.
	 * Then the stars themselves fall, one after another, striking the land in the archer's shape - and each line of the
	 * figure is burned into the ground between them, a constellation of glowing scars sixty blocks across.
	 */
	public static class StarChart extends PlasmaEvents.PlasmaBase {
		private final boolean[] fallen = new boolean[Stars.STAR.length];
		private final boolean[] drawn = new boolean[Stars.LINE.length];

		@Override
		public boolean tick() {
			int t = age();
			if (t == 0) {
				start("star_chart");
				Vfx.newFx(world, CurioEvents.FX_STARS, base, heading, 1.0F, 0xD8E8FF, 0, 0, Stars.END);
				Vfx.skyTint(world, base, 100000, 0x060A24, 1.0F);
				Kit.sound(world, base, SoundEvents.BLOCK_BEACON_AMBIENT, 128.0F, 0.6F);
			}
			if (t == Stars.LIT || t == Stars.LINES) {
				Kit.sound(world, base, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 512.0F, t == Stars.LIT ? 1.2F : 0.8F);
			}
			if (t > 0 && t < Stars.FALL && t % 40 == 0) {
				Vfx.skyTint(world, base, 100000, 0x060A24, 1.0F);
			}
			if (t == Stars.LOOSE) {
				Kit.sound(world, base.add(FossilShapes.frame(heading, Stars.AHEAD, Stars.HIGH, 0)), SoundEvents.ENTITY_ARROW_SHOOT, 512.0F, 0.3F);
			}
			if (t == Stars.HIT) {
				arrow();
			}
			for (int i = 0; i < Stars.STAR.length; i++) {
				if (!fallen[i] && t == Stars.falls(i)) {
					fallen[i] = true;
					strike(i);
				}
			}
			for (int k = 0; k < Stars.LINE.length; k++) {
				int a = Stars.LINE[k][0], b = Stars.LINE[k][1];
				if (!drawn[k] && fallen[a] && fallen[b] && t >= Math.max(Stars.falls(a), Stars.falls(b)) + 4) {
					drawn[k] = true;
					scar(a, b);
				}
			}
			drain();
			return t >= Stars.END;
		}

		private Vec3d landing(int i) {
			Vec3d g = Stars.ground(i);
			Vec3d p = at(g.x, 0, g.z);
			return ground(p.x, p.z);
		}

		/** The arrow strikes: a shaft of light driven into the ground, eight scars of light running off it. */
		private void arrow() {
			Kit.sound(world, base, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 512.0F, 0.4F);
			Kit.sound(world, base, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 512.0F, 0.5F);
			Vfx.play(world, VfxIds.CHART_ARROW, base, 1.0F);
			Vfx.shake(world, base, 400, 2.0F);
			PlasmaEvents.blast(this, base, 14, 20.0F, 1.4, 0);
			if (!Destruction.enabled(world)) {
				return;
			}
			Kit.sphere(world, BlockPos.ofFloored(base.add(0, -2, 0)), 6, Blocks.AIR.getDefaultState());
			for (int y = 0; y < 14; y++) {
				Destruction.set(world, BlockPos.ofFloored(base.add(0, -8 - y, 0)), y == 13 ? Blocks.SEA_LANTERN.getDefaultState() : Blocks.AIR.getDefaultState(), SET);
			}
			for (int k = 0; k < 8; k++) {
				double a = k * Math.PI / 4;
				Kit.fissure(world, base.add(Math.cos(a) * 6, 0, Math.sin(a) * 6), new Vec3d(Math.cos(a), 0, Math.sin(a)), 10 + (k % 2) * 8, 1, 1,
						Blocks.SEA_LANTERN.getDefaultState());
			}
		}

		/** A star strikes the land: a crater with the star's light set in the bottom of it. */
		private void strike(int i) {
			Vec3d p = landing(i);
			Kit.sound(world, p, SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST_FAR, 512.0F, 0.6F);
			Kit.sound(world, p, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 256.0F, 0.8F);
			Vfx.play(world, VfxIds.CHART_IMPACT, p, 1.0F);
			Vfx.shake(world, p, 200, 1.2F);
			PlasmaEvents.blast(this, p, 9, 14.0F, 1.0, 0);
			if (Destruction.enabled(world)) {
				Kit.sphere(world, BlockPos.ofFloored(p.add(0, -1.5, 0)), Stars.CRATER, Blocks.AIR.getDefaultState());
				BlockPos bottom = BlockPos.ofFloored(p.add(0, -Stars.CRATER - 1.5, 0));
				Destruction.set(world, bottom, Blocks.GLOWSTONE.getDefaultState(), SET);
				Destruction.set(world, bottom.down(), Blocks.CRYING_OBSIDIAN.getDefaultState(), SET);
				Kit.ringCrack(world, p, Stars.CRATER + 1.5, 1, Blocks.OBSIDIAN.getDefaultState(), 0.4F);
			}
		}

		/** A line of the figure burned into the land between two fallen stars: a trench floored with light. */
		private void scar(int a, int b) {
			if (!Destruction.enabled(world)) {
				return;
			}
			Vec3d pa = landing(a), pb = landing(b);
			Vec3d d = new Vec3d(pb.x - pa.x, 0, pb.z - pa.z);
			double len = d.length() - Stars.CRATER * 2;
			if (len < 2) {
				return;
			}
			Vec3d dir = d.normalize();
			Kit.fissure(world, pa.add(dir.multiply(Stars.CRATER)), dir, (int) len, 1, 1, Blocks.SEA_LANTERN.getDefaultState());
			Kit.sound(world, pa.add(dir.multiply(len / 2)), SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, 256.0F, 1.4F);
		}
	}

	// ====================================================================== SPOREFALL

	/**
	 * SPOREFALL. The ground heaves and spores seep out of the cracks; a mushroom as tall as a tower bursts up out of
	 * the earth and spreads its cap, a ring of smaller ones round it, while the land for ninety blocks goes over to
	 * mycelium and the trees rot into fungus. Then the cap lets go: a glowing cloud of spores rolls out over everything
	 * and hangs there, choking whatever breathes.
	 */
	public static class Sporefall extends PlasmaEvents.PlasmaBase {
		private TerrainJob myc;
		private int built = -1, capStage, ringBuilt;

		@Override
		public boolean tick() {
			int t = age();
			if (t == 0) {
				start("sporefall");
				Vfx.newFx(world, CurioEvents.FX_SPORE, base, heading, 1.0F, 0x90F0A0, 0, 0, Spore.END);
				Kit.sound(world, base, ModSounds.NUKE_RUMBLE, 128.0F, 0.5F);
				Vfx.shake(world, base, 200, 0.8F);
			}
			if (t < Spore.STEM && t % 8 == 0) {
				for (int i = 0; i < 3; i++) {
					double a = world.random.nextDouble() * MathHelper.TAU, d = 6 + world.random.nextDouble() * 30;
					Vfx.play(world, VfxIds.SPORE_SEEP, ground(base.x + Math.cos(a) * d, base.z + Math.sin(a) * d), 1.0F);
				}
			}
			if (t == 10 && Destruction.enabled(world)) {
				Kit.ringCrack(world, base, 10, 2, Blocks.MYCELIUM.getDefaultState(), 0.6F);
			}
			if (t == Spore.MYC && Destruction.enabled(world)) {
				myc = TerrainJob.disc(world, base, Spore.R, this::rot);
				myc.limit = 0;
			}
			if (myc != null) {
				myc.limit = Spore.myc(t);
				myc.step(2500);
			}
			if (Destruction.enabled(world)) {
				grow(t);
			}
			if (t >= Spore.STEM && t < Spore.CAPPED && t % 10 == 0) {
				Kit.sound(world, base, SoundEvents.BLOCK_FUNGUS_PLACE, 256.0F, 0.3F);
				Kit.sound(world, base, SoundEvents.BLOCK_WOOD_PLACE, 256.0F, 0.3F);
				Vfx.shake(world, base, 200, 0.6F);
			}
			if (t == Spore.BURST) {
				Vec3d cap = base.add(0, Spore.STEM_H + 4, 0);
				Kit.sound(world, cap, SoundEvents.ENTITY_PUFFER_FISH_BLOW_UP, 512.0F, 0.3F);
				Kit.sound(world, cap, SoundEvents.BLOCK_FUNGUS_BREAK, 512.0F, 0.3F);
				Vfx.play(world, VfxIds.SPORE_BURST, cap, 1.0F);
				Vfx.skyTint(world, base, 2000, 0x2A5A40, 0.6F);
			}
			if (t >= Spore.BURST && t < Spore.DRIFT && t % 20 == 0) {
				for (LivingEntity e : Kit.living(world, base, Spore.R)) {
					if (alive(e)) {
						effect(e, StatusEffects.POISON, 80, 1);
						effect(e, StatusEffects.NAUSEA, 160, 0);
						effect(e, StatusEffects.SLOWNESS, 60, 1);
						if (t == Spore.BURST) {
							effect(e, StatusEffects.BLINDNESS, 80, 0);
						}
					}
				}
			}
			drain();
			return t >= Spore.END && TerrainJob.finished(myc, t >= Spore.END);
		}

		/** The great mushroom and its ring, built as they grow. */
		private void grow(int t) {
			int bx = MathHelper.floor(base.x), bz = MathHelper.floor(base.z), by = MathHelper.floor(base.y);
			int h = (int) Spore.stem(t);
			for (int y = built + 1; y <= h; y++) {
				double r = Spore.STEM_R * (1 + Math.max(0, 4 - y) * 0.18) + Math.sin(y * 0.3) * 0.3;
				int R = (int) Math.ceil(r);
				for (int dx = -R; dx <= R; dx++) {
					for (int dz = -R; dz <= R; dz++) {
						if (dx * dx + dz * dz <= r * r) {
							q().add(bx + dx, by + y, bz + dz, Blocks.MUSHROOM_STEM.getDefaultState(), BlockQueue.ANY);
						}
					}
				}
				built = y;
			}
			int stage = t >= Spore.CAPPED ? 3 : t >= Spore.CAP + 40 ? 2 : t >= Spore.CAP ? 1 : 0;
			if (stage > capStage) {
				capStage = stage;
				cap(bx, by + (int) Spore.STEM_H, bz, Spore.CAP_R * (0.45 + stage * 0.183), Spore.CAP_H * (0.5 + stage * 0.166), true);
				Kit.sound(world, base.add(0, Spore.STEM_H, 0), SoundEvents.BLOCK_SHROOMLIGHT_PLACE, 512.0F, 0.4F);
			}
			while (ringBuilt < 8 && t >= Spore.RING + ringBuilt * 11) {
				double[] m = Spore.small(ringBuilt);
				Vec3d p = ground(at(m[0], 0, m[1]).x, at(m[0], 0, m[1]).z);
				int sx = MathHelper.floor(p.x), sz = MathHelper.floor(p.z), sy = MathHelper.floor(p.y);
				for (int y = 0; y < m[2]; y++) {
					for (int dx = -1; dx <= 1; dx++) {
						for (int dz = -1; dz <= 1; dz++) {
							if (dx * dx + dz * dz <= 1) {
								q().add(sx + dx, sy + y, sz + dz, Blocks.MUSHROOM_STEM.getDefaultState(), BlockQueue.ANY);
							}
						}
					}
				}
				cap(sx, sy + (int) m[2], sz, m[3], m[3] * 0.45, false);
				Vfx.play(world, VfxIds.SPORE_SEEP, p, 1.0F);
				ringBuilt++;
			}
		}

		/** A mushroom cap: a dome, red or brown, with glowing gills under the big one. */
		private void cap(int x, int y, int z, double r, double h, boolean big) {
			int R = (int) Math.ceil(r);
			for (int dx = -R; dx <= R; dx++) {
				for (int dz = -R; dz <= R; dz++) {
					double rr = Math.sqrt(dx * dx + dz * dz);
					if (rr > r) {
						continue;
					}
					int top = (int) Math.round(h * Math.pow(Math.max(0, 1 - (rr / r) * (rr / r)), 0.6));
					BlockState skin = (big ? Blocks.RED_MUSHROOM_BLOCK : Blocks.BROWN_MUSHROOM_BLOCK).getDefaultState();
					q().add(x + dx, y + top, z + dz, skin, BlockQueue.ANY);
					if (top > 0) {
						q().add(x + dx, y + top - 1, z + dz, skin, BlockQueue.ANY);
					}
					if (big && rr > Spore.STEM_R + 1 && rr < r - 1.5 && ((dx + dz) & 1) == 0) {
						q().add(x + dx, y - 1, z + dz, Blocks.SHROOMLIGHT.getDefaultState(), BlockQueue.ANY);
					}
				}
			}
		}

		/** The land going over to fungus: mycelium, trees rotted to stem and cap, mushrooms where the flowers were. */
		private void rot(TerrainJob.Column c) {
			int surf = FossilEvents2.groundY(c);
			double n = c.noise(501);
			for (int y = Math.min(c.top(), surf + 30); y > surf; y--) {
				BlockState s = c.get(y);
				if (s.isIn(BlockTags.LOGS)) {
					c.set(y, Blocks.MUSHROOM_STEM.getDefaultState());
				} else if (s.isIn(BlockTags.LEAVES)) {
					c.set(y, (n < 0.55 ? Blocks.BROWN_MUSHROOM_BLOCK : Blocks.AIR).getDefaultState());
				} else if (FossilEvents2.plant(s) && !s.isAir()) {
					c.set(y, Blocks.AIR.getDefaultState());
				}
			}
			BlockState g = c.get(surf);
			if (g.isOf(Blocks.GRASS_BLOCK) || g.isIn(BlockTags.DIRT) || g.isOf(Blocks.PODZOL)) {
				c.set(surf, Blocks.MYCELIUM.getDefaultState());
				if (c.get(surf + 1).isAir() && n > 0.9) {
					c.set(surf + 1, (n > 0.95 ? Blocks.RED_MUSHROOM : Blocks.BROWN_MUSHROOM).getDefaultState());
				}
			}
		}
	}

	// ====================================================================== GRAZING COMET

	/**
	 * GRAZING COMET. A comet comes in low out of the sky, its tail across half the heavens, and skims the land: its head
	 * of dirty ice ploughs a furrow three hundred blocks long and lines it with ice, its tail freezes everything for thirty
	 * blocks either side, and whatever is in its way is thrown aside. At the end of its run it shatters, raising a ring of
	 * ice spikes round a crater.
	 */
	public static class GrazingComet extends PlasmaEvents.PlasmaBase {
		private TerrainJob furrow;
		private final Set<Integer> hit = new HashSet<>();

		@Override
		public boolean tick() {
			int t = age();
			if (t == 0) {
				start("grazing_comet");
				Vfx.newFx(world, CurioEvents.FX_COMET, base, heading, 1.0F, 0xC8F0FF, 0, 0, Comet.END);
				Vfx.skyTint(world, base, 100000, 0x2A4A70, 0.5F);
				Kit.sound(world, base, SoundEvents.ITEM_ELYTRA_FLYING, 256.0F, 0.4F);
			}
			if (t == Comet.GRAZE - 40) {
				Kit.sound(world, at(Comet.FROM, 20, 0), SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 512.0F, 0.4F);
			}
			if (t == Comet.GRAZE) {
				Kit.sound(world, at(Comet.FROM, 0, 0), SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 512.0F, 0.4F);
				if (Destruction.enabled(world)) {
					furrow = area(this, Math.max(-Comet.FROM, Comet.TO) + Comet.FROST, (f, r) -> f >= Comet.FROM - 4 && f <= Comet.TO + 2
							&& Math.abs(r) <= Comet.W + Comet.FROST ? f : Double.NaN, this::freeze);
					furrow.limit = Comet.FROM;
				}
			}
			if (t >= Comet.GRAZE && t <= Comet.SHATTER) {
				Vec3d h = Comet.head(t);
				Vec3d p = at(h.x, 0, h.z);
				Vec3d g = ground(p.x, p.z);
				if (furrow != null) {
					furrow.limit = h.x;
				}
				Vfx.play(world, VfxIds.COMET_PLOW, g, heading, 1.0F, 0);
				if (t % 3 == 0) {
					Kit.sound(world, g, SoundEvents.BLOCK_GLASS_BREAK, 256.0F, 0.4F);
					Kit.sound(world, g, ModSounds.NUKE_RUMBLE, 256.0F, 0.8F);
				}
				Vfx.shake(world, g, 200, 1.4F);
				for (LivingEntity e : Kit.living(world, g, Comet.W + 8)) {
					if (alive(e) && hit.add(e.getId())) {
						double[] l = local(this, e.getX(), e.getZ());
						double side = l[1] >= 0 ? 1 : -1;
						Kit.velocity(e, FossilShapes.frame(heading, 1.2, 1.1, side * 1.6));
						e.damage(world.getDamageSources().magic(), 14.0F);
						e.setFrozenTicks(400);
					}
				}
			}
			if (furrow != null) {
				furrow.step(3500);
			}
			if (t == Comet.SHATTER) {
				shatter();
			}
			if (t > Comet.GRAZE && t % 20 == 0) {
				for (LivingEntity e : Kit.living(world, base, 160)) {
					double[] l = local(this, e.getX(), e.getZ());
					if (alive(e) && Math.abs(l[1]) < Comet.W + Comet.FROST && l[0] < Comet.head(t).x && l[0] > Comet.FROM) {
						e.setFrozenTicks(Math.max(e.getFrozenTicks(), 240));
					}
				}
			}
			drain();
			return t >= Comet.END && TerrainJob.finished(furrow, t >= Comet.END);
		}

		/** A column under the comet's path: the furrow cut and lined with ice, or the land beside it frozen over. */
		private void freeze(TerrainJob.Column c) {
			double[] l = local(this, c.x + 0.5, c.z + 0.5);
			double side = Math.abs(l[1]);
			int surf = FossilEvents2.groundY(c);
			if (side <= Comet.W && l[0] >= Comet.FROM && l[0] <= Comet.TO) {
				int depth = (int) Math.round(6 * Math.sqrt(Math.max(0, 1 - (side / Comet.W) * (side / Comet.W)))) + 1;
				for (int y = Math.min(c.top(), surf + 30); y > surf - depth; y--) {
					if (!c.get(y).isAir()) {
						c.set(y, Blocks.AIR.getDefaultState());
					}
				}
				c.set(surf - depth, (side < 2.5 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE).getDefaultState());
				return;
			}
			if (side <= Comet.W + 2) {
				// The thrown-up lip of the furrow.
				c.set(surf + 1, Blocks.SNOW_BLOCK.getDefaultState());
				return;
			}
			double n = c.noise(601);
			for (int y = Math.min(c.top(), surf + 20); y >= surf - 1; y--) {
				BlockState s = c.get(y);
				if (s.isOf(Blocks.WATER)) {
					c.set(y, Blocks.ICE.getDefaultState());
				} else if (s.isIn(BlockTags.LEAVES)) {
					c.set(y, (n < 0.5 ? Blocks.SNOW_BLOCK : Blocks.POWDER_SNOW).getDefaultState());
				} else if (FossilEvents2.plant(s) && !s.isAir() && y > surf) {
					c.set(y, Blocks.AIR.getDefaultState());
				}
			}
			BlockState g = c.get(surf);
			if (g.isOf(Blocks.GRASS_BLOCK) || g.isIn(BlockTags.DIRT)) {
				c.set(surf, (side < Comet.W + 10 ? Blocks.SNOW_BLOCK : Blocks.GRASS_BLOCK).getDefaultState());
			}
			if (g.isOpaque() && c.get(surf + 1).isAir() && n > (side - Comet.W) / Comet.FROST * 0.8) {
				c.set(surf + 1, Blocks.SNOW.getDefaultState());
			}
		}

		/** The end of the run: the head shatters, a crater ringed with spikes of ice. */
		private void shatter() {
			Vec3d p = ground(at(Comet.TO, 0, 0).x, at(Comet.TO, 0, 0).z);
			Kit.sound(world, p, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 512.0F, 0.3F);
			Kit.sound(world, p, SoundEvents.BLOCK_GLASS_BREAK, 512.0F, 0.3F);
			Kit.sound(world, p, SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK, 512.0F, 0.4F);
			Vfx.play(world, VfxIds.COMET_SHATTER, p.add(0, 4, 0), 1.0F);
			Vfx.shake(world, p, 600, 3.0F);
			Vfx.flash(world, p, 0.8F, 400, 0xC8F0FF);
			PlasmaEvents.blast(this, p, 26, 30.0F, 2.0, 0);
			if (!Destruction.enabled(world)) {
				return;
			}
			Kit.sphere(world, BlockPos.ofFloored(p.add(0, -3, 0)), 12, Blocks.AIR.getDefaultState());
			for (int k = 0; k < 28; k++) {
				double a = k * MathHelper.TAU / 28 + FossilShapes.hash(k, 9) * 0.2, d = 13 + FossilShapes.hash(k, 11) * 6;
				int x = MathHelper.floor(p.x + Math.cos(a) * d), z = MathHelper.floor(p.z + Math.sin(a) * d);
				int y0 = Destruction.topY(world, Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
				int h = 3 + (int) (FossilShapes.hash(k, 13) * 9);
				for (int y = 0; y < h; y++) {
					q().add(x, y0 + y, z, (y < h - 2 ? Blocks.PACKED_ICE : Blocks.BLUE_ICE).getDefaultState(), BlockQueue.ANY);
					if (y < h / 2) {
						q().add(x + 1, y0 + y, z, Blocks.PACKED_ICE.getDefaultState(), BlockQueue.AIR_ONLY);
						q().add(x, y0 + y, z + 1, Blocks.PACKED_ICE.getDefaultState(), BlockQueue.AIR_ONLY);
					}
				}
			}
			for (int dx = -11; dx <= 11; dx++) {
				for (int dz = -11; dz <= 11; dz++) {
					if (dx * dx + dz * dz <= 121) {
						int x = MathHelper.floor(p.x) + dx, z = MathHelper.floor(p.z) + dz;
						int y0 = Destruction.topY(world, Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
						q().add(x, y0, z, Blocks.PACKED_ICE.getDefaultState(), BlockQueue.NOT_AIR);
					}
				}
			}
		}
	}

	// ====================================================================== HIVE QUEEN

	/**
	 * HIVE QUEEN. Honeycomb breaks up out of the ground: hexagonal walls of wax rise across the land in a widening
	 * lattice, honey pooling in the cells, so that everything is caught in a maze of comb. A swarm of golden light pours
	 * up out of it and gathers into a queen bee as big as a house, who hangs there humming - then dives, stings the land,
	 * and seals the heart of it under a dome of comb with royal jelly glowing inside.
	 */
	public static class HiveQueen extends PlasmaEvents.PlasmaBase {
		private TerrainJob comb;
		private boolean domed;

		@Override
		public boolean tick() {
			int t = age();
			if (t == 0) {
				start("hive_queen");
				Vfx.newFx(world, CurioEvents.FX_QUEEN, base, heading, 1.0F, 0xFFC830, 0, 0, Hive.END);
				Kit.sound(world, base, SoundEvents.BLOCK_BEEHIVE_WORK, 128.0F, 0.5F);
			}
			if (t == Hive.COMB && Destruction.enabled(world)) {
				comb = TerrainJob.disc(world, base, Hive.R, this::comb);
				comb.limit = 0;
			}
			if (comb != null) {
				comb.limit = Hive.front(t);
				comb.step(2500);
			}
			if (t > Hive.COMB && t < Hive.COMBED) {
				double front = Hive.front(t);
				if (t % 3 == 0) {
					double a = world.random.nextDouble() * MathHelper.TAU;
					Vfx.play(world, VfxIds.HIVE_RISE, ground(base.x + Math.cos(a) * front, base.z + Math.sin(a) * front), 1.0F);
				}
				if (t % 10 == 0) {
					Kit.sound(world, base, SoundEvents.BLOCK_HONEY_BLOCK_PLACE, 256.0F, 0.5F);
					Vfx.shake(world, base, 200, 0.6F);
				}
			}
			if (t >= Hive.SWARM && t < Hive.STING) {
				if (t % 6 == 0) {
					Kit.sound(world, base, SoundEvents.ENTITY_BEE_LOOP_AGGRESSIVE, 192.0F, 0.5F + (t - Hive.SWARM) * 0.003F);
				}
				if (t % 20 == 0) {
					for (LivingEntity e : Kit.living(world, base, Hive.R)) {
						if (alive(e)) {
							e.damage(world.getDamageSources().magic(), 1.0F);
							effect(e, StatusEffects.POISON, 60, 0);
							effect(e, StatusEffects.SLOWNESS, 40, 1);
						}
					}
				}
			}
			if (t == Hive.DIVE) {
				Kit.sound(world, base.add(0, Hive.HOVER, 0), SoundEvents.ENTITY_BEE_STING, 512.0F, 0.3F);
				Kit.sound(world, base.add(0, Hive.HOVER, 0), SoundEvents.ENTITY_PHANTOM_SWOOP, 512.0F, 0.4F);
			}
			if (t == Hive.STING) {
				Kit.sound(world, base, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 512.0F, 0.5F);
				Kit.sound(world, base, SoundEvents.ENTITY_BEE_STING, 512.0F, 0.2F);
				Vfx.play(world, VfxIds.HIVE_STING, base, 1.0F);
				Vfx.shake(world, base, 500, 2.4F);
				PlasmaEvents.blast(this, base, 24, 24.0F, 2.0, 0);
				if (Destruction.enabled(world) && !domed) {
					domed = true;
					dome();
				}
			}
			drain();
			return t >= Hive.END && TerrainJob.finished(comb, t >= Hive.END);
		}

		/** A column of the comb: a wax wall if it falls on a cell's edge, otherwise the cell floor, some full of honey. */
		private void comb(TerrainJob.Column c) {
			double[] l = local(this, c.x + 0.5, c.z + 0.5);
			double[] cell = Hive.cell(l[0], l[1]);
			int surf = FossilEvents2.groundY(c);
			ElementEvents.sweep(c, surf);
			double h = FossilShapes.hash((int) cell[0] * 31 + 7, (int) cell[1] * 17 + 3);
			if (cell[2] > 0.84) {
				double r = Math.hypot(l[0], l[1]);
				int wall = 2 + (int) Math.round((1 - r / Hive.R) * 5 + h * 2);
				for (int y = 1; y <= wall; y++) {
					c.set(surf + y, Blocks.HONEYCOMB_BLOCK.getDefaultState());
				}
				c.set(surf, Blocks.HONEYCOMB_BLOCK.getDefaultState());
			} else if (h < 0.32) {
				c.set(surf, Blocks.HONEY_BLOCK.getDefaultState());
			} else if (h > 0.93) {
				// A capped brood cell.
				c.set(surf + 1, Blocks.YELLOW_TERRACOTTA.getDefaultState());
			}
		}

		/** The sting: the heart of the land sealed under a dome of comb, honey on the floor, royal jelly glowing at the core. */
		private void dome() {
			int bx = MathHelper.floor(base.x), by = MathHelper.floor(base.y), bz = MathHelper.floor(base.z);
			int R = (int) Math.ceil(Hive.DOME_R);
			for (int dx = -R; dx <= R; dx++) {
				for (int dy = -2; dy <= R; dy++) {
					for (int dz = -R; dz <= R; dz++) {
						double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
						if (d > Hive.DOME_R) {
							continue;
						}
						BlockState s;
						if (d > Hive.DOME_R - 1.5) {
							s = Blocks.HONEYCOMB_BLOCK.getDefaultState();
						} else if (dy == -2 || dy == -1 && d > 3) {
							s = Blocks.HONEY_BLOCK.getDefaultState();
						} else if (d < 2.2 && dy >= -1 && dy <= 2) {
							s = Blocks.GLOWSTONE.getDefaultState();
						} else {
							s = Blocks.AIR.getDefaultState();
						}
						q().add(bx + dx, by + dy, bz + dz, s, BlockQueue.ANY);
					}
				}
			}
		}
	}

	// ====================================================================== GEARSTORM

	/**
	 * GEARSTORM. Brass gears as wide as a field rise up out of the ground, lying flat and meshed, and begin to turn: their
	 * teeth grind the land into gravel in great toothed rings, spinning anything caught on them. They spin faster and
	 * faster until the outer six tear free, stand on edge and roll away like saw blades, cutting straight furrows; the
	 * great gear in the middle lifts and slams back down, stamping a cog into the earth.
	 */
	public static class Gearstorm extends PlasmaEvents.PlasmaBase {
		private final TerrainJob[] grind = new TerrainJob[7];
		private final double[] cut = new double[7];
		private TerrainJob stamp;

		@Override
		public boolean tick() {
			int t = age();
			if (t == 0) {
				start("gearstorm");
				Vfx.newFx(world, CurioEvents.FX_GEARS, base, heading, 1.0F, 0xC8A040, 0, 0, Gears.END);
				Kit.sound(world, base, ModSounds.NUKE_RUMBLE, 192.0F, 0.5F);
			}
			if (t < Gears.RISEN && t % 6 == 0) {
				Kit.sound(world, base, SoundEvents.BLOCK_PISTON_EXTEND, 256.0F, 0.3F);
				Vfx.shake(world, base, 200, 0.8F);
			}
			if (t == Gears.GRIND && Destruction.enabled(world)) {
				for (int k = 0; k < 7; k++) {
					double[] g = Gears.gear(k);
					final int gear = k;
					grind[k] = TerrainJob.disc(world, at(g[0], 0, g[1]), g[2] + 0.5, c -> grind(c, gear));
				}
			}
			for (TerrainJob j : grind) {
				if (j != null) {
					j.step(800);
				}
			}
			if (t >= Gears.GRIND && t < Gears.LAUNCH) {
				if (t % 4 == 0) {
					for (int k = 1; k < 7; k++) {
						double[] g = Gears.gear(k);
						double l = Math.hypot(g[0], g[1]);
						Vec3d mesh = at(g[0] / l * Gears.BIG, 0, g[1] / l * Gears.BIG);
						Vfx.play(world, VfxIds.GEAR_SPARKS, ground(mesh.x, mesh.z).add(0, 1, 0), 1.0F);
					}
				}
				if (t % 5 == 0) {
					Kit.sound(world, base, SoundEvents.BLOCK_GRINDSTONE_USE, 256.0F, 0.3F + (t - Gears.GRIND) * 0.004F);
				}
				if (t % 5 == 0) {
					spin(t);
				}
			}
			if (t == Gears.LAUNCH) {
				Kit.sound(world, base, SoundEvents.BLOCK_CHAIN_BREAK, 512.0F, 0.3F);
				Kit.sound(world, base, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 512.0F, 0.6F);
				Vfx.shake(world, base, 400, 1.8F);
			}
			if (t >= Gears.LAUNCH && t <= Gears.LAUNCHED) {
				saws(t);
			}
			if (t == Gears.LIFT) {
				Kit.sound(world, base, SoundEvents.BLOCK_PISTON_EXTEND, 512.0F, 0.2F);
			}
			if (t == Gears.SLAM) {
				Kit.sound(world, base, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 512.0F, 0.3F);
				Kit.sound(world, base, SoundEvents.BLOCK_ANVIL_LAND, 512.0F, 0.3F);
				Vfx.play(world, VfxIds.GEAR_SLAM, base, 1.0F);
				Vfx.shake(world, base, 600, 3.0F);
				PlasmaEvents.blast(this, base, 30, 30.0F, 2.2, 0);
				if (Destruction.enabled(world)) {
					stamp = TerrainJob.disc(world, base, Gears.BIG + 3, c -> stamp(c, t));
				}
			}
			if (stamp != null) {
				stamp.step(3000);
			}
			drain();
			boolean done = t >= Gears.END && TerrainJob.finished(stamp, true);
			for (TerrainJob j : grind) {
				done &= TerrainJob.finished(j, t >= Gears.END);
			}
			return done;
		}

		/** Anything standing on a gear is carried round it, and ground. */
		private void spin(int t) {
			for (int k = 0; k < 7; k++) {
				double[] g = Gears.gear(k);
				Vec3d c = at(g[0], 0, g[1]);
				for (LivingEntity e : Kit.living(world, c, g[2])) {
					if (alive(e) && Math.abs(e.getY() - c.y) < 4) {
						Vec3d off = new Vec3d(e.getX() - c.x, 0, e.getZ() - c.z);
						Vec3d tangent = new Vec3d(-off.z, 0, off.x).normalize().multiply(g[4] * (0.4 + (t - Gears.GRIND) * 0.006));
						Kit.velocity(e, tangent.add(off.normalize().multiply(0.15)).add(0, 0.25, 0));
						e.damage(world.getDamageSources().generic(), 2.0F);
					}
				}
			}
		}

		/** Ground under a gear: whatever stood there torn away, the earth ground to gravel in rings, the teeth's track cut deep. */
		private void grind(TerrainJob.Column c, int k) {
			double[] g = Gears.gear(k);
			Vec3d centre = at(g[0], 0, g[1]);
			double r = Math.hypot(c.x + 0.5 - centre.x, c.z + 0.5 - centre.z);
			int surf = FossilEvents2.groundY(c);
			for (int y = Math.min(c.top(), surf + 40); y > surf; y--) {
				if (!c.get(y).isAir()) {
					c.set(y, Blocks.AIR.getDefaultState());
				}
			}
			if (r > g[2] - 2.5) {
				// The track the teeth cut.
				c.set(surf, Blocks.AIR.getDefaultState());
				c.set(surf - 1, Blocks.AIR.getDefaultState());
				c.set(surf - 2, Blocks.COBBLED_DEEPSLATE.getDefaultState());
			} else {
				c.set(surf, ((int) r % 3 == 0 ? Blocks.COARSE_DIRT : Blocks.GRAVEL).getDefaultState());
			}
		}

		/** The outer gears roll away on edge like saw blades, each cutting a furrow as it goes. */
		private void saws(int t) {
			double rolled = Gears.rolled(t);
			for (int k = 1; k < 7; k++) {
				double[] g = Gears.gear(k);
				double l = Math.hypot(g[0], g[1]);
				double fx = g[0] / l, fz = g[1] / l;
				double from = l + cut[k], to = l + rolled;
				Vec3d p = at(fx * to, 0, fz * to);
				Vec3d g0 = ground(p.x, p.z);
				Vec3d dir = FossilShapes.frame(heading, fx, 0, fz);
				if (to - from >= 1 && Destruction.enabled(world)) {
					Vec3d start = at(fx * from, 0, fz * from);
					Kit.fissure(world, ground(start.x, start.z), dir, (int) Math.ceil(to - from), 4, 3, Blocks.COBBLED_DEEPSLATE.getDefaultState());
					cut[k] = to - l;
				}
				if (t % 2 == 0) {
					Vfx.play(world, VfxIds.GEAR_SAW, g0, dir.multiply(-1), 1.0F, 0);
				}
				if (t % 6 == k % 6) {
					Kit.sound(world, g0, SoundEvents.BLOCK_GRINDSTONE_USE, 256.0F, 0.6F);
				}
				for (LivingEntity e : Kit.living(world, g0, Gears.SMALL + 2)) {
					if (alive(e)) {
						Kit.velocity(e, dir.multiply(1.4).add(0, 0.8, 0));
						e.damage(world.getDamageSources().generic(), 12.0F);
					}
				}
			}
		}

		/** The great gear's stamp: a cog pressed into the earth, its teeth notched round the rim, a hub of gold. */
		private void stamp(TerrainJob.Column c, int t) {
			double[] l = local(this, c.x + 0.5, c.z + 0.5);
			double r = Math.hypot(l[0], l[1]);
			double a = Math.atan2(l[1], l[0]);
			boolean tooth = Math.cos(a * Gears.TEETH_BIG - Gears.turn(0, t)) > 0;
			int depth = r < Gears.BIG - 2.5 ? 7 : r < Gears.BIG + 2 && tooth ? 7 : r < Gears.BIG + 2 ? 2 : 0;
			if (depth == 0) {
				return;
			}
			int surf = FossilEvents2.groundY(c);
			for (int y = Math.min(c.top(), surf + 30); y > surf - depth; y--) {
				if (!c.get(y).isAir()) {
					c.set(y, Blocks.AIR.getDefaultState());
				}
			}
			BlockState floor = r < 3 ? Blocks.GOLD_BLOCK.getDefaultState() : r < 5 ? Blocks.WAXED_CUT_COPPER.getDefaultState()
					: Math.abs(Math.sin(a * 3)) < 0.12 && r < Gears.BIG - 3 ? Blocks.WAXED_COPPER_BLOCK.getDefaultState() : Blocks.POLISHED_DEEPSLATE.getDefaultState();
			c.set(surf - depth, floor);
		}
	}

	// ====================================================================== DOMINO EFFECT

	/**
	 * DOMINO EFFECT. A finger of light comes down out of the sky and gives the middle of the city a push - and every
	 * building in it goes over, one knocking down the next, the fall running out through the streets in a great spiral
	 * until the whole city is lying on its side.
	 */
	public static class DominoEffect extends PlasmaEvents.PlasmaBase {
		private TerrainJob chain;
		private int falls;

		@Override
		public boolean tick() {
			int t = age();
			if (t == 0) {
				start("domino_effect");
				Vfx.newFx(world, CurioEvents.FX_FINGER, base, heading, 1.0F, 0xFFF0C0, 0, 0, Domino.TOUCH + 30);
				Kit.sound(world, base, SoundEvents.BLOCK_BEACON_ACTIVATE, 256.0F, 0.5F);
			}
			if (t == Domino.TOUCH) {
				Kit.sound(world, base, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 512.0F, 0.5F);
				Vfx.play(world, VfxIds.DOMINO_PUSH, base.add(0, 24, 0), 1.0F);
			}
			if (t == Domino.START && Destruction.enabled(world)) {
				chain = area(this, Domino.R, Domino::key, this::topple);
				chain.limit = 0;
			}
			if (chain != null) {
				chain.limit = Domino.front(t);
				falls = 0;
				chain.step(1400);
			}
			if (t > Domino.START && t % 9 == 0 && chain != null && !chain.isDone()) {
				Kit.sound(world, base, ModSounds.NUKE_RUMBLE, 256.0F, 0.9F);
				Vfx.shake(world, base, 300, 0.9F);
			}
			if (t > Domino.START && t % 5 == 0) {
				double front = Domino.front(t);
				for (LivingEntity e : Kit.living(world, base, Domino.R)) {
					double[] l = local(this, e.getX(), e.getZ());
					double k = Domino.key(l[0], l[1]);
					if (alive(e) && k <= front && k > front - 40) {
						double[] d = Domino.fall(l[0], l[1]);
						Kit.velocity(e, FossilShapes.frame(heading, d[0], 0, d[1]).multiply(1.0).add(0, 0.5, 0));
						e.damage(world.getDamageSources().fallingBlock(null), 6.0F);
					}
				}
			}
			drain();
			return t >= Domino.START + 20 && (chain == null || TerrainJob.finished(chain, t >= Domino.END_MAX)) || t >= Domino.END_MAX + 40;
		}

		/** A column of a building toppling: lifted off its footing and laid down flat along the way the chain runs. */
		private void topple(TerrainJob.Column c) {
			int floor = ElementEvents.floor(c, MathHelper.floor(base.y));
			int top = Math.min(c.top(), floor + 80);
			List<BlockState> stack = new ArrayList<>();
			List<Integer> heights = new ArrayList<>();
			for (int y = floor + 1; y <= top; y++) {
				BlockState s = c.get(y);
				if (standing(s)) {
					stack.add(s);
					heights.add(y - floor);
				}
			}
			if (stack.size() < 3) {
				return;
			}
			double[] l = local(this, c.x + 0.5, c.z + 0.5);
			double[] d = Domino.fall(l[0], l[1]);
			Vec3d dir = FossilShapes.frame(heading, d[0], 0, d[1]);
			for (int y = top; y > floor; y--) {
				if (!c.get(y).isAir()) {
					c.set(y, Blocks.AIR.getDefaultState());
				}
			}
			for (int i = 0; i < stack.size(); i++) {
				int k = heights.get(i);
				int x = MathHelper.floor(c.x + 0.5 + dir.x * k), z = MathHelper.floor(c.z + 0.5 + dir.z * k);
				int y = floor + 1;
				int land = Destruction.topY(world, Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
				if (land - y >= 0 && land - y < 3) {
					y = land;
				}
				q().add(x, y, z, stack.get(i), BlockQueue.ANY);
			}
			int h = heights.get(heights.size() - 1);
			if (h >= 10 && falls < 3 && c.noise(701) < 0.06) {
				falls++;
				Vfx.play(world, VfxIds.DOMINO_FALL, new Vec3d(c.x + 0.5 + dir.x * h * 0.5, floor + 2, c.z + 0.5 + dir.z * h * 0.5), dir, 1.0F, 0);
				Kit.sound(world, new Vec3d(c.x, floor, c.z), SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 128.0F, 0.5F);
				Kit.sound(world, new Vec3d(c.x, floor, c.z), SoundEvents.BLOCK_ANVIL_LAND, 128.0F, 0.4F);
			}
		}
	}

	// ====================================================================== GLASS REQUIEM

	/**
	 * GLASS REQUIEM. A choir of light stands round the city and begins to sing; as the note swells the city turns to
	 * glass - every wall, roof and tree, stained the colour it was - spreading out from the middle. The note holds. Then a
	 * single high note, and the glass city shatters, building by building, into a rain of coloured shards.
	 */
	public static class GlassRequiem extends PlasmaEvents.PlasmaBase {
		private static final Block[] STAINED = {Blocks.WHITE_STAINED_GLASS, Blocks.ORANGE_STAINED_GLASS, Blocks.MAGENTA_STAINED_GLASS,
				Blocks.LIGHT_BLUE_STAINED_GLASS, Blocks.YELLOW_STAINED_GLASS, Blocks.LIME_STAINED_GLASS, Blocks.PINK_STAINED_GLASS,
				Blocks.GRAY_STAINED_GLASS, Blocks.LIGHT_GRAY_STAINED_GLASS, Blocks.CYAN_STAINED_GLASS, Blocks.PURPLE_STAINED_GLASS,
				Blocks.BLUE_STAINED_GLASS, Blocks.BROWN_STAINED_GLASS, Blocks.GREEN_STAINED_GLASS, Blocks.RED_STAINED_GLASS, Blocks.BLACK_STAINED_GLASS};
		private static final Set<Block> GLASS = new HashSet<>(List.of(STAINED));
		private TerrainJob vitrify, shatter;
		private int bursts;
		private final Set<Integer> cut = new HashSet<>();

		@Override
		public boolean tick() {
			int t = age();
			if (t == 0) {
				start("glass_requiem");
				Vfx.newFx(world, CurioEvents.FX_CHOIR, base, heading, 1.0F, 0xF0F8FF, 0, 0, Requiem.END);
				Kit.sound(world, base, SoundEvents.BLOCK_BEACON_ACTIVATE, 512.0F, 0.5F);
			}
			if (t < Requiem.NOTE && t % 20 == 0) {
				float pitch = 0.5F + Math.min(0.5F, t / (float) Requiem.NOTE * 0.5F);
				Kit.sound(world, base, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, 512.0F, pitch);
				Kit.sound(world, base, SoundEvents.BLOCK_BEACON_AMBIENT, 512.0F, pitch);
			}
			if (t == Requiem.VITRIFY && Destruction.enabled(world)) {
				vitrify = TerrainJob.disc(world, base, Requiem.R, this::vitrify);
				vitrify.limit = 0;
			}
			if (vitrify != null) {
				vitrify.limit = Requiem.vitrified(t);
				bursts = 0;
				vitrify.step(2200);
			}
			if (t == Requiem.NOTE) {
				Kit.sound(world, base, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1024.0F, 2.0F);
				Kit.sound(world, base, SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 1024.0F, 2.0F);
				Vfx.play(world, VfxIds.GLASS_NOTE, base.add(0, 20, 0), 1.0F);
				Vfx.flash(world, base, 0.6F, 600, 0xF4FAFF);
				if (Destruction.enabled(world)) {
					shatter = TerrainJob.disc(world, base, Requiem.R, this::shatter);
					shatter.limit = 0;
				}
			}
			if (shatter != null) {
				shatter.limit = Requiem.shattered(t);
				bursts = 0;
				shatter.step(2500);
			}
			if (t > Requiem.NOTE && t < Requiem.SHATTERED) {
				if (t % 4 == 0) {
					Kit.sound(world, base, SoundEvents.BLOCK_GLASS_BREAK, 512.0F, 0.5F + world.random.nextFloat() * 0.4F);
				}
				double front = Requiem.shattered(t);
				for (LivingEntity e : Kit.living(world, base, front + 1)) {
					double d = Math.hypot(e.getX() - base.x, e.getZ() - base.z);
					if (alive(e) && d > front - 6 && cut.add(e.getId())) {
						e.damage(world.getDamageSources().magic(), 6.0F);
					}
				}
			}
			drain();
			return t >= Requiem.END && TerrainJob.finished(vitrify, t >= Requiem.END) && TerrainJob.finished(shatter, t >= Requiem.END);
		}

		/** Stained glass the colour of what it replaces. */
		private BlockState glass(BlockState s, BlockPos p) {
			int rgb = s.getMapColor(world, p).color;
			int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
			DyeColor best = DyeColor.WHITE;
			int bestD = Integer.MAX_VALUE;
			for (DyeColor d : DyeColor.values()) {
				int c = d.getMapColor().color;
				int dr = (c >> 16 & 255) - r, dg = (c >> 8 & 255) - g, db = (c & 255) - b;
				int dist = dr * dr + dg * dg + db * db;
				if (dist < bestD) {
					bestD = dist;
					best = d;
				}
			}
			return STAINED[best.ordinal()].getDefaultState();
		}

		/** Everything standing in the city turned to glass. */
		private void vitrify(TerrainJob.Column c) {
			int floor = ElementEvents.floor(c, MathHelper.floor(base.y));
			int n = 0;
			for (int y = Math.min(c.top(), floor + 80); y > floor; y--) {
				BlockState s = c.get(y);
				if (!standing(s) || GLASS.contains(s.getBlock())) {
					continue;
				}
				if (FossilEvents2.plant(s)) {
					c.set(y, Blocks.AIR.getDefaultState());
					continue;
				}
				c.set(y, glass(s, new BlockPos(c.x, y, c.z)));
				n++;
			}
			if (n >= 8 && bursts < 2 && c.noise(801) < 0.05) {
				bursts++;
				Vfx.play(world, VfxIds.GLASS_VITRIFY, new Vec3d(c.x + 0.5, floor + 2, c.z + 0.5), 1.0F);
			}
		}

		/** The glass shattering: gone, with a scatter of panes left lying where it stood. */
		private void shatter(TerrainJob.Column c) {
			int floor = ElementEvents.floor(c, MathHelper.floor(base.y));
			int n = 0;
			for (int y = Math.min(c.top(), floor + 80); y > floor; y--) {
				if (GLASS.contains(c.get(y).getBlock())) {
					c.set(y, Blocks.AIR.getDefaultState());
					n++;
				}
			}
			if (n > 0 && c.noise(811) < 0.18 && c.get(floor + 1).isAir()) {
				c.set(floor + 1, Blocks.GLASS_PANE.getDefaultState());
			}
			if (n >= 8 && bursts < 3 && c.noise(821) < 0.05) {
				bursts++;
				Vfx.play(world, VfxIds.GLASS_SHATTER, new Vec3d(c.x + 0.5, floor + 2, c.z + 0.5), 1.0F);
			}
		}
	}
}
