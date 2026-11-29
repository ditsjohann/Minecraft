package com.armageddon.client.fx;

import com.armageddon.client.render.FxBuffers;
import com.armageddon.client.vfx.FxEngine;
import com.armageddon.network.FxPayload;
import com.armageddon.network.FxType;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Replays the effect packets the server self test recorded ({@code selftest/fx/<bomb>.tsv}) through the real client
 * effect classes, with no game: each packet is dispatched as the client would, the effects it starts are ticked to
 * the end and drawn into a counting buffer every few ticks. Reports exceptions, broken vertices (NaN), and how heavy
 * each bomb's effects are (vertices per frame, live particles, time spent). Not part of the mod jar.
 */
public final class ReplayMain {
	static final StringBuilder OUT = new StringBuilder();

	static final class Stats {
		final Map<String, String> errors = new LinkedHashMap<>();
		final Map<String, Integer> clientOnly = new TreeMap<>();
		/** Which effects drew the broken vertices. */
		final Map<String, Integer> nanBy = new TreeMap<>();
		/** Where the first broken vertex was drawn from. */
		String nanWhere;
		int packets, maxVerts, maxParticles, nanVerts, frames;
		long tickNs, renderNs, maxFrameNs;
		String maxVertsAt = "";
	}

	public static void main(String[] args) throws Exception {
		File dir = new File(args[0]);
		File[] files = dir.listFiles((d, n) -> n.endsWith(".tsv"));
		if (files == null) {
			System.out.println("no recorded effects in " + dir);
			return;
		}
		Arrays.sort(files);
		VfxPreviewEffect.boot();
		OUT.append(String.format(Locale.ROOT, "%-20s %7s %9s %9s %8s %9s %9s %s%n", "bomb", "packets", "max verts", "particles", "ms/tick",
				"max frame", "NaN verts", "problems"));
		List<String> details = new ArrayList<>();
		for (File f : files) {
			String bomb = f.getName().replace(".tsv", "");
			Stats st = new Stats();
			try {
				replay(Files.readAllLines(f.toPath()), st);
			} catch (Throwable t) {
				st.errors.put("replay itself failed", trace(t));
			}
			int simTicks = Math.max(1, st.frames * 5);
			OUT.append(String.format(Locale.ROOT, "%-20s %7d %9d %9d %8.2f %9.1f %9d %s%n", bomb, st.packets, st.maxVerts, st.maxParticles,
					st.tickNs / 1.0E6 / simTicks, st.maxFrameNs / 1.0E6, st.nanVerts, st.errors.isEmpty() ? "" : st.errors.size() + " ERRORS"));
			if (!st.errors.isEmpty() || st.nanVerts > 0) {
				StringBuilder sb = new StringBuilder("== " + bomb + (st.nanVerts > 0 ? " (" + st.nanVerts + " NaN vertices from " + firstAges(st.nanBy) + ")" : "") + "\n");
				if (st.nanWhere != null) {
					sb.append("   first broken vertex from ").append(st.nanWhere).append('\n');
				}
				st.errors.forEach((k, v) -> sb.append("   ").append(k).append('\n').append("      ").append(v.replace("\n", "\n      ")).append('\n'));
				details.add(sb.toString());
			}
			if (!st.clientOnly.isEmpty()) {
				details.add("-- " + bomb + " skipped (needs a running game): " + st.clientOnly + "\n");
			}
		}
		OUT.append('\n');
		details.forEach(OUT::append);
		Files.writeString(new File(args[1]).toPath(), OUT.toString());
		for (String line : OUT.toString().split("\n")) {
			System.out.println("[replay] " + line);
		}
		System.exit(0);
	}

	/** The first few entries, so a long run of one effect's ages stays one line. */
	static String firstAges(Map<String, Integer> m) {
		StringBuilder sb = new StringBuilder();
		int n = 0;
		for (Map.Entry<String, Integer> e : m.entrySet()) {
			if (n++ == 6) {
				sb.append(" ... (").append(m.size()).append(" in all)");
				break;
			}
			sb.append(n > 1 ? ", " : "").append(e.getKey()).append('=').append(e.getValue());
		}
		return sb.toString();
	}

	record Line(int tick, String[] f) {
	}

	static void replay(List<String> lines, Stats st) {
		ClientFx.EFFECTS.clear();
		FxEngine.clear();
		List<Line> packets = new ArrayList<>();
		for (String l : lines) {
			if (!l.isBlank()) {
				String[] f = l.split("\t");
				packets.add(new Line(Integer.parseInt(f[1]), f));
			}
		}
		st.packets = packets.size();
		if (packets.isEmpty()) {
			return;
		}
		// The camera hovers off to one side of where the first effect started, looking at it.
		String[] first = packets.get(0).f;
		Vec3d site = first[0].equals("F") ? new Vec3d(d(first[3]), d(first[4]), d(first[5])) : new Vec3d(d(first[3]), d(first[4]), d(first[5]));
		Vec3d cam = site.add(-60, 40, -60);
		Vec3d look = site.add(0, 10, 0).subtract(cam).normalize();
		float pitch = (float) Math.toDegrees(-Math.asin(look.y)), yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
		int last = packets.get(packets.size() - 1).tick;
		int p = 0;
		long wall = System.currentTimeMillis();
		// Replay in time; after the last packet keep going until every effect has ended (or 4000 ticks).
		for (int t = 0; t <= last + 4000; t++) {
			while (p < packets.size() && packets.get(p).tick <= t) {
				start(packets.get(p++).f, st);
			}
			long t0 = System.nanoTime();
			tickAll(st);
			try {
				FxEngine.step(null);
			} catch (Throwable ex) {
				problem(st, "particle engine step", ex);
			}
			st.tickNs += System.nanoTime() - t0;
			st.maxParticles = Math.max(st.maxParticles, FxEngine.liveParticles());
			if (t % 5 == 0) {
				frame(st, cam, yaw, pitch, t);
			}
			if (p >= packets.size() && ClientFx.EFFECTS.isEmpty() && FxEngine.liveParticles() == 0 && t > last + 40) {
				break;
			}
			if (System.currentTimeMillis() - wall > 90_000) {
				st.errors.put("replay took over 90 s; stopped at tick " + t, "(the effects are very heavy, or one never ends)");
				break;
			}
		}
		ClientFx.EFFECTS.clear();
		FxEngine.clear();
	}

	static void start(String[] f, Stats st) {
		try {
			if (f[0].equals("F")) {
				FxPayload pl = new FxPayload(i(f[2]), d(f[3]), d(f[4]), d(f[5]), d(f[6]), d(f[7]), d(f[8]), (float) d(f[9]), i(f[10]), i(f[11]),
						(float) d(f[12]), (float) d(f[13]), i(f[14]));
				if (pl.type() == FxType.CINEMATIC) {
					// The real dispatch also takes over the game's HUD; here just run the cutscene itself.
					ClientFx.EFFECTS.add(Cinematics.create(pl.seed(), pl.from(), pl.to(), pl.duration()));
				} else {
					ClientFx.dispatch(null, pl);
				}
			} else {
				FxEngine.play(f[2], d(f[3]), d(f[4]), d(f[5]), (float) d(f[6]), (float) d(f[7]), (float) d(f[8]), (float) d(f[9]), i(f[10]),
						Long.parseLong(f[11]));
			}
		} catch (Throwable ex) {
			problem(st, "starting " + (f[0].equals("F") ? "fx type " + f[2] + (f[2].equals(String.valueOf(FxType.NEW_FX)) || f[2].equals(String.valueOf(FxType.CITY_FX)) ? " kind " + f[11] : "") : f[2]), ex);
		}
	}

	static void tickAll(Stats st) {
		List<FxEffect> list = new ArrayList<>(ClientFx.EFFECTS);
		ClientFx.EFFECTS.clear();
		for (FxEffect e : list) {
			int age = e.age;
			boolean alive;
			try {
				alive = e.tick(null);
			} catch (Throwable ex) {
				if (!problem(st, e.getClass().getSimpleName() + ".tick at age " + e.age, ex)) {
					continue;
				}
				// Only failed for want of a game: keep it going, so the rest of it is still checked.
				if (e.age == age) {
					e.age++;
				}
				alive = e.age < e.lifetime;
			}
			if (alive && e.age < 6000) {
				ClientFx.EFFECTS.add(e);
			}
		}
	}

	/** Records an exception. @return true if it only happened because there is no game running (and was not counted). */
	static boolean problem(Stats st, String where, Throwable ex) {
		String msg = String.valueOf(ex.getMessage());
		boolean clientOnly = (ex instanceof NullPointerException && (msg.contains("world") || msg.contains("World") || msg.contains("MinecraftClient")
				|| msg.contains("player") || msg.contains("Camera") || msg.contains("client"))) || ex instanceof ExceptionInInitializerError
				|| ex instanceof NoClassDefFoundError || ex instanceof UnsatisfiedLinkError || msg.contains("RenderSystem");
		if (clientOnly) {
			String key = where.replaceAll(" at age \\d+", "");
			st.clientOnly.merge(key, 1, Integer::sum);
			return true;
		}
		String key = where.replaceAll(" at age \\d+", "") + ": " + ex;
		st.errors.putIfAbsent(key, where + "\n" + trace(ex));
		return false;
	}

	static String trace(Throwable t) {
		StringBuilder sb = new StringBuilder(t.toString());
		StackTraceElement[] st = t.getStackTrace();
		for (int i = 0; i < Math.min(st.length, 12); i++) {
			sb.append("\n  at ").append(st[i]);
		}
		return sb.toString();
	}

	static void frame(Stats st, Vec3d cam, float yaw, float pitch, int t) {
		Counter c = new Counter();
		FxBuffers.install(c, c.owner::get);
		long t0 = System.nanoTime();
		try {
			for (FxEffect e : new ArrayList<>(ClientFx.EFFECTS)) {
				int nan0 = c.nan;
				try {
					if (e.early()) {
						e.renderEarly(new Matrix4f(), c, cam, 0.5F, yaw, pitch);
					}
					e.render(new Matrix4f(), c, cam, 0.5F, yaw, pitch);
				} catch (Throwable ex) {
					if (!problem(st, e.getClass().getSimpleName() + ".render at age " + e.age, ex)) {
						// In the game a failed render removes the effect.
						ClientFx.EFFECTS.remove(e);
					}
				}
				if (c.nan > nan0) {
					st.nanBy.merge(e.getClass().getSimpleName() + " (age " + e.age + "/" + e.lifetime + ")", c.nan - nan0, Integer::sum);
				}
			}
			int nan0 = c.nan;
			try {
				FxEngine.render(new Matrix4f(), c, cam, 0.5F, yaw, pitch);
			} catch (Throwable ex) {
				problem(st, "particle engine render", ex);
			}
			if (c.nan > nan0) {
				st.nanBy.merge("particle engine", c.nan - nan0, Integer::sum);
			}
		} finally {
			FxBuffers.install(null, null);
		}
		long ns = System.nanoTime() - t0;
		st.renderNs += ns;
		st.maxFrameNs = Math.max(st.maxFrameNs, ns);
		st.frames++;
		st.nanVerts += c.nan;
		if (st.nanWhere == null && c.where != null) {
			st.nanWhere = c.where;
		}
		if (c.verts > st.maxVerts) {
			st.maxVerts = c.verts;
			st.maxVertsAt = "t=" + t;
		}
	}

	/** Counts what is drawn and catches broken numbers; keeps nothing. */
	static final class Counter implements VertexConsumerProvider, VertexConsumer {
		final Map<VertexConsumer, RenderLayer> owner = new IdentityHashMap<>();
		int verts, nan;
		String where;

		private void broken() {
			nan++;
			if (where == null) {
				StringBuilder sb = new StringBuilder();
				for (StackTraceElement e : Thread.currentThread().getStackTrace()) {
					String c = e.getClassName();
					if (c.startsWith("com.armageddon") && !c.endsWith("ReplayMain") && !c.contains("ReplayMain$")) {
						sb.append(sb.length() == 0 ? "" : " <- ").append(e.getClassName().replaceAll(".*\\.", "")).append('.').append(e.getMethodName())
								.append(':').append(e.getLineNumber());
						if (sb.length() > 400) {
							break;
						}
					}
				}
				where = sb.toString();
			}
		}

		@Override
		public VertexConsumer getBuffer(RenderLayer layer) {
			owner.put(this, layer);
			return this;
		}

		@Override
		public VertexConsumer vertex(float x, float y, float z) {
			verts++;
			if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) {
				broken();
			}
			return this;
		}

		@Override
		public VertexConsumer color(int r, int g, int b, int a) {
			return this;
		}

		@Override
		public VertexConsumer texture(float u, float v) {
			if (!Float.isFinite(u) || !Float.isFinite(v)) {
				broken();
			}
			return this;
		}

		@Override
		public VertexConsumer overlay(int u, int v) {
			return this;
		}

		@Override
		public VertexConsumer light(int u, int v) {
			return this;
		}

		@Override
		public VertexConsumer normal(float x, float y, float z) {
			return this;
		}
	}

	static double d(String s) {
		return Double.parseDouble(s);
	}

	static int i(String s) {
		return Integer.parseInt(s);
	}

	private ReplayMain() {
	}
}
