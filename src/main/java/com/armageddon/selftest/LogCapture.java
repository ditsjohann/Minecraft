package com.armageddon.selftest;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/** Hands every error (and every warning from the mod) logged during the self test to {@link SelfTest}. */
final class LogCapture extends AbstractAppender {
	private LogCapture() {
		super("ArmageddonSelfTest", null, null, true, Property.EMPTY_ARRAY);
	}

	static void install() {
		LogCapture appender = new LogCapture();
		appender.start();
		((Logger) LogManager.getRootLogger()).addAppender(appender);
	}

	@Override
	public void append(LogEvent event) {
		Level level = event.getLevel();
		boolean ours = event.getLoggerName() != null && event.getLoggerName().contains("armageddon");
		if (!level.isMoreSpecificThan(Level.ERROR) && !(ours && level.isMoreSpecificThan(Level.WARN))) {
			return;
		}
		String msg = event.getMessage() == null ? "" : event.getMessage().getFormattedMessage();
		if (msg.startsWith("[selftest]")) {
			return;
		}
		Throwable t = event.getThrown();
		SelfTest.logged(level + " " + msg + (t != null ? "\n" + describe(t) : ""));
	}

	/** The exception and the top of its stack, down to the first frames outside the game's own plumbing. */
	static String describe(Throwable t) {
		StringBuilder sb = new StringBuilder();
		int depth = 0;
		for (Throwable c = t; c != null && depth < 3; c = c.getCause(), depth++) {
			sb.append(depth == 0 ? "" : "caused by ").append(c).append('\n');
			StackTraceElement[] st = c.getStackTrace();
			int shown = 0;
			for (int i = 0; i < st.length && shown < 10; i++) {
				String cls = st[i].getClassName();
				if (i < 3 || cls.startsWith("com.armageddon")) {
					sb.append("    at ").append(st[i]).append('\n');
					shown++;
				}
			}
		}
		return sb.toString().stripTrailing();
	}
}
