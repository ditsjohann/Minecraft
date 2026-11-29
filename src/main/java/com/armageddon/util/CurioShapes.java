package com.armageddon.util;

import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Timing and geometry for the twelve curiosities, shared by the server (what they do to the world) and the client
 * (how they look), so both sides agree on where everything is. Coordinates are in a bomb's heading frame: x forward,
 * y up, z to the right (see {@link FossilShapes#frame}).
 */
public final class CurioShapes {
	private CurioShapes() {
	}

	public static double smooth(double u) {
		u = MathHelper.clamp(u, 0.0, 1.0);
		return u * u * (3 - 2 * u);
	}

	static double clamp01(double u) {
		return MathHelper.clamp(u, 0.0, 1.0);
	}

	// ====================================================================== ORIGAMI

	/**
	 * ORIGAMI. Three creases of light are drawn across the land, and along each one the land is folded over like a sheet
	 * of paper: the strip on one side lifts, turns over and lies down upside down on the other.
	 */
	public static final class Origami {
		public static final int FOLDS = 3, CREASE = 20, START = 70, EVERY = 75, FOLD = 40, END = START + FOLDS * EVERY + 50;
		/** Half the length of a fold along its crease, the width of the strip folded over, how deep the land is peeled. */
		public static final double L = 46, W = 24, DEPTH = 6;

		/** Crease {@code k}'s angle from the heading, and how far off the bomb it runs (they make a triangle round it). */
		public static double angle(int k) {
			return k * Math.PI * 2 / 3 + 0.35;
		}

		public static double offset(int k) {
			return 6 + k * 3;
		}

		public static int begin(int k) {
			return START + k * EVERY;
		}

		public static int landed(int k) {
			return begin(k) + FOLD;
		}

		/** 0 lying flat where it was, 1 folded right over: eased, a little hang at the top. */
		public static double flip(int k, double t) {
			double u = clamp01((t - begin(k)) / FOLD);
			return u < 0.5 ? 2 * u * u : 1 - 2 * (1 - u) * (1 - u);
		}

		/** Unit vector along crease {@code k} and its normal (the side that folds over is the positive one). */
		public static double[] axes(int k) {
			double a = angle(k);
			return new double[]{Math.cos(a), Math.sin(a), -Math.sin(a), Math.cos(a)};
		}

		/** How far the crease lines have been drawn (0..1). */
		public static double drawn(int k, double t) {
			return smooth((t - CREASE - k * 12) / 24.0);
		}
	}

	// ====================================================================== GREAT BELL

	/**
	 * GREAT BELL. A bronze bell as big as a house comes down out of the clouds on a chain and hangs over the land. It
	 * tolls three times; every toll is a ring of sound you can see, rolling out across the ground, and the ground rings
	 * with it - left set in frozen ripples. On the last, the bell cracks and drops, and stays there, half buried.
	 */
	public static final class Bell {
		public static final int DESCEND = 90, FALL = 300, LAND = 318, END = 400;
		public static final int[] TOLLS = {120, 180, 240};
		public static final double HOVER = 34, SKY = 190, R = 72, SPEED = 2.4, MOUTH = 9, HEIGHT = 15;

		/** Height of the bell's mouth over the ground. */
		public static double y(double t) {
			if (t < DESCEND) {
				double u = smooth(t / DESCEND);
				return SKY + (HOVER - SKY) * (1 - (1 - u) * (1 - u));
			}
			if (t < FALL) {
				return HOVER + Math.sin(t * 0.05) * 0.4;
			}
			double u = clamp01((t - FALL) / (double) (LAND - FALL));
			return HOVER * (1 - u * u) - 5 * u * u;
		}

		/** The bell's swing (radians) as it tolls: struck, it rocks and settles. */
		public static double swing(double t) {
			double s = 0;
			for (int k = 0; k < TOLLS.length; k++) {
				double d = t - TOLLS[k] + 8;
				if (d > 0 && d < 60) {
					s += Math.sin(d * 0.2) * Math.exp(-d / 22.0) * (0.16 + k * 0.04);
				}
			}
			return s;
		}

		/** Radius the ring of toll {@code k} has reached. */
		public static double ring(int k, double t) {
			return Math.max(0, (t - TOLLS[k]) * SPEED);
		}

		/** The bell's outline: its radius at height {@code h} (0 the mouth, HEIGHT the crown). */
		public static double profile(double h) {
			double u = clamp01(h / HEIGHT);
			return MOUTH * (1 - 0.48 * Math.pow(u, 0.7)) + (u < 0.08 ? (0.08 - u) * 10 : 0);
		}

		/** The frozen ripple a toll leaves at radius {@code r}: +1 a ridge, -1 a trough, 0 neither. */
		public static int ripple(int k, double r) {
			if (r < MOUTH + 4) {
				return 0;
			}
			double s = Math.cos(r * 0.42 - k * 1.1) * Math.exp(-r / 90.0);
			return s > 0.55 ? 1 : s < -0.55 ? -1 : 0;
		}
	}

	// ====================================================================== RUST BLOOM

	/**
	 * RUST BLOOM. Veins of glowing corrosion branch out across the ground from the bomb like a crack spreading through
	 * glass; everything around them rots to rust, then the whole land does, then it all crumbles into red dust.
	 */
	public static final class Rust {
		public static final int GROW = 10, GROWN = 140, BLOOM_END = 240, CRUMBLE = 250, END = 340;
		public static final double R = 66;
		private static List<double[]> veins;

		/** How far along the veins (path length from the bomb) the corrosion has spread. */
		public static double reach(double t) {
			return R * 1.25 * smooth((t - GROW) / (double) (GROWN - GROW));
		}

		/** How far the rust has bloomed over the land between the veins. */
		public static double bloom(double t) {
			return R * smooth((t - GROWN + 20) / (double) (BLOOM_END - GROWN + 20));
		}

		/**
		 * The veins: segments {x0, z0, x1, z1, path0, path1} in the heading frame, a branching tree grown from a fixed
		 * seed (the same every time, so the server and every client draw the same).
		 */
		public static synchronized List<double[]> veins() {
			if (veins == null) {
				List<double[]> out = new ArrayList<>();
				Random rnd = new Random(0x5157L);
				for (int b = 0; b < 7; b++) {
					grow(out, rnd, 0, 0, b * Math.PI * 2 / 7 + rnd.nextDouble() * 0.5, 0, 0);
				}
				veins = out;
			}
			return veins;
		}

		private static void grow(List<double[]> out, Random rnd, double x, double z, double a, double path, int depth) {
			double len = depth == 0 ? R * (0.9 + rnd.nextDouble() * 0.3) : R * (0.25 + rnd.nextDouble() * 0.3) / depth;
			while (len > 0 && Math.hypot(x, z) < R) {
				double step = 2.5 + rnd.nextDouble() * 1.5;
				a += (rnd.nextDouble() - 0.5) * 0.7;
				double nx = x + Math.cos(a) * step, nz = z + Math.sin(a) * step;
				out.add(new double[]{x, z, nx, nz, path, path + step});
				x = nx;
				z = nz;
				path += step;
				len -= step;
				if (depth < 2 && rnd.nextDouble() < 0.16) {
					grow(out, rnd, x, z, a + (rnd.nextBoolean() ? 1 : -1) * (0.5 + rnd.nextDouble() * 0.5), path, depth + 1);
				}
			}
		}
	}

	// ====================================================================== HOURGLASS

	/**
	 * HOURGLASS. A great hourglass of glass and brass stands in the sky over the bomb, and its sand pours down in a
	 * single stream, building a dune that buries the land. Then it turns over - and the sand streams back up into it,
	 * and the land under the dune goes with it, leaving a pit where the dune stood.
	 */
	public static final class Hourglass {
		public static final int APPEAR = 40, POUR = 50, POURED = 250, FLIP = 262, FLIPPED = 300, DRINK = 305, DRUNK = 430, END = 470;
		public static final double SKY = 78, HALF = 22, BULB = 13, DUNE_R = 34, DUNE_H = 17, PIT_R = 30, PIT_D = 13;

		public static double poured(double t) {
			return clamp01((t - POUR) / (double) (POURED - POUR));
		}

		public static double drunk(double t) {
			return clamp01((t - DRINK) / (double) (DRUNK - DRINK));
		}

		/** Height of the dune at radius {@code r} once {@code p} (0..1) of the sand has fallen: a cone that grows and spreads. */
		public static double dune(double r, double p) {
			double rr = DUNE_R * Math.sqrt(p), h = DUNE_H * Math.sqrt(p);
			if (rr < 1 || r >= rr) {
				return 0;
			}
			double u = r / rr;
			return h * (1 - u) * (1 - u * 0.35);
		}

		/** The glass's turn as it flips over (radians, about its heading-right axis). */
		public static double turn(double t) {
			return Math.PI * smooth((t - FLIP) / (double) (FLIPPED - FLIP));
		}
	}

	// ====================================================================== QUICKSILVER

	/**
	 * QUICKSILVER. Beads of mercury rain out of a clear sky and everything they touch turns to mirror. They run together
	 * and climb into a trembling sphere of liquid metal over the bomb, which swallows the land under it, shudders - and
	 * bursts, a ring wave of quicksilver rolling out and silvering everything it passes.
	 */
	public static final class Quick {
		public static final int RAIN = 0, RAINED = 110, GATHER = 110, GATHERED = 200, BURST = 250, END = 340;
		public static final double R = 40, Y = 26, SPHERE = 13, WAVE_R = 74, WAVE_SPEED = 1.7;

		public static double radius(double t) {
			if (t < GATHER) {
				return 0;
			}
			if (t < BURST) {
				return SPHERE * Math.cbrt(smooth((t - GATHER) / (double) (GATHERED - GATHER)));
			}
			return SPHERE * Math.max(0, 1 - (t - BURST) / 6.0);
		}

		/** The sphere's wobble at a direction (0..1 scale factor), growing as it nears bursting. */
		public static double wobble(double t, double theta, double phi) {
			double k = smooth((t - GATHERED) / (double) (BURST - GATHERED));
			return 1 + (0.05 + 0.18 * k) * Math.sin(3 * theta + t * 0.35) * Math.sin(2 * phi + t * 0.27) + 0.04 * Math.sin(t * 0.6);
		}

		public static double wave(double t) {
			return t < BURST ? 0 : Math.min(WAVE_R, (t - BURST) * WAVE_SPEED);
		}
	}

	// ====================================================================== STAR CHART

	/**
	 * STAR CHART. Night comes down in the middle of the day. Twelve stars light up over the land and lines of light join
	 * them into an archer; the archer draws and looses an arrow of starlight into the bomb. Then the stars themselves
	 * fall, one after another, and strike the land in the archer's shape, leaving the constellation burned into it.
	 */
	public static final class Stars {
		public static final int NIGHT = 0, LIT = 50, LINES = 110, DRAW = 170, LOOSE = 222, HIT = 238, FALL = 262, EVERY = 9,
				END = 262 + 12 * 9 + 90;
		/** Where the figure stands in the sky (ahead of the bomb, high), its size, and how big it lies on the ground. */
		public static final double AHEAD = 150, HIGH = 95, SIZE = 58, GROUND = 62, CRATER = 5;
		/** The archer: x across (to the right), y up, both -1..1. 0 head, 1-2 shoulders, 3-4 hips, 5-6 feet, 7 bow top, 8 bow bottom, 9 bow grip, 10 draw hand, 11 arrow tip. */
		public static final double[][] STAR = {{-0.1, 0.92}, {-0.32, 0.6}, {0.18, 0.62}, {-0.2, -0.08}, {0.12, -0.1}, {-0.38, -0.88}, {0.32, -0.9},
				{0.62, 0.98}, {0.66, -0.28}, {0.78, 0.36}, {-0.42, 0.42}, {0.98, 0.38}};
		public static final int[][] LINE = {{0, 1}, {0, 2}, {1, 3}, {2, 4}, {3, 4}, {3, 5}, {4, 6}, {2, 9}, {7, 9}, {9, 8}, {1, 10}, {10, 11}};

		/** Order the stars fall in (the arrow tip and bow first, the feet last). */
		public static final int[] ORDER = {11, 7, 8, 9, 0, 2, 1, 10, 4, 3, 6, 5};

		public static int falls(int star) {
			for (int i = 0; i < ORDER.length; i++) {
				if (ORDER[i] == star) {
					return FALL + i * EVERY;
				}
			}
			return FALL;
		}

		/** A star in the sky, in the heading frame. During the draw the hand and the arrow tip are pulled back. */
		public static Vec3d sky(int i, double t) {
			double x = STAR[i][0], y = STAR[i][1];
			if (i == 10 || i == 11) {
				double pull = smooth((t - DRAW) / (double) (LOOSE - DRAW - 8)) * (t < LOOSE ? 1 : 0);
				x -= pull * 0.32;
			}
			return new Vec3d(AHEAD, HIGH + y * SIZE, x * SIZE);
		}

		/** Where a star lands, in the heading frame: the figure laid flat on the land, head forward. */
		public static Vec3d ground(int i) {
			return new Vec3d(STAR[i][1] * GROUND, 0, STAR[i][0] * GROUND);
		}

		public static double brightness(int i, double t) {
			return smooth((t - LIT - i * 4) / 18.0);
		}
	}

	// ====================================================================== SPOREFALL

	/**
	 * SPOREFALL. The ground heaves and a mushroom the size of a tower bursts up out of it, a ring of smaller ones round it,
	 * while the land for ninety blocks goes over to mycelium and the trees rot into fungus. Then the cap lets go its
	 * spores: a glowing cloud that rolls out over everything and drifts there, choking whatever breathes.
	 */
	public static final class Spore {
		public static final int HEAVE = 0, STEM = 40, STEMMED = 140, CAP = 130, CAPPED = 190, RING = 110, RINGED = 200, MYC = 50, MYCED = 250,
				BURST = 262, DRIFT = 420, END = 440;
		public static final double STEM_H = 44, STEM_R = 5, CAP_R = 21, CAP_H = 11, R = 90, RING_R = 36;

		public static double stem(double t) {
			return STEM_H * smooth((t - STEM) / (double) (STEMMED - STEM));
		}

		public static double cap(double t) {
			return smooth((t - CAP) / (double) (CAPPED - CAP));
		}

		public static double myc(double t) {
			return R * smooth((t - MYC) / (double) (MYCED - MYC));
		}

		/** The small mushrooms round the big one: {forward, right, height, cap radius}. */
		public static double[] small(int k) {
			double a = k * Math.PI * 2 / 8 + 0.4;
			double r = RING_R + FossilShapes.hash(k, 3) * 10;
			return new double[]{Math.cos(a) * r, Math.sin(a) * r, 11 + FossilShapes.hash(k, 5) * 9, 5 + FossilShapes.hash(k, 7) * 3};
		}
	}

	// ====================================================================== GRAZING COMET

	/**
	 * GRAZING COMET. A comet comes in low over the horizon, its tail across half the sky, and skims the land: its icy head
	 * ploughs a furrow three hundred blocks long, freezing everything its tail passes over, and at the end of its run it
	 * hits a rise and shatters into a storm of ice.
	 */
	public static final class Comet {
		public static final int APPROACH = 0, GRAZE = 150, SHATTER = 200, END = 330;
		public static final double FROM = -150, TO = 150, NUCLEUS = 6, W = 9, FROST = 30;

		/** The nucleus's position in the heading frame (x along its run, y over the ground). */
		public static Vec3d head(double t) {
			if (t < GRAZE) {
				double u = t / GRAZE;
				// From far off and high in the sky, curving down to meet the ground at the start of the furrow.
				double x = FROM - 900 * Math.pow(1 - u, 1.6);
				double y = NUCLEUS - 1 + 420 * Math.pow(1 - u, 2.2);
				return new Vec3d(x, y, 0);
			}
			double u = clamp01((t - GRAZE) / (double) (SHATTER - GRAZE));
			return new Vec3d(FROM + (TO - FROM) * u, NUCLEUS - 2 - Math.sin(u * Math.PI) * 1.5, 0);
		}

		/** Its velocity (blocks a tick), for the tail and the spray. */
		public static Vec3d velocity(double t) {
			return head(t + 1).subtract(head(t));
		}
	}

	// ====================================================================== HIVE QUEEN

	/**
	 * HIVE QUEEN. Honeycomb breaks up out of the ground: hexagonal walls of wax rise across the land in a widening
	 * lattice, honey pooling in the cells. A swarm of golden light pours up out of them and gathers into a queen bee
	 * as big as a house, who hangs there humming - then dives, and stings the land, sealing it under a dome of comb.
	 */
	public static final class Hive {
		public static final int COMB = 40, COMBED = 170, SWARM = 90, GATHERED = 200, DIVE = 222, STING = 246, DOME = 246, DOMED = 300, END = 380;
		public static final double R = 72, CELL = 6.5, WALL = 1.0, HOVER = 58, DOME_R = 15, QUEEN = 1.0;

		public static double front(double t) {
			return R * smooth((t - COMB) / (double) (COMBED - COMB));
		}

		/**
		 * The hex cell a point falls in (pointy-topped axial grid), and how near its wall the point is: returns {cell q,
		 * cell r, 0..1 distance to the wall (1 = on it)}.
		 */
		public static double[] cell(double x, double z) {
			double q = (Math.sqrt(3) / 3 * x - 1.0 / 3 * z) / CELL, r = (2.0 / 3 * z) / CELL;
			double cx = q, cz = r, cy = -q - r;
			double rx = Math.round(cx), rz = Math.round(cz), ry = Math.round(cy);
			double dx = Math.abs(rx - cx), dy = Math.abs(ry - cy), dz = Math.abs(rz - cz);
			if (dx > dy && dx > dz) {
				rx = -ry - rz;
			} else if (dy > dz) {
				ry = -rx - rz;
			} else {
				rz = -rx - ry;
			}
			// Distance from the cell's centre, in units of its inner radius (1 on the wall).
			double px = CELL * Math.sqrt(3) * (rx + rz / 2), pz = CELL * 1.5 * rz;
			double lx = Math.abs(x - px), lz = Math.abs(z - pz);
			double d = Math.max(lx, lx * 0.5 + lz * 0.866) / (CELL * 0.866);
			return new double[]{rx, rz, d};
		}

		/** The queen's position over the land in the heading frame. */
		public static Vec3d queen(double t) {
			if (t < DIVE) {
				double u = smooth((t - SWARM) / (double) (GATHERED - SWARM));
				return new Vec3d(Math.sin(t * 0.03) * 6, HOVER * u + 6 + Math.sin(t * 0.08) * 1.5, Math.cos(t * 0.025) * 6);
			}
			double u = clamp01((t - DIVE) / (double) (STING - DIVE));
			Vec3d from = new Vec3d(Math.sin(DIVE * 0.03) * 6, HOVER + 6, Math.cos(DIVE * 0.025) * 6);
			return from.multiply(1 - u * u).add(0, 2 * u * u, 0);
		}
	}

	// ====================================================================== GEARSTORM

	/**
	 * GEARSTORM. Brass gears as wide as a field rise up out of the ground, lying flat and meshed together, and begin to
	 * turn: their teeth grind the land into gravel in great toothed rings. They spin faster and faster until the outer
	 * six tear free, stand on edge and roll away across the land like saw blades, cutting straight furrows; the great
	 * gear in the middle rises and slams back down, stamping a cog into the earth.
	 */
	public static final class Gears {
		public static final int RISE = 0, RISEN = 60, GRIND = 60, LAUNCH = 210, LAUNCHED = 270, LIFT = 270, SLAM = 306, END = 380;
		public static final double BIG = 20, SMALL = 11, RUN = 90, LIFT_H = 42;
		public static final int TEETH_BIG = 24, TEETH_SMALL = 14;

		/** Gear {@code k}: {forward, right, radius, teeth, spin sign}. 0 is the big one in the middle. */
		public static double[] gear(int k) {
			if (k == 0) {
				return new double[]{0, 0, BIG, TEETH_BIG, 1};
			}
			double a = (k - 1) * Math.PI / 3 + 0.2;
			double d = BIG + SMALL + 0.6;
			return new double[]{Math.cos(a) * d, Math.sin(a) * d, SMALL, TEETH_SMALL, -1};
		}

		/** How far gear {@code k} has turned (radians), speeding up through the grind. */
		public static double turn(int k, double t) {
			double[] g = gear(k);
			double s = Math.max(0, t - GRIND);
			double angle = (0.004 * s + 0.00012 * s * s) * BIG / g[2] * g[4];
			// Meshed: the small gears are offset half a tooth so the teeth interleave.
			return angle + (k == 0 ? 0 : Math.PI / g[3] + (k - 1) * Math.PI / 3 * (BIG / g[2] - 1));
		}

		/** Height of a gear's face over the ground as it rises out of it. */
		public static double rise(double t) {
			return -3 + 4 * smooth((t - RISE) / (double) (RISEN - RISE));
		}

		/** How far an outer gear has rolled out along its spoke once launched. */
		public static double rolled(double t) {
			double u = clamp01((t - LAUNCH) / (double) (LAUNCHED - LAUNCH));
			return RUN * u * u;
		}

		/** Height of the big gear as it lifts and slams. */
		public static double lift(double t) {
			if (t < LIFT) {
				return rise(t);
			}
			if (t < SLAM - 8) {
				return 1 + LIFT_H * smooth((t - LIFT) / (double) (SLAM - 8 - LIFT));
			}
			double u = clamp01((t - (SLAM - 8)) / 8.0);
			return 1 + LIFT_H * (1 - u * u) - 3 * u * u;
		}
	}

	// ====================================================================== DOMINO EFFECT

	/**
	 * DOMINO EFFECT. A finger of light comes down out of the sky and gives the middle of the city a push - and every
	 * building in it goes over, one knocking down the next, a fall spiralling out through the streets until the whole
	 * city is lying on its side.
	 */
	public static final class Domino {
		public static final int PUSH = 0, TOUCH = 46, START = 50, END_MAX = 600;
		public static final double R = 115, PITCH = 26, SPEED = 1.15;

		/**
		 * Where a column comes in the chain: its distance along the spiral the fall runs out along (an Archimedean
		 * spiral, one turn every {@link #PITCH} blocks).
		 */
		public static double key(double fwd, double right) {
			double r = Math.hypot(fwd, right);
			double a = Math.atan2(right, fwd);
			if (a < 0) {
				a += Math.PI * 2;
			}
			double turns = Math.max(0, Math.floor((r - a / (Math.PI * 2) * PITCH) / PITCH + 0.5));
			double theta = a + turns * Math.PI * 2;
			// Arc length along the spiral to here, roughly: the turns already run plus the way round this one.
			return 0.5 * PITCH / (Math.PI * 2) * theta * theta;
		}

		/** The direction a column falls: along the spiral, the way the chain is running. */
		public static double[] fall(double fwd, double right) {
			double r = Math.max(1, Math.hypot(fwd, right));
			double tx = -right / r, tz = fwd / r;
			double ox = fwd / r, oz = right / r;
			double k = PITCH / (Math.PI * 2 * r);
			double dx = tx + ox * k, dz = tz + oz * k;
			double l = Math.hypot(dx, dz);
			return new double[]{dx / l, dz / l};
		}

		/** How far along the chain (in {@link #key} units) the fall has run: slow at first, gathering pace. */
		public static double front(double t) {
			double s = Math.max(0, t - START);
			return s * SPEED * 4.5 + s * s * 0.012;
		}
	}

	// ====================================================================== GLASS REQUIEM

	/**
	 * GLASS REQUIEM. A choir of light stands round the city and begins to sing; as the note swells, the city turns to
	 * glass - every wall, roof and tree, stained the colour it was - spreading out from the middle. The note holds. Then
	 * a single high note, and the whole glass city shatters.
	 */
	public static final class Requiem {
		public static final int CHOIR = 0, SUNG = 60, VITRIFY = 60, VITRIFIED = 210, NOTE = 245, SHATTERED = 330, END = 380;
		public static final double R = 115, CHOIR_R = 128;
		public static final int VOICES = 12;

		public static double vitrified(double t) {
			return R * smooth((t - VITRIFY) / (double) (VITRIFIED - VITRIFY));
		}

		public static double shattered(double t) {
			return R * smooth((t - NOTE) / (double) (SHATTERED - NOTE));
		}
	}
}
