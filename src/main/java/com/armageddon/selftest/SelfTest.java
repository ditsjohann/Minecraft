package com.armageddon.selftest;

import com.armageddon.Armageddon;
import com.armageddon.block.BombType;
import com.armageddon.detonation.DetonationManager;
import com.armageddon.entity.BlackHoleEntity;
import com.armageddon.entity.DevourerEntity;
import com.armageddon.entity.StarEntity;
import com.armageddon.entity.StrikeMarkerEntity;
import com.armageddon.entity.WmdProjectileEntity;
import com.armageddon.event.EventEntity;
import com.armageddon.network.FxPayload;
import com.armageddon.network.FxType;
import com.armageddon.network.VfxPayload;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Automated bomb test, for a headless dedicated server ({@code ./gradlew runSelftest}): detonates every bomb in turn at
 * a fresh spot of a real world, runs the server flat out until it is over, and writes a report of what went wrong —
 * crashes (anything logged as an error), events that never end, the slowest ticks, effects sent with broken numbers.
 * Every effect a bomb sends is also written out, so the client effects can be replayed offline. Does nothing unless
 * the {@code armageddon.selftest} system property is set (to {@code all} or a comma-separated list of bomb names).
 */
public final class SelfTest {
	public static final boolean ACTIVE = System.getProperty("armageddon.selftest") != null;
	private static final Path OUT = Path.of("selftest");
	/** Game-tick and real-time limits for one bomb. */
	private static final int MAX_TICKS = 9000, SETTLE = 60;
	private static final long MAX_WALL_MS = 300_000L, TOTAL_WALL_MS = 200L * 60_000L;
	/** Chunks kept loaded round each test site: about what a player with a view distance of 10 would have. */
	private static final int SPACING = 6000, FORCE = 10;

	private enum Phase { PREP, CITY, ARM, RUN, SETTLE, DONE }

	static final class Result {
		final BombType type;
		final List<String> errors = new ArrayList<>();
		final List<String> fx = new ArrayList<>();
		/** Ticks over 300 ms, with where the time went. */
		final List<String> spikes = new ArrayList<>();
		final Map<String, Integer> fxKinds = new LinkedHashMap<>();
		int ticks, maxTickAt, peakEntities, peakFalling, fxSent, vfxSent;
		double totalMs, maxTickMs;
		String status = "ok";
		long wallStart;
		boolean overflowFx;

		Result(BombType type) {
			this.type = type;
		}
	}

	private static final List<Result> RESULTS = new ArrayList<>();
	private static List<BombType> queue;
	private static int index = -1;
	private static Phase phase = Phase.DONE;
	private static int phaseTicks;
	private static Result current;
	private static BlockPos site;
	private static long tickStart, runStart;
	private static MinecraftServer server;
	private static final Set<String> SEEN_ERRORS = new HashSet<>();

	public static void init() {
		if (!ACTIVE) {
			return;
		}
		String which = System.getProperty("armageddon.selftest");
		if (which.isBlank() || which.equals("all") || which.equals("true")) {
			queue = Arrays.asList(BombType.values());
		} else if (which.startsWith("shard:")) {
			// shard:i/n — every n-th bomb, so several machines can share the run.
			String[] in = which.substring(6).split("/");
			int i = Integer.parseInt(in[0]), n = Integer.parseInt(in[1]);
			queue = new ArrayList<>();
			for (BombType t : BombType.values()) {
				if (t.ordinal() % n == i) {
					queue.add(t);
				}
			}
		} else {
			queue = new ArrayList<>();
			for (String s : which.split(",")) {
				queue.add(BombType.valueOf(s.trim().toUpperCase(Locale.ROOT)));
			}
		}
		LogCapture.install();
		ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			server = s;
			runStart = System.currentTimeMillis();
			TickSampler.start(Thread.currentThread());
			command("gamerule doMobSpawning false");
			command("gamerule doWeatherCycle false");
			command("gamerule doDaylightCycle false");
			command("gamerule spawnChunkRadius 0");
			command("tick sprint 2000000000");
			Armageddon.LOGGER.info("[selftest] testing {} bombs", queue.size());
			next();
		});
		ServerTickEvents.START_SERVER_TICK.register(s -> {
			tickStart = System.nanoTime();
			TickSampler.beginTick();
		});
		ServerTickEvents.END_SERVER_TICK.register(SelfTest::tick);
	}

	private static void command(String cmd) {
		server.getCommandManager().executeWithPrefix(server.getCommandSource().withSilent(), cmd);
	}

	// ------------------------------------------------------------------ hooks

	/** Called for every error logged while a bomb runs (see {@link LogCapture}). */
	static synchronized void logged(String line) {
		if (current != null && phase != Phase.DONE) {
			// The same failure every tick is one bug: keep the first few copies only.
			if (current.errors.size() < 40 && SEEN_ERRORS.add(current.type + line.lines().findFirst().orElse(""))) {
				current.errors.add("t=" + current.ticks + " " + line);
			}
		}
	}

	public static void fx(FxPayload p) {
		if (!ACTIVE || current == null) {
			return;
		}
		current.fxSent++;
		String key = "fx" + p.type() + (p.type() == FxType.NEW_FX || p.type() == FxType.CITY_FX ? "." + p.seed() : "");
		current.fxKinds.merge(key, 1, Integer::sum);
		double[] nums = {p.x(), p.y(), p.z(), p.x2(), p.y2(), p.z2(), p.scale(), p.p1(), p.p2()};
		for (double d : nums) {
			if (!Double.isFinite(d)) {
				logged("non-finite number in effect packet " + key + ": " + p);
				break;
			}
		}
		record(String.format(Locale.ROOT, "F\t%d\t%d\t%.3f\t%.3f\t%.3f\t%.3f\t%.3f\t%.3f\t%s\t%d\t%d\t%s\t%s\t%d", current.ticks, p.type(),
				p.x(), p.y(), p.z(), p.x2(), p.y2(), p.z2(), f(p.scale()), p.color(), p.seed(), f(p.p1()), f(p.p2()), p.duration()), key);
	}

	public static void vfx(VfxPayload p) {
		if (!ACTIVE || current == null) {
			return;
		}
		current.vfxSent++;
		current.fxKinds.merge(p.effect(), 1, Integer::sum);
		if (!com.armageddon.vfx.VfxIds.ALL.contains(p.effect())) {
			logged("unknown particle effect sent: " + p.effect());
		}
		if (p.effect().length() > 64) {
			logged("particle effect id too long for its packet: " + p.effect());
		}
		double[] nums = {p.x(), p.y(), p.z(), p.dx(), p.dy(), p.dz(), p.scale()};
		for (double d : nums) {
			if (!Double.isFinite(d)) {
				logged("non-finite number in particle packet " + p.effect() + ": " + p);
				break;
			}
		}
		record(String.format(Locale.ROOT, "V\t%d\t%s\t%.3f\t%.3f\t%.3f\t%s\t%s\t%s\t%s\t%d\t%d", current.ticks, p.effect(), p.x(), p.y(), p.z(),
				f(p.dx()), f(p.dy()), f(p.dz()), f(p.scale()), p.color(), p.seed()), p.effect());
	}

	private static String f(float v) {
		return Float.toString(v);
	}

	/** Keeps the first few packets of each kind: enough to replay every effect, without megabytes of repeats. */
	private static void record(String line, String key) {
		if (current.fxKinds.get(key) <= 6 && current.fx.size() < 6000) {
			current.fx.add(line);
		}
	}

	// ------------------------------------------------------------------ the run

	private static void next() {
		if (current != null) {
			finish();
		}
		index++;
		if (index >= queue.size() || System.currentTimeMillis() - runStart > TOTAL_WALL_MS) {
			report();
			phase = Phase.DONE;
			current = null;
			Armageddon.LOGGER.info("[selftest] finished; stopping the server");
			server.stop(false);
			return;
		}
		current = new Result(queue.get(index));
		RESULTS.add(current);
		site = new BlockPos(SPACING * (index + 1), 0, (index % 2 == 0 ? 1 : -1) * SPACING / 2);
		ServerWorld w = server.getOverworld();
		for (int dx = -FORCE; dx <= FORCE; dx++) {
			for (int dz = -FORCE; dz <= FORCE; dz++) {
				w.setChunkForced((site.getX() >> 4) + dx, (site.getZ() >> 4) + dz, true);
			}
		}
		command("weather clear");
		command("time set 1000");
		phase = Phase.PREP;
		phaseTicks = 0;
		current.wallStart = System.currentTimeMillis();
		Armageddon.LOGGER.info("[selftest] {}/{} {}", index + 1, queue.size(), current.type);
	}

	private static void tick(MinecraftServer s) {
		if (phase == Phase.DONE || current == null) {
			return;
		}
		double ms = (System.nanoTime() - tickStart) / 1.0E6;
		String hot = TickSampler.endTick();
		ServerWorld w = s.getOverworld();
		phaseTicks++;
		switch (phase) {
			case PREP -> {
				if (phaseTicks > 20 && w.shouldTickEntity(site) && allLoaded(w)) {
					int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, site.getX(), site.getZ());
					site = new BlockPos(site.getX(), y, site.getZ());
					if (current.type.isCityDestruction()) {
						com.armageddon.world.CityBuildJob.start(w, site, 2);
						phase = Phase.CITY;
					} else {
						phase = Phase.ARM;
					}
					phaseTicks = 0;
				} else if (phaseTicks > 12000) {
					current.status = "site never loaded";
					next();
				}
			}
			case CITY -> {
				if (DetonationManager.pending() == 0 || phaseTicks > 6000) {
					phase = Phase.ARM;
					phaseTicks = 0;
				}
			}
			case ARM -> {
				spawnMobs(w);
				try {
					current.type.detonate(w, Vec3d.ofBottomCenter(site).add(0, 0.5, 0), null);
				} catch (RuntimeException ex) {
					logged("detonate threw " + LogCapture.describe(ex));
				}
				phase = Phase.RUN;
				phaseTicks = 0;
			}
			case RUN, SETTLE -> {
				current.ticks++;
				current.totalMs += ms;
				if (ms > current.maxTickMs) {
					current.maxTickMs = ms;
					current.maxTickAt = current.ticks;
				}
				if (ms > 300 && hot != null && current.spikes.size() < 6) {
					current.spikes.add(String.format(Locale.ROOT, "t=%d %.0f ms: %s", current.ticks, ms, hot));
				}
				int entities = 0, falling = 0;
				boolean driving = false;
				for (Entity e : w.iterateEntities()) {
					entities++;
					if (e instanceof FallingBlockEntity) {
						falling++;
					} else if (e instanceof EventEntity || e instanceof StarEntity || e instanceof StrikeMarkerEntity || e instanceof BlackHoleEntity
							|| e instanceof DevourerEntity || e instanceof WmdProjectileEntity) {
						driving = true;
					}
				}
				current.peakEntities = Math.max(current.peakEntities, entities);
				current.peakFalling = Math.max(current.peakFalling, falling);
				boolean over = !driving && DetonationManager.pending() == 0;
				if (phase == Phase.RUN && over && phaseTicks > 20) {
					phase = Phase.SETTLE;
					phaseTicks = 0;
				} else if (phase == Phase.SETTLE && !over) {
					phase = Phase.RUN;
				} else if (phase == Phase.SETTLE && phaseTicks >= SETTLE) {
					next();
				} else if (current.ticks > MAX_TICKS) {
					current.status = "still running after " + MAX_TICKS + " ticks: " + leftovers(w);
					next();
				} else if (System.currentTimeMillis() - current.wallStart > MAX_WALL_MS) {
					current.status = "stopped after " + MAX_WALL_MS / 1000 + " s of real time (" + current.ticks + " ticks): " + leftovers(w);
					next();
				}
			}
			default -> {
			}
		}
	}

	private static boolean allLoaded(ServerWorld w) {
		for (int dx = -FORCE; dx <= FORCE; dx++) {
			for (int dz = -FORCE; dz <= FORCE; dz++) {
				if (!w.isChunkLoaded((site.getX() >> 4) + dx, (site.getZ() >> 4) + dz)) {
					return false;
				}
			}
		}
		return true;
	}

	/** What keeps a bomb from ending: the entities that drive it, and the queued terrain work. */
	private static String leftovers(ServerWorld w) {
		Map<String, Integer> n = new java.util.TreeMap<>();
		for (Entity e : w.iterateEntities()) {
			if (e instanceof EventEntity ev) {
				n.merge("event " + ev.getEventId() + " (age " + ev.eventAge() + ")", 1, Integer::sum);
			} else if (e instanceof StarEntity || e instanceof StrikeMarkerEntity || e instanceof BlackHoleEntity || e instanceof DevourerEntity
					|| e instanceof WmdProjectileEntity) {
				n.merge(e.getClass().getSimpleName(), 1, Integer::sum);
			}
		}
		return n + ", " + DetonationManager.describe();
	}

	/** A crowd around the blast, so the code that throws, burns, freezes and kills creatures has something to work on. */
	private static void spawnMobs(ServerWorld w) {
		net.minecraft.entity.EntityType<?>[] kinds = {net.minecraft.entity.EntityType.COW, net.minecraft.entity.EntityType.VILLAGER,
				net.minecraft.entity.EntityType.ZOMBIE, net.minecraft.entity.EntityType.SHEEP, net.minecraft.entity.EntityType.SKELETON,
				net.minecraft.entity.EntityType.IRON_GOLEM, net.minecraft.entity.EntityType.CHICKEN, net.minecraft.entity.EntityType.HORSE,
				net.minecraft.entity.EntityType.PIG, net.minecraft.entity.EntityType.ARMOR_STAND, net.minecraft.entity.EntityType.WOLF,
				net.minecraft.entity.EntityType.SPIDER};
		for (int k = 0; k < 24; k++) {
			double a = k * 2.4, r = 5 + (k % 4) * 9;
			int x = site.getX() + (int) Math.round(Math.cos(a) * r), z = site.getZ() + (int) Math.round(Math.sin(a) * r);
			BlockPos at = new BlockPos(x, w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z), z);
			try {
				kinds[k % kinds.length].spawn(w, at, net.minecraft.entity.SpawnReason.COMMAND);
			} catch (RuntimeException ex) {
				logged("spawning test mobs threw " + LogCapture.describe(ex));
			}
		}
	}

	/** Ends the current bomb: stops whatever is left of it and clears its spot. */
	private static void finish() {
		ServerWorld w = server.getOverworld();
		DetonationManager.clear();
		List<Entity> doomed = new ArrayList<>();
		for (ServerWorld world : server.getWorlds()) {
			for (Entity e : world.iterateEntities()) {
				if (e instanceof EventEntity ev) {
					try {
						ev.abort();
					} catch (RuntimeException ex) {
						logged("abort threw " + LogCapture.describe(ex));
					}
				} else if (!(e instanceof PlayerEntity)) {
					doomed.add(e);
				}
			}
		}
		doomed.forEach(Entity::discard);
		try {
			com.armageddon.destruction.TemporaryBlocks.revertAll(w);
		} catch (RuntimeException ex) {
			logged("reverting temporary blocks threw " + LogCapture.describe(ex));
		}
		for (int dx = -FORCE; dx <= FORCE; dx++) {
			for (int dz = -FORCE; dz <= FORCE; dz++) {
				w.setChunkForced((site.getX() >> 4) + dx, (site.getZ() >> 4) + dz, false);
			}
		}
		if (!current.errors.isEmpty() && current.status.equals("ok")) {
			current.status = "errors";
		}
		try {
			Files.createDirectories(OUT.resolve("fx"));
			Files.write(OUT.resolve("fx").resolve(current.type.name().toLowerCase(Locale.ROOT) + ".tsv"), current.fx);
		} catch (IOException ex) {
			Armageddon.LOGGER.warn("[selftest] could not write the effect log", ex);
		}
		Armageddon.LOGGER.info("[selftest] {} -> {} in {} ticks, max tick {} ms", current.type, current.status, current.ticks,
				String.format(Locale.ROOT, "%.0f", current.maxTickMs));
	}

	private static void report() {
		StringBuilder sb = new StringBuilder();
		sb.append("ARMAGEDDON SELF TEST: ").append(RESULTS.size()).append(" of ").append(queue.size()).append(" bombs run\n\n");
		sb.append(String.format(Locale.ROOT, "%-20s %-17s %-8s %6s %8s %9s %6s %8s %8s %6s %6s%n", "bomb", "tier", "status", "ticks", "avg ms",
				"max ms", "@tick", "entities", "falling", "fx", "vfx"));
		for (Result r : RESULTS) {
			sb.append(String.format(Locale.ROOT, "%-20s %-17s %-8s %6d %8.1f %9.0f %6d %8d %8d %6d %6d%n", r.type.name().toLowerCase(Locale.ROOT),
					r.type.tier().name().toLowerCase(Locale.ROOT), r.status.equals("ok") ? "ok" : r.status.equals("errors") ? "ERRORS" : "STUCK",
					r.ticks, r.ticks == 0 ? 0 : r.totalMs / r.ticks, r.maxTickMs, r.maxTickAt, r.peakEntities, r.peakFalling, r.fxSent, r.vfxSent));
		}
		sb.append("\n");
		for (Result r : RESULTS) {
			if (r.status.equals("ok")) {
				continue;
			}
			sb.append("== ").append(r.type.name().toLowerCase(Locale.ROOT)).append(": ").append(r.status).append('\n');
			for (String e : r.errors) {
				sb.append("   ").append(e.replace("\n", "\n   ")).append('\n');
			}
		}
		sb.append("\nslow ticks (over 300 ms), and where the time went:\n");
		for (Result r : RESULTS) {
			for (String sp : r.spikes) {
				sb.append("   ").append(r.type.name().toLowerCase(Locale.ROOT)).append(' ').append(sp).append('\n');
			}
		}
		sb.append("\nslowest ticks:\n");
		RESULTS.stream().sorted((a, b) -> Double.compare(b.maxTickMs, a.maxTickMs)).limit(6).forEach(r -> sb.append(
				String.format(Locale.ROOT, "   %-20s %7.0f ms at tick %d (%.1f ms on average)%n", r.type.name().toLowerCase(Locale.ROOT), r.maxTickMs,
						r.maxTickAt, r.ticks == 0 ? 0 : r.totalMs / r.ticks)));
		try {
			Files.createDirectories(OUT);
			Files.writeString(OUT.resolve("report.txt"), sb.toString());
		} catch (IOException ex) {
			Armageddon.LOGGER.warn("[selftest] could not write the report", ex);
		}
		for (String line : sb.toString().split("\n")) {
			Armageddon.LOGGER.info("[report] {}", line);
		}
	}

	private SelfTest() {
	}
}
