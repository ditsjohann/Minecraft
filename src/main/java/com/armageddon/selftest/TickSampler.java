package com.armageddon.selftest;

import java.util.HashMap;
import java.util.Map;

/**
 * A poor man's profiler for the self test: while a server tick runs, a background thread looks at the server
 * thread's stack every few milliseconds and counts where in the mod it is. A slow tick is then reported with the
 * places it spent its time.
 */
final class TickSampler {
	private static final Map<String, Integer> HITS = new HashMap<>();
	private static volatile Thread server;
	private static volatile boolean inTick;
	private static int samples;

	static void start(Thread serverThread) {
		server = serverThread;
		Thread t = new Thread(TickSampler::run, "Armageddon self test sampler");
		t.setDaemon(true);
		t.start();
	}

	static synchronized void beginTick() {
		HITS.clear();
		samples = 0;
		inTick = true;
	}

	/** Ends the tick; returns the hottest places, or null when nothing was caught. */
	static synchronized String endTick() {
		inTick = false;
		if (samples == 0) {
			return null;
		}
		StringBuilder sb = new StringBuilder();
		HITS.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(4).forEach(e ->
				sb.append(sb.length() == 0 ? "" : "; ").append(e.getValue() * 100 / samples).append("% ").append(e.getKey()));
		return sb.toString();
	}

	private static void run() {
		while (true) {
			try {
				Thread.sleep(5);
			} catch (InterruptedException e) {
				return;
			}
			Thread s = server;
			if (s == null || !inTick) {
				continue;
			}
			StackTraceElement[] st = s.getStackTrace();
			synchronized (TickSampler.class) {
				if (!inTick) {
					continue;
				}
				samples++;
				HITS.merge(where(st), 1, Integer::sum);
			}
		}
	}

	/** The innermost two frames of the mod's own code on the stack, and what it was calling at the top. */
	private static String where(StackTraceElement[] st) {
		StringBuilder sb = new StringBuilder();
		int found = 0;
		for (StackTraceElement e : st) {
			if (e.getClassName().startsWith("com.armageddon") && !e.getClassName().contains("selftest")) {
				sb.append(found == 0 ? "" : " <- ").append(e.getClassName().replaceAll(".*\\.", "")).append('.').append(e.getMethodName()).append(':')
						.append(e.getLineNumber());
				if (++found == 2) {
					break;
				}
			}
		}
		if (found == 0) {
			return st.length > 0 ? "(game) " + st[0].getClassName().replaceAll(".*\\.", "") + "." + st[0].getMethodName() : "(idle)";
		}
		return sb + (st.length > 0 ? " [top " + st[0].getClassName().replaceAll(".*\\.", "") + "." + st[0].getMethodName() + "]" : "");
	}

	private TickSampler() {
	}
}
