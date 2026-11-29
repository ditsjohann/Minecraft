package com.armageddon.client.fx;

import com.armageddon.client.render.FxDraw;
import com.armageddon.client.render.FxRenderLayers;
import com.armageddon.client.vfx.FxEngine;
import com.armageddon.network.FxPayload;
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
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Client parts of the twelve curiosities: the folding sheet of land, the great bell, the rust veins, the hourglass, the
 * quicksilver sphere, the star chart, the spore cloud, the comet, the hive queen, the gears, the finger of light and the
 * choir. Timing and geometry from {@link CurioShapes}, shared with the server.
 */
final class CurioFx {
	private CurioFx() {
	}

	static FxEffect create(int kind, Vec3d a, Vec3d b, FxPayload p) {
		return switch (kind) {
			case 76 -> new OrigamiFx(a, b, p.duration());
			case 77 -> new BellFx(a, b, p.duration());
			case 78 -> new RustFx(a, b, p.duration());
			case 79 -> new HourglassFx(a, b, p.duration());
			case 80 -> new QuickFx(a, b, p.duration());
			case 81 -> new StarsFx(a, b, p.duration());
			case 82 -> new SporeFx(a, b, p.duration());
			case 83 -> new CometFx(a, b, p.duration());
			case 84 -> new QueenFx(a, b, p.duration());
			case 85 -> new GearsFx(a, b, p.duration());
			case 86 -> new FingerFx(a, b, p.duration());
			case 87 -> new ChoirFx(a, b, p.duration());
			default -> null;
		};
	}

	private static final Vec3d UP = new Vec3d(0, 1, 0);

	private static Vec3d unit(Vec3d h) {
		return h.lengthSquared() < 1.0E-4 ? new Vec3d(1, 0, 0) : new Vec3d(h.x, 0, h.z).normalize();
	}

	private static float smooth(double u) {
		return (float) CurioShapes.smooth(u);
	}

	/** In and out: 0 before {@code a}, 1 from {@code a + in} to {@code b - out}, 0 after {@code b}. */
	private static float window(double t, double a, double in, double b, double out) {
		return smooth((t - a) / in) * (1 - smooth((t - (b - out)) / out));
	}

	private static int lit(int rgb, Vec3d n) {
		return Solids.scale(rgb, Solids.light(n));
	}

	/** A quad both ways round, so it shows from either side whatever the layer culls. */
	private static void quad2(VertexConsumer vc, Matrix4f m, Vec3d a, Vec3d b, Vec3d c, Vec3d d, int rgb, float alpha) {
		Solids.quad(vc, m, a, b, c, d, rgb, alpha);
		Solids.quad(vc, m, d, c, b, a, rgb, alpha);
	}

	/**
	 * A surface of revolution round {@code axis} through {@code base}: rings at heights {@code ys} with radii
	 * {@code rs}; {@code e1}, {@code e2} span the plane square to the axis.
	 */
	private static void lathe(VertexConsumer vc, Matrix4f m, Vec3d base, Vec3d axis, Vec3d e1, Vec3d e2, double[] ys, double[] rs, int segs,
			java.util.function.IntUnaryOperator band, float alpha, boolean lit) {
		for (int i = 0; i + 1 < ys.length; i++) {
			int rgb = band.applyAsInt(i);
			double dr = rs[i + 1] - rs[i], dy = ys[i + 1] - ys[i];
			for (int j = 0; j < segs; j++) {
				double a0 = MathHelper.TAU * j / segs, a1 = MathHelper.TAU * (j + 1) / segs;
				Vec3d r0 = e1.multiply(Math.cos(a0)).add(e2.multiply(Math.sin(a0))), r1 = e1.multiply(Math.cos(a1)).add(e2.multiply(Math.sin(a1)));
				Vec3d p00 = base.add(axis.multiply(ys[i])).add(r0.multiply(rs[i])), p01 = base.add(axis.multiply(ys[i])).add(r1.multiply(rs[i]));
				Vec3d p10 = base.add(axis.multiply(ys[i + 1])).add(r0.multiply(rs[i + 1])), p11 = base.add(axis.multiply(ys[i + 1])).add(r1.multiply(rs[i + 1]));
				int col = rgb;
				if (lit) {
					Vec3d mid = r0.add(r1).normalize();
					Vec3d n = mid.multiply(dy).subtract(axis.multiply(dr));
					col = lit(rgb, n.lengthSquared() < 1.0E-6 ? axis : n.normalize());
				}
				quad2(vc, m, p00, p01, p11, p10, col, alpha);
			}
		}
	}

	/** An ellipsoid on any three axes (unit, at right angles): semi-axes {@code a}, {@code b}, {@code c} along them. */
	private static void blob(VertexConsumer vc, Matrix4f m, Vec3d c, Vec3d ax, Vec3d ay, Vec3d az, double a, double b, double cc, int lat, int lon,
			Solids.Cell cell, float alpha) {
		for (int i = 0; i < lat; i++) {
			double t0 = Math.PI * i / lat - Math.PI / 2, t1 = Math.PI * (i + 1) / lat - Math.PI / 2;
			for (int j = 0; j < lon; j++) {
				double p0 = MathHelper.TAU * j / lon, p1 = MathHelper.TAU * (j + 1) / lon;
				Vec3d mid = Solids.unit((t0 + t1) / 2, (p0 + p1) / 2);
				Vec3d wn = ax.multiply(mid.x / a).add(ay.multiply(mid.y / b)).add(az.multiply(mid.z / cc)).normalize();
				int col = lit(cell.color(i, j, mid), wn);
				Vec3d[] q = {Solids.unit(t0, p0), Solids.unit(t0, p1), Solids.unit(t1, p1), Solids.unit(t1, p0)};
				Vec3d[] w = new Vec3d[4];
				for (int k = 0; k < 4; k++) {
					w[k] = c.add(ax.multiply(q[k].x * a)).add(ay.multiply(q[k].y * b)).add(az.multiply(q[k].z * cc));
				}
				Solids.quad(vc, m, w[0], w[1], w[2], w[3], col, alpha);
			}
		}
	}

	// ====================================================================== ORIGAMI

	/** The creases of light, and each strip of land as a sheet of paper lifting, turning over and coming down. */
	static final class OrigamiFx extends FxEffect {
		private static final int[] LAND = {0x5E8A3A, 0x6C9644, 0x557E34, 0x7A6A48, 0x648E40};
		private static final int PAPER = 0xF2F0EA, PAPER_SHADE = 0xD8D4CA, CREASE = 0xFFF8E8;
		private final Vec3d c, h;
		private final double[] gy = new double[Origami.FOLDS];

		OrigamiFx(Vec3d c, Vec3d heading, int life) {
			super(Math.max(40, life));
			this.c = c;
			this.h = unit(heading);
			for (int k = 0; k < Origami.FOLDS; k++) {
				double[] ax = Origami.axes(k);
				Vec3d p = c.add(FossilShapes.frame(h, ax[2] * Origami.offset(k), 0, ax[3] * Origami.offset(k)));
				gy[k] = NewFx.groundY(p.x, p.z, c.y);
			}
		}

		private Vec3d along(int k) {
			double[] ax = Origami.axes(k);
			return FossilShapes.frame(h, ax[0], 0, ax[1]);
		}

		private Vec3d normal(int k) {
			double[] ax = Origami.axes(k);
			return FossilShapes.frame(h, ax[2], 0, ax[3]);
		}

		@Override
		public boolean tick(ClientWorld world) {
			for (int k = 0; k < Origami.FOLDS; k++) {
				int t0 = Origami.begin(k);
				if (age >= t0 && age < Origami.landed(k) && age % 3 == 0) {
					// Scraps of paper shed from the lifting edge.
					double f = Origami.flip(k, age), th = Math.PI * f;
					Vec3d n = normal(k), al = along(k);
					Vec3d o = new Vec3d(c.x, gy[k], c.z).add(n.multiply(Origami.offset(k)));
					Vec3d edge = o.add(n.multiply(Math.cos(th) * Origami.W)).add(0, Math.sin(th) * Origami.W, 0)
							.add(al.multiply((world.random.nextDouble() * 2 - 1) * Origami.L));
					FxEngine.play(VfxIds.ORIGAMI_CRANES, edge.x, edge.y, edge.z, 0, 1, 0, 0.6F, 0, age * 13L + k);
				}
			}
			return super.tick(world);
		}

		@Override
		public void render(Matrix4f m, VertexConsumerProvider consumers, Vec3d cam, float td, float yaw, float pitch) {
			float a = age + td;
			VertexConsumer solid = consumers.getBuffer(FxRenderLayers.SOLID);
			VertexConsumer glow = consumers.getBuffer(FxRenderLayers.GLOW);
			for (int k = 0; k < Origami.FOLDS; k++) {
				Vec3d n = normal(k), al = along(k);
				Vec3d o = new Vec3d(c.x, gy[k] + 0.08, c.z).add(n.multiply(Origami.offset(k))).subtract(cam);
				// The crease: a line of light drawn out from its middle, burning brighter as the fold nears.
				double drawn = Origami.drawn(k, a);
				float on = (float) drawn * (1 - smooth((a - Origami.landed(k) - 6) / 20.0));
				if (on > 0.01F) {
					double half = Origami.L * drawn;
					float hot = 0.5F + 0.5F * smooth((a - Origami.begin(k) + 20) / 20.0);
					FxDraw.ribbon(glow, m, o.subtract(al.multiply(half)), o, UP, 0.5, CREASE, 0.0F, 0.9F * on * hot);
					FxDraw.ribbon(glow, m, o, o.add(al.multiply(half)), UP, 0.5, CREASE, 0.9F * on * hot, 0.0F);
					FxDraw.ribbon(glow, m, o.subtract(al.multiply(half)), o.add(al.multiply(half)), UP, 2.4, 0xFFE0A0, 0.18F * on * hot, 0.18F * on * hot);
				}
				// The sheet: hinged on the crease, land on top and paper underneath, turning over.
				if (a >= Origami.begin(k) && a < Origami.landed(k) + 1) {
					double th = Math.PI * Origami.flip(k, a);
					// A little curl in the sheet as it goes over, strongest half way.
					double curl = Math.sin(th) * 0.35;
					int na = 12, nw = 6;
					Vec3d[][] pts = new Vec3d[na + 1][nw + 1];
					Vec3d[][] nrm = new Vec3d[na + 1][nw + 1];
					for (int i = 0; i <= na; i++) {
						double s = (i / (double) na * 2 - 1) * Origami.L;
						for (int j = 0; j <= nw; j++) {
							double w = j / (double) nw * Origami.W;
							double ang = th * (1 + curl * w / Origami.W);
							pts[i][j] = o.add(al.multiply(s)).add(n.multiply(Math.cos(ang) * w)).add(0, Math.sin(ang) * w, 0);
							nrm[i][j] = n.multiply(-Math.sin(ang)).add(0, Math.cos(ang), 0);
						}
					}
					for (int i = 0; i < na; i++) {
						for (int j = 0; j < nw; j++) {
							Vec3d nn = nrm[i][j].multiply(0.25);
							int land = LAND[(int) (Solids.hash(i * 7 + k, j * 3) * LAND.length) % LAND.length];
							Vec3d p00 = pts[i][j], p01 = pts[i][j + 1], p11 = pts[i + 1][j + 1], p10 = pts[i + 1][j];
							Solids.quad(solid, m, p00.add(nn), p10.add(nn), p11.add(nn), p01.add(nn), lit(land, nrm[i][j]), 1.0F);
							Solids.quad(solid, m, p00.subtract(nn), p01.subtract(nn), p11.subtract(nn), p10.subtract(nn),
									lit((i + j) % 2 == 0 ? PAPER : PAPER_SHADE, nrm[i][j].multiply(-1)), 1.0F);
						}
					}
					// The torn edge of the land, a band of earth showing along the sheet's free edge.
					for (int i = 0; i < na; i++) {
						Vec3d e0 = pts[i][nw], e1 = pts[i + 1][nw];
						Vec3d nn = nrm[i][nw].multiply(0.25);
						quad2(solid, m, e0.add(nn), e1.add(nn), e1.subtract(nn), e0.subtract(nn), 0x6A4E30, 1.0F);
					}
				}
			}
		}
	}

	// ====================================================================== GREAT BELL

	/** The bell: a bronze lathe-turned shell on its chain, swinging as it tolls, rings of sound rolling out under it. */
	static final class BellFx extends FxEffect {
		private static final int BRONZE = 0xB07838, DARK = 0x6A4420, GOLD = 0xE8B848, INSIDE = 0x3A2410, CHAIN = 0x5A5048;
		private final Vec3d c, h, r;
		private final double[] ys = new double[17], rs = new double[17], ysIn = new double[17], rsIn = new double[17];

		BellFx(Vec3d c, Vec3d heading, int life) {
			super(Math.max(40, life));
			this.c = c;
			this.h = unit(heading);
			this.r = new Vec3d(-h.z, 0, h.x);
			for (int i = 0; i <= 16; i++) {
				double y = Bell.HEIGHT * i / 16.0;
				ys[i] = y;
				rs[i] = Bell.profile(y);
				ysIn[i] = Math.min(Bell.HEIGHT - 1.2, y);
				rsIn[i] = Math.max(0.2, Bell.profile(y) - 1.0);
			}
			rs[16] = 0.01;
			rsIn[16] = 0.01;
		}

		@Override
		public boolean tick(ClientWorld world) {
			if (age < Bell.LAND && age % 10 == 0) {
				ClientFx.light(c.add(0, Bell.y(age) + 6, 0), 1.0F, 0xFFC070);
			}
			return super.tick(world);
		}

		@Override
		public void render(Matrix4f m, VertexConsumerProvider consumers, Vec3d cam, float td, float yaw, float pitch) {
			float a = age + td;
			VertexConsumer solid = consumers.getBuffer(FxRenderLayers.SOLID);
			VertexConsumer glow = consumers.getBuffer(FxRenderLayers.GLOW);
			Vec3d[] cb = FxDraw.cameraBasis(yaw, pitch);
			Vec3d o = c.subtract(cam);
			// Rings of sound rolling out over the ground from each toll.
			for (int k = 0; k < Bell.TOLLS.length; k++) {
				double rad = Bell.ring(k, a);
				if (rad <= 0 || rad > Bell.R + 30) {
					continue;
				}
				float f = (float) (1 - rad / (Bell.R + 30));
				for (int i = 0; i < 3; i++) {
					double rr = rad - i * 5;
					if (rr > 2) {
						FxDraw.ring(glow, m, o.add(0, 0.6 + i * 0.4, 0), new Vec3d(1, 0, 0), new Vec3d(0, 0, 1), rr - 1.2, rr + 1.2, 0xFFD898, 0.0F,
								0.5F * f / (i + 1), 0.0F, 96);
					}
				}
				// And one standing up off the mouth, a ripple in the air.
				double up = Math.min(rad, 40);
				FxDraw.ring(glow, m, o.add(0, Bell.HOVER - up * 0.15, 0), new Vec3d(1, 0, 0), new Vec3d(0, 0, 1), Bell.MOUTH + up * 0.6,
						Bell.MOUTH + up * 0.6 + 2, 0xFFF0C8, 0.0F, 0.35F * (float) (1 - up / 40), 0.0F, 64);
			}
			if (a >= Bell.LAND + 1) {
				return;
			}
			// The bell hangs from its crown; it swings about the axis square to the heading.
			double sw = Bell.swing(a);
			double my = Bell.y(a);
			Vec3d crown = o.add(0, my + Bell.HEIGHT, 0);
			Vec3d axis = Solids.rotate(UP, r, sw), e1 = Solids.rotate(h, r, sw);
			Vec3d mouth = crown.subtract(axis.multiply(Bell.HEIGHT));
			lathe(solid, m, mouth, axis, e1, r, ys, rs, 40, i -> i == 0 ? GOLD : i == 4 || i == 9 ? DARK : BRONZE, 1.0F, true);
			lathe(solid, m, mouth, axis, e1, r, ysIn, rsIn, 32, i -> INSIDE, 1.0F, false);
			// The lip: a heavy gold roll round the mouth.
			Solids.tube(solid, m, mouth.subtract(axis.multiply(0.4)), mouth.add(axis.multiply(0.8)), Bell.profile(0) + 0.6, Bell.profile(0.4) + 0.5, 40, GOLD,
					1.0F, true);
			// Crown loops and the chain going up into the clouds.
			Solids.tube(solid, m, crown, crown.add(axis.multiply(2.4)), 1.6, 1.2, 12, DARK, 1.0F, true);
			// The clapper: hangs straight down, lagging the bell's swing.
			Vec3d hang = Solids.rotate(UP, r, sw * 0.4).multiply(-1);
			Vec3d knob = crown.subtract(axis.multiply(1.5)).add(hang.multiply(Bell.HEIGHT - 2.5));
			Solids.tube(solid, m, crown.subtract(axis.multiply(1.5)), knob, 0.6, 0.6, 8, DARK, 1.0F, true);
			Solids.sphere(solid, m, knob, 1.9, DARK, 8, 12, true);
			Vec3d top = crown.add(axis.multiply(2.4));
			if (a < Bell.FALL) {
				chain(solid, m, top, top.add(0, Bell.SKY + 260, 0));
			} else {
				// Snapped: the end whips away upward.
				double u = (a - Bell.FALL) / 20.0;
				Vec3d end = top.add(0, 14 + u * u * 80, 0);
				chain(solid, m, end, end.add(0, 260, 0));
			}
			// The crack running down its side once it has broken, glowing hot.
			if (a >= Bell.FALL - 6) {
				float cr = smooth((a - Bell.FALL + 6) / 6.0);
				Vec3d side = e1.multiply(-1);
				Vec3d prev = null;
				for (int i = 2; i <= 13; i++) {
					double y = i;
					double off = Math.sin(i * 1.7) * 0.25;
					Vec3d p = mouth.add(axis.multiply(y)).add(Solids.rotate(side, axis, off).multiply(Bell.profile(y) + 0.1));
					if (prev != null && i <= 2 + 11 * cr) {
						FxDraw.ribbon(glow, m, prev, p, Vec3d.ZERO, 0.5, 0xFFB050, 0.9F, 0.9F);
					}
					prev = p;
				}
			}
			// The ground glows under the bell when it tolls.
			float tolled = 0;
			for (int t0 : Bell.TOLLS) {
				tolled = Math.max(tolled, window(a, t0 - 2, 2, t0 + 24, 20));
			}
			if (tolled > 0.01F) {
				FxKit.halo(consumers, m, cb, mouth.add(axis.multiply(Bell.HEIGHT * 0.4)), 26, 0xFFC878, 0.35F * tolled);
			}
		}

		private static void chain(VertexConsumer vc, Matrix4f m, Vec3d a, Vec3d b) {
			Vec3d d = b.subtract(a);
			double len = d.length();
			Vec3d dir = d.multiply(1 / len);
			double link = 3.0;
			int n = (int) Math.min(40, len / link);
			for (int i = 0; i < n; i++) {
				Vec3d p0 = a.add(dir.multiply(i * link)), p1 = a.add(dir.multiply((i + 1) * link));
				Vec3d side = (i % 2 == 0 ? new Vec3d(1, 0, 0) : new Vec3d(0, 0, 1)).multiply(0.9);
				Solids.tube(vc, m, p0.add(side), p1.add(side), 0.35, 0.35, 5, CHAIN, 1.0F, true);
				Solids.tube(vc, m, p0.subtract(side), p1.subtract(side), 0.35, 0.35, 5, CHAIN, 1.0F, true);
				Solids.tube(vc, m, p0.add(side), p0.subtract(side), 0.35, 0.35, 5, CHAIN, 1.0F, true);
			}
			if (n * link < len) {
				Solids.tube(vc, m, a.add(dir.multiply(n * link)), b, 0.8, 0.8, 6, CHAIN, 1.0F, true);
			}
		}
	}

	// ====================================================================== RUST BLOOM

	/** The veins of corrosion glowing across the ground, hot at their growing tips, cooling as the bloom follows them. */
	static final class RustFx extends FxEffect {
		private final Vec3d c, h;
		private final List<double[]> veins = Rust.veins();
		private final double[] y0, y1;

		RustFx(Vec3d c, Vec3d heading, int life) {
			super(Math.max(40, life));
			this.c = c;
			this.h = unit(heading);
			y0 = new double[veins.size()];
			y1 = new double[veins.size()];
			level();
		}

		private void level() {
			for (int i = 0; i < veins.size(); i++) {
				double[] s = veins.get(i);
				Vec3d a = c.add(FossilShapes.frame(h, s[0], 0, s[1])), b = c.add(FossilShapes.frame(h, s[2], 0, s[3]));
				y0[i] = NewFx.groundY(a.x, a.z, c.y);
				y1[i] = NewFx.groundY(b.x, b.z, c.y);
			}
		}

		@Override
		public boolean tick(ClientWorld world) {
			if (age % 20 == 0) {
				level();
			}
			return super.tick(world);
		}

		@Override
		public void render(Matrix4f m, VertexConsumerProvider consumers, Vec3d cam, float td, float yaw, float pitch) {
			float a = age + td;
			float on = 1 - smooth((a - Rust.CRUMBLE) / 40.0);
			if (on < 0.01F) {
				return;
			}
			VertexConsumer glow = consumers.getBuffer(FxRenderLayers.GLOW);
			Vec3d[] cb = FxDraw.cameraBasis(yaw, pitch);
			double reach = Rust.reach(a), bloom = Rust.bloom(a);
			for (int i = 0; i < veins.size(); i++) {
				double[] s = veins.get(i);
				if (s[4] >= reach) {
					continue;
				}
				double u = Math.min(1, (reach - s[4]) / (s[5] - s[4]));
				Vec3d pa = c.add(FossilShapes.frame(h, s[0], 0, s[1]));
				Vec3d pb = c.add(FossilShapes.frame(h, s[2], 0, s[3]));
				Vec3d A = new Vec3d(pa.x, y0[i] + 0.12, pa.z).subtract(cam);
				Vec3d B0 = new Vec3d(pb.x, y1[i] + 0.12, pb.z).subtract(cam);
				Vec3d B = A.add(B0.subtract(A).multiply(u));
				// Hot where it has just reached, dull red once the bloom has caught up with it.
				double age = reach - s[5];
				float hot = (float) MathHelper.clamp(1 - age / 30.0, 0.25, 1.0);
				double dist = Math.hypot(s[0], s[1]);
				float cooled = dist < bloom ? 0.45F : 1.0F;
				double w = 0.9 + Math.max(0, 1 - s[4] / 50.0) * 0.9;
				int rgb = hot > 0.7 ? 0xFFA040 : 0xFF5A18;
				FxDraw.ribbon(glow, m, A, B, UP, w, rgb, 0.85F * on * hot * cooled, 0.85F * on * hot * cooled);
				FxDraw.ribbon(glow, m, A, B, UP, w * 3.2, 0xC03008, 0.18F * on * cooled, 0.18F * on * cooled);
				if (u < 1) {
					FxKit.halo(consumers, m, cb, B.add(0, 0.5, 0), 2.6, 0xFFB050, 0.6F * on);
				}
			}
			// The heart of it, where the veins start.
			FxKit.halo(consumers, m, cb, c.subtract(cam).add(0, 1, 0), 9, 0xFF6A20, 0.4F * on * smooth(a / 20.0));
		}
	}

	// ====================================================================== HOURGLASS

	/** The hourglass: two glass bulbs in a brass frame, the sand running down out of it, then - turned over - back up. */
	static final class HourglassFx extends FxEffect {
		private static final int BRASS = 0xC89A40, BRASS_DARK = 0x7A5A22, SAND = 0xE0C47E, SAND_DARK = 0xC8A862, GLASS = 0xC8E4F0;
		private static final int N = 14;
		private final Vec3d c, h, r;
		private final double[] ys = new double[N + 1], rs = new double[N + 1];

		HourglassFx(Vec3d c, Vec3d heading, int life) {
			super(Math.max(40, life));
			this.c = c;
			this.h = unit(heading);
			this.r = new Vec3d(-h.z, 0, h.x);
			for (int i = 0; i <= N; i++) {
				ys[i] = Hourglass.HALF * i / N;
				rs[i] = bulb(ys[i]);
			}
		}

		/** The glass's radius at height {@code y} from the neck (0) to the cap (HALF). */
		private static double bulb(double y) {
			double u = MathHelper.clamp(y / Hourglass.HALF, 0, 1);
			return 0.9 + (Hourglass.BULB - 0.9) * Math.pow(Math.sin(Math.PI * Math.min(1, u * 1.08)), 0.75) * (u > 0.92 ? 1 - (u - 0.92) * 3 : 1);
		}

		@Override
		public boolean tick(ClientWorld world) {
			if (age % 8 == 0 && age > Hourglass.APPEAR / 2) {
				ClientFx.light(c.add(0, Hourglass.SKY, 0), 1.2F, 0xFFE0A0);
			}
			return super.tick(world);
		}

		@Override
		public void render(Matrix4f m, VertexConsumerProvider consumers, Vec3d cam, float td, float yaw, float pitch) {
			float a = age + td;
			float on = smooth(a / Hourglass.APPEAR) * (1 - smooth((a - Hourglass.DRUNK - 10) / 30.0));
			if (on < 0.01F) {
				return;
			}
			VertexConsumer solid = consumers.getBuffer(FxRenderLayers.SOLID);
			VertexConsumer shade = consumers.getBuffer(FxRenderLayers.SHADE);
			VertexConsumer glow = consumers.getBuffer(FxRenderLayers.GLOW);
			Vec3d[] cb = FxDraw.cameraBasis(yaw, pitch);
			Vec3d centre = c.subtract(cam).add(0, Hourglass.SKY + (1 - on) * 40, 0);
			double turn = Hourglass.turn(a);
			Vec3d up = Solids.rotate(UP, r, turn), fwd = Solids.rotate(h, r, turn);
			double sc = 0.4 + 0.6 * on;
			// The brass caps and the four posts between them.
			for (int s = -1; s <= 1; s += 2) {
				Vec3d cap = centre.add(up.multiply(s * (Hourglass.HALF + 0.5) * sc));
				Solids.tube(solid, m, cap.subtract(up.multiply(1.0 * sc)), cap.add(up.multiply(1.0 * sc)), (Hourglass.BULB + 2.5) * sc, (Hourglass.BULB + 2.5) * sc,
						6, BRASS, 1.0F, true);
				Solids.tube(solid, m, cap.add(up.multiply(s * 1.0 * sc)), cap.add(up.multiply(s * 1.0 * sc)).add(up.multiply(s * 0.6 * sc)), (Hourglass.BULB + 1.5) * sc,
						(Hourglass.BULB + 0.5) * sc, 6, BRASS_DARK, 1.0F, true);
			}
			for (int k = 0; k < 6; k++) {
				double ang = k * Math.PI / 3 + Math.PI / 6;
				Vec3d off = fwd.multiply(Math.cos(ang)).add(r.multiply(Math.sin(ang))).multiply((Hourglass.BULB + 1.6) * sc);
				Vec3d p0 = centre.add(off).subtract(up.multiply(Hourglass.HALF * sc)), p1 = centre.add(off).add(up.multiply(Hourglass.HALF * sc));
				Solids.tube(solid, m, p0, p1, 0.7 * sc, 0.7 * sc, 6, BRASS, 1.0F, true);
				Solids.tube(solid, m, centre.add(off.multiply(0.98)).subtract(up.multiply(1.2 * sc)), centre.add(off.multiply(0.98)).add(up.multiply(1.2 * sc)),
						1.1 * sc, 1.1 * sc, 6, BRASS_DARK, 1.0F, true);
			}
			// The sand: in the top bulb draining before the flip; in the (new) bottom bulb filling while it drinks.
			double top = 1 - Hourglass.poured(a);
			if (top > 0.01) {
				sand(solid, m, centre, up, fwd, sc, 0.6, 0.6 + (Hourglass.HALF - 2.6) * top, true);
			}
			double drunk = Hourglass.drunk(a);
			if (drunk > 0.01 && a >= Hourglass.FLIPPED) {
				// After the turn, local +up points down: the sand gathers against the cap end of the same bulb.
				sand(solid, m, centre, up, fwd, sc, Hourglass.HALF - 0.6 - (Hourglass.HALF - 2.6) * drunk, Hourglass.HALF - 0.6, false);
			}
			// The glass: two bulbs, faint, with a bright rim of light along their outline.
			for (int s = -1; s <= 1; s += 2) {
				Vec3d axis = up.multiply(s);
				double[] sy = new double[N + 1], sr = new double[N + 1];
				for (int i = 0; i <= N; i++) {
					sy[i] = ys[i] * sc;
					sr[i] = rs[i] * sc;
				}
				lathe(shade, m, centre, axis, fwd, r, sy, sr, 28, i -> GLASS, 0.16F * on, false);
				FxDraw.sphere(glow, m, centre.add(axis.multiply(Hourglass.HALF * 0.52 * sc)), Hourglass.BULB * 0.95 * sc, Vec3d.ZERO, 0xC8E8FF, 0.0F, 0.12F * on,
						10, 16);
			}
			// The stream: pouring down to the dune, or drinking back up into the glass.
			Vec3d neck = centre;
			if (a >= Hourglass.POUR && a < Hourglass.POURED) {
				double duneTop = c.y + Hourglass.dune(0, Hourglass.poured(a)) - cam.y;
				Vec3d bottom = new Vec3d(neck.x, duneTop, neck.z);
				Solids.tube(solid, m, neck, bottom, 0.55, 0.9, 8, SAND, 1.0F, true);
				FxDraw.beam(glow, m, neck, bottom, Vec3d.ZERO, 2.2, 0xFFE8B0, 0.18F);
			}
			if (a >= Hourglass.DRINK && a < Hourglass.DRUNK) {
				float d = window(a, Hourglass.DRINK, 10, Hourglass.DRUNK, 20);
				Vec3d ground = new Vec3d(neck.x, c.y - cam.y, neck.z);
				// A twisted rope of sand, wide at the ground, narrowing into the neck.
				for (int strand = 0; strand < 8; strand++) {
					Vec3d prev = null;
					for (int i = 0; i <= 32; i++) {
						double u = i / 32.0;
						double rad = (1 - u) * (1 - u) * 11 + 0.8 + Math.sin(u * 9 + strand) * 0.3;
						double ang = strand * Math.PI / 4 + u * 7 - a * 0.3;
						Vec3d p = ground.add(neck.subtract(ground).multiply(u)).add(Math.cos(ang) * rad, 0, Math.sin(ang) * rad);
						if (prev != null) {
							float al = d * (0.45F + 0.4F * (float) u);
							FxDraw.ribbon(shade, m, prev, p, Vec3d.ZERO, 1.6 + (1 - u) * 3.2, strand % 2 == 0 ? SAND : SAND_DARK, al, al);
						}
						prev = p;
					}
				}
				// The core of the rope, thickest at the ground where it tears the sand up.
				Solids.tube(solid, m, ground, ground.add(neck.subtract(ground).multiply(0.3)), 3.2 * d, 1.4 * d, 12, SAND_DARK, 1.0F, true);
				Solids.tube(solid, m, ground.add(neck.subtract(ground).multiply(0.3)), neck, 1.4 * d, 0.6 * d, 12, SAND, 1.0F, true);
				FxDraw.beam(glow, m, ground, neck, Vec3d.ZERO, 6.0, 0xFFE0A0, 0.12F * d);
			}
			FxKit.halo(consumers, m, cb, centre, 26 * sc, 0xFFE8B8, 0.18F * on);
		}

		/** Sand filling one bulb between heights {@code from} and {@code to} (from the neck along {@code up}). */
		private void sand(VertexConsumer vc, Matrix4f m, Vec3d centre, Vec3d up, Vec3d fwd, double sc, double from, double to, boolean draining) {
			int n = 8;
			double[] sy = new double[n + 1], sr = new double[n + 1];
			for (int i = 0; i <= n; i++) {
				double y = from + (to - from) * i / n;
				sy[i] = y * sc;
				sr[i] = Math.max(0.3, bulb(y) - 0.4) * sc;
			}
			// The surface dips into a funnel where it drains (or heaps into a cone as it fills).
			if (draining) {
				sr[n] *= 0.98;
			}
			lathe(vc, m, centre, up, fwd, r, sy, sr, 24, i -> i % 2 == 0 ? SAND : SAND_DARK, 1.0F, true);
			Vec3d cap = centre.add(up.multiply((draining ? to : from) * sc));
			Vec3d tip = cap.add(up.multiply((draining ? -1.4 : 1.4) * sc));
			Solids.tube(vc, m, cap, tip, sr[draining ? n : 0], 0.2, 24, SAND, 1.0F, true);
		}
	}

	// ====================================================================== QUICKSILVER

	/** The sphere of liquid metal, trembling, mirroring sky and ground; the streams that feed it; the ring wave. */
	static final class QuickFx extends FxEffect {
		private static final int SKY = 0xE6EDF4, HORIZON = 0xA8B2BE, FLOOR = 0x4A4E56, HOT = 0xFFFFFF;
		private final Vec3d c, h;
		private final double[] wave = new double[49];

		QuickFx(Vec3d c, Vec3d heading, int life) {
			super(Math.max(40, life));
			this.c = c;
			this.h = unit(heading);
		}

		private static int mirror(Vec3d n) {
			// A fake reflection: sky above, the dark land below, a bright horizon band and a hot highlight toward the sun.
			double y = n.y;
			int base = y > 0.15 ? Solids.mix(HORIZON, SKY, Math.min(1, (y - 0.15) * 1.6)) : y > -0.1 ? HORIZON : Solids.mix(HORIZON, FLOOR, Math.min(1, -(y + 0.1) * 2.2));
			double spec = Math.pow(Math.max(0, n.dotProduct(Solids.LIGHT)), 24);
			return Solids.mix(base, HOT, spec);
		}

		@Override
		public boolean tick(ClientWorld world) {
			if (age >= Quick.BURST && age < Quick.BURST + 46) {
				double rad = Quick.wave(age);
				for (int i = 0; i < 4; i++) {
					double ang = world.random.nextDouble() * MathHelper.TAU;
					double x = c.x + Math.cos(ang) * rad, z = c.z + Math.sin(ang) * rad;
					FxEngine.play(VfxIds.QUICK_SPLASH, x, NewFx.groundY(x, z, c.y), z, 0, 1, 0, 1.0F, 0, age * 23L + i);
				}
			}
			if (age >= Quick.BURST && age % 3 == 0) {
				for (int i = 0; i < wave.length; i++) {
					double ang = MathHelper.TAU * i / (wave.length - 1), rad = Quick.wave(age);
					wave[i] = NewFx.groundY(c.x + Math.cos(ang) * rad, c.z + Math.sin(ang) * rad, c.y);
				}
			}
			if (age >= Quick.GATHER && age < Quick.BURST && age % 6 == 0) {
				ClientFx.light(c.add(0, Quick.Y, 0), 1.4F, 0xD8E4F0);
			}
			return super.tick(world);
		}

		@Override
		public void render(Matrix4f m, VertexConsumerProvider consumers, Vec3d cam, float td, float yaw, float pitch) {
			float a = age + td;
			VertexConsumer solid = consumers.getBuffer(FxRenderLayers.SOLID);
			VertexConsumer shade = consumers.getBuffer(FxRenderLayers.SHADE);
			VertexConsumer glow = consumers.getBuffer(FxRenderLayers.GLOW);
			Vec3d[] cb = FxDraw.cameraBasis(yaw, pitch);
			Vec3d core = c.subtract(cam).add(0, Quick.Y, 0);
			double R = Quick.radius(a);
			if (R > 0.3) {
				int lat = 18, lon = 32;
				for (int i = 0; i < lat; i++) {
					double t0 = Math.PI * i / lat - Math.PI / 2, t1 = Math.PI * (i + 1) / lat - Math.PI / 2;
					for (int j = 0; j < lon; j++) {
						double p0 = MathHelper.TAU * j / lon, p1 = MathHelper.TAU * (j + 1) / lon;
						Vec3d q00 = Solids.unit(t0, p0).multiply(R * Quick.wobble(a, t0, p0)), q01 = Solids.unit(t0, p1).multiply(R * Quick.wobble(a, t0, p1));
						Vec3d q11 = Solids.unit(t1, p1).multiply(R * Quick.wobble(a, t1, p1)), q10 = Solids.unit(t1, p0).multiply(R * Quick.wobble(a, t1, p0));
						Vec3d n = q01.subtract(q00).crossProduct(q10.subtract(q00));
						n = n.lengthSquared() < 1.0E-8 ? Solids.unit((t0 + t1) / 2, (p0 + p1) / 2) : n.normalize().multiply(-1);
						if (n.dotProduct(Solids.unit((t0 + t1) / 2, (p0 + p1) / 2)) < 0) {
							n = n.multiply(-1);
						}
						Solids.quad(solid, m, core.add(q00), core.add(q01), core.add(q11), core.add(q10), mirror(n), 1.0F);
					}
				}
				FxDraw.sphere(glow, m, core, R * 1.04, Vec3d.ZERO, 0xE8F0FF, 0.0F, 0.22F, 12, 20);
			}
			// Streams of beads climbing up off the ground into it while it gathers.
			float feed = window(a, Quick.GATHER, 10, Quick.BURST - 10, 20);
			if (feed > 0.01F) {
				for (int k = 0; k < 9; k++) {
					double base = k * MathHelper.TAU / 9 + Solids.hash(k, 5);
					double from = 14 + Solids.hash(k, 7) * 22;
					Vec3d prev = null;
					for (int i = 0; i <= 16; i++) {
						double u = i / 16.0;
						double rad = from * (1 - u) + R * 0.9 * u;
						double ang = base + u * 1.6 + a * 0.02;
						double y = (c.y - cam.y) + 0.3 + (core.y - (c.y - cam.y)) * u * u;
						Vec3d p = new Vec3d(core.x + Math.cos(ang) * rad, y, core.z + Math.sin(ang) * rad);
						if (prev != null) {
							FxDraw.ribbon(shade, m, prev, p, Vec3d.ZERO, 0.7, 0xC8D0DA, 0.8F * feed, 0.8F * feed);
						}
						prev = p;
					}
					// A bead running up the stream.
					double u = (a * 0.025 + Solids.hash(k, 9)) % 1.0;
					double rad = from * (1 - u) + R * 0.9 * u, ang = base + u * 1.6 + a * 0.02;
					Vec3d bead = new Vec3d(core.x + Math.cos(ang) * rad, (c.y - cam.y) + 0.3 + (core.y - (c.y - cam.y)) * u * u, core.z + Math.sin(ang) * rad);
					Solids.sphere(solid, m, bead, 0.9, 0xD8DEE6, 5, 8, true);
				}
			}
			// The wave: a rolling tube of quicksilver going out over the land.
			if (a >= Quick.BURST && Quick.wave(a) < Quick.WAVE_R) {
				double rad = Quick.wave(a);
				float f = 1 - smooth((rad - Quick.WAVE_R * 0.7) / (Quick.WAVE_R * 0.3));
				double thick = 2.2 * f + 0.4;
				Vec3d prev = null;
				for (int i = 0; i < wave.length; i++) {
					double ang = MathHelper.TAU * i / (wave.length - 1);
					double gy = wave[i] == 0 ? c.y : wave[i];
					Vec3d p = new Vec3d(c.x + Math.cos(ang) * rad, gy + thick * 0.7, c.z + Math.sin(ang) * rad).subtract(cam);
					if (prev != null) {
						Solids.tube(solid, m, prev, p, thick, thick, 8, 0xC8D0DA, 1.0F, true);
					}
					prev = p;
				}
				FxDraw.ring(glow, m, new Vec3d(core.x, c.y - cam.y + 0.5, core.z), new Vec3d(1, 0, 0), new Vec3d(0, 0, 1), Math.max(0, rad - 6), rad + 2, 0xE8F0FF,
						0.0F, 0.3F * f, 0.0F, 96);
			}
		}
	}

	// ====================================================================== STAR CHART

	/** The night sky, the archer drawn in stars and lines, the bow drawn, the arrow loosed, then the stars falling. */
	static final class StarsFx extends FxEffect {
		private static final int STAR = 0xE8F0FF, LINE = 0x98B8FF, ARROW = 0xFFF4D8;
		private final Vec3d c, h;

		StarsFx(Vec3d c, Vec3d heading, int life) {
			super(Math.max(40, life));
			this.c = c;
			this.h = unit(heading);
		}

		private Vec3d sky(int i, double t) {
			return c.add(FossilShapes.frame(h, Stars.sky(i, t)));
		}

		private Vec3d landing(int i) {
			Vec3d p = c.add(FossilShapes.frame(h, Stars.ground(i)));
			return new Vec3d(p.x, NewFx.groundY(p.x, p.z, c.y), p.z);
		}

		/** Where star {@code i} is: in the sky, falling, or landed (null). */
		private Vec3d star(int i, double t) {
			int f = Stars.falls(i);
			if (t < f - 14) {
				return sky(i, t);
			}
			if (t >= f) {
				return null;
			}
			double u = (t - (f - 14)) / 14.0;
			Vec3d s = sky(i, f - 14), g = landing(i);
			return s.add(g.subtract(s).multiply(u * u));
		}

		@Override
		public boolean tick(ClientWorld world) {
			if (age >= Stars.LIT && age < Stars.FALL + 120 && age % 4 == 0) {
				int i = world.random.nextInt(Stars.STAR.length);
				Vec3d p = star(i, age);
				if (p != null) {
					FxEngine.play(VfxIds.CHART_TWINKLE, p.x, p.y, p.z, 0, 1, 0, 1.0F, 0, age * 7L + i);
				}
			}
			for (int i = 0; i < Stars.STAR.length; i++) {
				int f = Stars.falls(i);
				if (age >= f - 14 && age < f) {
					Vec3d p = star(i, age);
					Vec3d q = star(i, age - 1);
					if (p != null && q != null) {
						FxEngine.playMoving(VfxIds.CHART_TWINKLE, p.x, p.y, p.z, 0, 1, 0, 1.4F, 0, age * 11L + i, (float) (p.x - q.x), (float) (p.y - q.y),
								(float) (p.z - q.z));
					}
				}
			}
			if (age % 10 == 0 && age > Stars.LIT && age < Stars.FALL + 110) {
				ClientFx.light(c.add(FossilShapes.frame(h, Stars.AHEAD, Stars.HIGH * 0.5, 0)), 0.8F, 0xA8C0FF);
			}
			return super.tick(world);
		}

		@Override
		public void render(Matrix4f m, VertexConsumerProvider consumers, Vec3d cam, float td, float yaw, float pitch) {
			float a = age + td;
			VertexConsumer glow = consumers.getBuffer(FxRenderLayers.GLOW);
			Vec3d[] cb = FxDraw.cameraBasis(yaw, pitch);
			float night = smooth(a / 40.0) * (1 - smooth((a - Stars.FALL - 120) / 60.0));
			if (night > 0.01F) {
				Solids.stars(glow, m, cb, a, night);
			}
			// The lines of the figure, drawn one after another; each goes out when one of its stars falls.
			for (int k = 0; k < Stars.LINE.length; k++) {
				int i = Stars.LINE[k][0], j = Stars.LINE[k][1];
				double drawn = CurioShapes.smooth((a - Stars.LINES - k * 4) / 12.0);
				if (drawn <= 0 || a >= Math.min(Stars.falls(i), Stars.falls(j)) - 14) {
					continue;
				}
				Vec3d p = sky(i, a).subtract(cam), q = sky(j, a).subtract(cam);
				Vec3d e = p.add(q.subtract(p).multiply(drawn));
				FxDraw.ribbon(glow, m, p, e, Vec3d.ZERO, 0.8, LINE, 0.55F, 0.55F);
				FxDraw.ribbon(glow, m, p, e, Vec3d.ZERO, 3.0, LINE, 0.08F, 0.08F);
			}
			// The bow: an arc of light from top to bottom through the grip, and its string pulled back to the hand.
			float bow = window(a, Stars.LINES + 40, 16, Stars.falls(7) - 14, 4);
			if (bow > 0.01F) {
				Vec3d top = sky(7, a).subtract(cam), bot = sky(8, a).subtract(cam), grip = sky(9, a).subtract(cam);
				Vec3d out = FossilShapes.frame(h, 0, 0, Stars.SIZE * 0.18);
				Vec3d prev = top;
				for (int i = 1; i <= 16; i++) {
					double u = i / 16.0;
					Vec3d lin = top.add(bot.subtract(top).multiply(u));
					Vec3d p = lin.add(grip.subtract(top.add(bot).multiply(0.5)).multiply(Math.sin(u * Math.PI))).add(out.multiply(Math.sin(u * Math.PI) * 0.3));
					FxDraw.ribbon(glow, m, prev, p, Vec3d.ZERO, 1.0, 0xC8D8FF, 0.7F * bow, 0.7F * bow);
					prev = p;
				}
				Vec3d hand = a < Stars.LOOSE ? sky(10, a).subtract(cam) : top.add(bot).multiply(0.5);
				FxDraw.ribbon(glow, m, top, hand, Vec3d.ZERO, 0.35, 0xFFFFFF, 0.5F * bow, 0.5F * bow);
				FxDraw.ribbon(glow, m, hand, bot, Vec3d.ZERO, 0.35, 0xFFFFFF, 0.5F * bow, 0.5F * bow);
			}
			// The arrow: nocked from the drawing hand to past the grip; loosed, a streak of light down into the bomb.
			if (a >= Stars.DRAW - 20 && a < Stars.LOOSE) {
				float on = smooth((a - Stars.DRAW + 20) / 16.0);
				Vec3d tail = sky(10, a).subtract(cam), tip = sky(11, a).subtract(cam);
				FxDraw.ribbon(glow, m, tail, tip, Vec3d.ZERO, 0.7, ARROW, 0.9F * on, 0.9F * on);
				Solids.flare(glow, m, tip, cb, 2.2, ARROW, on);
			}
			if (a >= Stars.LOOSE && a < Stars.HIT + 4) {
				double u = MathHelper.clamp((a - Stars.LOOSE) / (Stars.HIT - Stars.LOOSE), 0, 1);
				Vec3d from = sky(11, Stars.LOOSE).subtract(cam), to = c.subtract(cam);
				Vec3d head = from.add(to.subtract(from).multiply(u * u));
				Vec3d tail = from.add(to.subtract(from).multiply(Math.max(0, u * u - 0.25)));
				FxDraw.ribbon(glow, m, tail, head, Vec3d.ZERO, 1.6, ARROW, 0.0F, 1.0F);
				FxDraw.ribbon(glow, m, tail, head, Vec3d.ZERO, 6.0, 0xA8C0FF, 0.0F, 0.25F);
				Solids.flare(glow, m, head, cb, 5, ARROW, 1.0F);
			}
			// The stars: flaring points, bright and dim by turn, each falling as a streak when its time comes.
			for (int i = 0; i < Stars.STAR.length; i++) {
				double b = Stars.brightness(i, a);
				Vec3d p = star(i, a);
				if (b <= 0.01 || p == null) {
					continue;
				}
				double tw = 0.8 + 0.2 * Math.sin(a * 0.2 + i * 1.7);
				double size = (i == 0 || i == 11 ? 4.2 : 3.2) * tw;
				Vec3d rel = p.subtract(cam);
				Solids.flare(glow, m, rel, cb, size, STAR, (float) b);
				FxKit.halo(consumers, m, cb, rel, size * 3, 0x8AA8FF, (float) (0.3 * b));
				int f = Stars.falls(i);
				if (a >= f - 14) {
					Vec3d back = sky(i, f - 14).subtract(cam);
					Vec3d trail = rel.add(back.subtract(rel).normalize().multiply(Math.min(rel.distanceTo(back), 40)));
					FxDraw.ribbon(glow, m, rel, trail, Vec3d.ZERO, 2.4, STAR, 0.9F, 0.0F);
				}
			}
		}
	}

	// ====================================================================== SPOREFALL

	/** The great cap's glowing gills; the cloud of spores rolling out when it lets go; the spore drift that hangs after. */
	static final class SporeFx extends FxEffect {
		private final Vec3d c, h;

		SporeFx(Vec3d c, Vec3d heading, int life) {
			super(Math.max(40, life));
			this.c = c;
			this.h = unit(heading);
		}

		@Override
		public boolean tick(ClientWorld world) {
			if (age >= Spore.BURST && age < Spore.DRIFT && age % 2 == 0) {
				double rad = Math.min(Spore.R, (age - Spore.BURST) * 1.2 + 10);
				for (int i = 0; i < 2; i++) {
					double ang = world.random.nextDouble() * MathHelper.TAU, d = Math.sqrt(world.random.nextDouble()) * rad;
					double x = c.x + Math.cos(ang) * d, z = c.z + Math.sin(ang) * d;
					double y = NewFx.groundY(x, z, c.y) + 2 + world.random.nextDouble() * 22;
					FxEngine.play(VfxIds.SPORE_DRIFT, x, y, z, 0, 1, 0, 1.0F, 0, age * 17L + i);
				}
			}
			if (age >= Spore.CAP && age < Spore.DRIFT && age % 8 == 0) {
				ClientFx.light(c.add(0, Spore.STEM_H - 2, 0), 1.6F, 0x90F0A0);
			}
			return super.tick(world);
		}

		@Override
		public void render(Matrix4f m, VertexConsumerProvider consumers, Vec3d cam, float td, float yaw, float pitch) {
			float a = age + td;
			VertexConsumer glow = consumers.getBuffer(FxRenderLayers.GLOW);
			Vec3d[] cb = FxDraw.cameraBasis(yaw, pitch);
			Vec3d o = c.subtract(cam);
			// The gills glow, swelling and pulsing faster as the cap readies itself.
			float gills = smooth((a - Spore.CAP) / 40.0) * (1 - smooth((a - Spore.BURST - 40) / 80.0));
			if (gills > 0.01F) {
				double pulse = 0.7 + 0.3 * Math.sin(a * (0.1 + 0.25 * smooth((a - Spore.CAPPED) / 70.0)));
				Vec3d under = o.add(0, Spore.STEM_H - 1, 0);
				FxDraw.disc(glow, m, under, new Vec3d(1, 0, 0), new Vec3d(0, 0, 1), Spore.CAP_R * 1.05, 0x90F0A0, (float) (0.45 * gills * pulse), 0.0F, 32);
				FxKit.halo(consumers, m, cb, under, Spore.CAP_R * 1.6, 0x60D080, (float) (0.25 * gills * pulse));
			}
			// The heave before the stem breaks out: a ring of light in the ground.
			float heave = window(a, Spore.HEAVE, 10, Spore.STEM + 10, 10);
			if (heave > 0.01F) {
				FxDraw.ring(glow, m, o.add(0, 0.4, 0), new Vec3d(1, 0, 0), new Vec3d(0, 0, 1), 6, 12, 0x90F0A0, 0.0F, 0.5F * heave, 0.0F, 48);
			}
			// The burst: a shell of spores rolling out and down over the land.
			if (a >= Spore.BURST && a < Spore.BURST + 120) {
				double u = (a - Spore.BURST) / 120.0;
				double rad = 8 + (Spore.R - 8) * (1 - (1 - u) * (1 - u));
				float f = (float) (1 - u);
				Vec3d cc = o.add(0, Spore.STEM_H * (1 - u * 0.8), 0);
				FxDraw.sphere(glow, m, cc, rad, Vec3d.ZERO, 0x80E0A0, 0.04F * f, 0.25F * f, 14, 24);
				FxDraw.ring(glow, m, o.add(0, 1, 0), new Vec3d(1, 0, 0), new Vec3d(0, 0, 1), rad * 0.85, rad, 0xA0F0B0, 0.0F, 0.4F * f, 0.0F, 96);
			}
			// The drift: a low haze lying over the fungal land.
			float haze = window(a, Spore.BURST + 20, 40, Spore.END, 40);
			if (haze > 0.01F) {
				FxDraw.disc(glow, m, o.add(0, 3, 0), new Vec3d(1, 0, 0), new Vec3d(0, 0, 1), Spore.R, 0x70C890, 0.12F * haze, 0.0F, 48);
			}
		}
	}

	// ====================================================================== GRAZING COMET

	/** The comet: a rough nucleus of dirty ice, its glowing coma, a straight blue ion tail and a curved white dust tail. */
	static final class CometFx extends FxEffect {
		private static final int ICE = 0x8EA2B2, DIRT = 0x5A6470, COMA = 0xC8F0FF, ION = 0x5AA0FF, DUST = 0xF0F4E8;
		private final Vec3d c, h;

		CometFx(Vec3d c, Vec3d heading, int life) {
			super(Math.max(40, life));
			this.c = c;
			this.h = unit(heading);
		}

		private Vec3d head(double t) {
			return c.add(FossilShapes.frame(h, Comet.head(t)));
		}

		@Override
		public boolean tick(ClientWorld world) {
			if (age < Comet.SHATTER) {
				Vec3d p = head(age), v = FossilShapes.frame(h, Comet.velocity(age));
				for (int i = 0; i < 2; i++) {
					FxEngine.playMoving(VfxIds.COMET_TAIL, p.x, p.y, p.z, (float) -v.x, (float) -v.y, (float) -v.z, 1.0F, 0, age * 5L + i, (float) v.x,
							(float) v.y, (float) v.z);
				}
				if (age % 3 == 0) {
					ClientFx.light(p, 2.0F, COMA);
				}
			}
			return super.tick(world);
		}

		@Override
		public void render(Matrix4f m, VertexConsumerProvider consumers, Vec3d cam, float td, float yaw, float pitch) {
			float a = age + td;
			if (a >= Comet.SHATTER) {
				return;
			}
			VertexConsumer solid = consumers.getBuffer(FxRenderLayers.SOLID);
			VertexConsumer glow = consumers.getBuffer(FxRenderLayers.GLOW);
			Vec3d[] cb = FxDraw.cameraBasis(yaw, pitch);
			Vec3d p = head(a).subtract(cam);
			Vec3d v = FossilShapes.frame(h, Comet.velocity(a));
			Vec3d back = v.lengthSquared() < 1.0E-6 ? h.multiply(-1) : v.normalize().multiply(-1);
			// The nucleus: a lumpy tumbling body.
			double spin = a * 0.06;
			Vec3d ax = Solids.rotate(h, UP, spin), az = Solids.rotate(new Vec3d(-h.z, 0, h.x), UP, spin);
			blob(solid, m, p, ax, UP, az, Comet.NUCLEUS * 1.2, Comet.NUCLEUS * 0.85, Comet.NUCLEUS, 10, 16,
					(i, j, n) -> Solids.hash(i * 3, j * 5) < 0.3 ? DIRT : Solids.mix(ICE, 0xD8E8F0, Solids.hash(i, j) * 0.5), 1.0F);
			// The coma, lit blue-white round it.
			FxDraw.sphere(glow, m, p, Comet.NUCLEUS * 3.2, Vec3d.ZERO, COMA, 0.25F, 0.0F, 10, 16);
			FxKit.halo(consumers, m, cb, p, Comet.NUCLEUS * 7, COMA, 0.5F);
			Solids.flare(glow, m, p, cb, Comet.NUCLEUS * 2.2, 0xFFFFFF, 0.8F);
			// The ion tail: straight back from its run, long and narrow.
			Vec3d ion = back.multiply(0.85).add(0, 0.15, 0).normalize();
			for (int i = 0; i < 3; i++) {
				FxDraw.ribbon(glow, m, p, p.add(ion.multiply(260 + i * 60)), Vec3d.ZERO, Comet.NUCLEUS * (1.6 + i * 1.4), ION, 0.45F / (i + 1), 0.0F);
			}
			// The dust tail: broader, curving away up behind it.
			Vec3d prev = p;
			for (int i = 1; i <= 20; i++) {
				double u = i / 20.0;
				Vec3d q = p.add(back.multiply(u * 220)).add(0, u * u * 70, 0);
				float al = (float) (0.35 * (1 - u));
				FxDraw.ribbon(glow, m, prev, q, Vec3d.ZERO, Comet.NUCLEUS * (2 + u * 16), DUST, al, al * 0.9F);
				prev = q;
			}
			// Where it is touching the ground: a hot white glare under it.
			if (a >= Comet.GRAZE) {
				Vec3d g = new Vec3d(p.x, NewFx.groundY(p.x + cam.x, p.z + cam.z, c.y) - cam.y + 0.5, p.z);
				FxKit.halo(consumers, m, cb, g, 24, 0xE0F8FF, 0.5F);
			}
		}
	}

	// ====================================================================== HIVE QUEEN

	/** The queen: a bee as big as a house, banded, furred, wings a blur; the swarm round her; the dive. */
	static final class QueenFx extends FxEffect {
		private static final int GOLD = 0xF2B820, BLACK = 0x1E1610, FUR = 0x8A6420, EYE = 0x281C14, WING = 0xE8F4FF;
		private final Vec3d c, h, r;

		QueenFx(Vec3d c, Vec3d heading, int life) {
			super(Math.max(40, life));
			this.c = c;
			this.h = unit(heading);
			this.r = new Vec3d(-h.z, 0, h.x);
		}

		private Vec3d queen(double t) {
			return c.add(FossilShapes.frame(h, Hive.queen(t)));
		}

		@Override
		public boolean tick(ClientWorld world) {
			if (age >= Hive.SWARM && age < Hive.GATHERED) {
				// The swarm pours up out of the comb toward her.
				for (int i = 0; i < 2; i++) {
					double ang = world.random.nextDouble() * MathHelper.TAU, d = 10 + world.random.nextDouble() * (Hive.R - 10);
					double x = c.x + Math.cos(ang) * d, z = c.z + Math.sin(ang) * d;
					FxEngine.play(VfxIds.HIVE_SWARM, x, NewFx.groundY(x, z, c.y) + 2, z, 0, 1, 0, 0.6F, 0, age * 19L + i);
				}
			}
			if (age >= Hive.SWARM + 20 && age < Hive.STING && age % 5 == 0) {
				Vec3d q = queen(age);
				FxEngine.play(VfxIds.HIVE_SWARM, q.x, q.y, q.z, 0, 1, 0, 1.2F, 0, age * 29L);
				ClientFx.light(q, 1.4F, 0xFFC830);
			}
			return super.tick(world);
		}

		@Override
		public void render(Matrix4f m, VertexConsumerProvider consumers, Vec3d cam, float td, float yaw, float pitch) {
			float a = age + td;
			float size = smooth((a - Hive.SWARM - 20) / (double) (Hive.GATHERED - Hive.SWARM - 20));
			if (size < 0.02F || a >= Hive.STING) {
				return;
			}
			VertexConsumer solid = consumers.getBuffer(FxRenderLayers.SOLID);
			VertexConsumer shade = consumers.getBuffer(FxRenderLayers.SHADE);
			VertexConsumer glow = consumers.getBuffer(FxRenderLayers.GLOW);
			Vec3d[] cb = FxDraw.cameraBasis(yaw, pitch);
			Vec3d q = queen(a).subtract(cam);
			double s = size;
			// Facing along the heading, turning a little as she hovers; nose down as she dives (stinger first).
			double yawTurn = Math.sin(a * 0.02) * 0.4;
			double dive = a >= Hive.DIVE ? smooth((a - Hive.DIVE) / 10.0) * 1.25 : 0.12 * Math.sin(a * 0.05);
			Vec3d f = Solids.rotate(h, UP, yawTurn), side = Solids.rotate(r, UP, yawTurn);
			f = Solids.rotate(f, side, -dive);
			Vec3d up = Solids.rotate(UP, side, -dive);
			// Thorax, head, abdomen: she stings with the abdomen, so in the dive she swings it down under her.
			Vec3d thorax = q;
			Vec3d head = thorax.add(f.multiply(5.2 * s));
			Vec3d abd = thorax.subtract(f.multiply(7.6 * s)).subtract(up.multiply(1.2 * s));
			blob(solid, m, thorax, f, up, side, 3.6 * s, 3.3 * s, 3.4 * s, 10, 16, (i, j, n) -> Solids.hash(i * 5, j * 7) < 0.5 ? FUR : 0x7A5418, 1.0F);
			blob(solid, m, head, f, up, side, 2.2 * s, 2.6 * s, 2.7 * s, 8, 14, (i, j, n) -> BLACK, 1.0F);
			for (int k = -1; k <= 1; k += 2) {
				blob(solid, m, head.add(side.multiply(k * 1.9 * s)).add(f.multiply(0.4 * s)).add(up.multiply(0.4 * s)), f, up, side, 1.3 * s, 1.9 * s, 0.9 * s, 6, 10,
						(i, j, n) -> EYE, 1.0F);
				// Antennae.
				Vec3d root = head.add(f.multiply(1.6 * s)).add(up.multiply(1.8 * s)).add(side.multiply(k * 0.8 * s));
				Vec3d tip = root.add(f.multiply(3.5 * s)).add(up.multiply(3.0 * s)).add(side.multiply(k * 1.6 * s));
				Solids.tube(solid, m, root, tip, 0.25 * s, 0.18 * s, 5, BLACK, 1.0F, true);
			}
			// The abdomen in bands of gold and black.
			blob(solid, m, abd, f, up, side, 6.0 * s, 4.3 * s, 4.5 * s, 16, 18, (i, j, n) -> ((int) ((n.x + 1) * 3.2)) % 2 == 0 ? GOLD : BLACK, 1.0F);
			Vec3d sting = abd.subtract(f.multiply(6.0 * s));
			Solids.tube(solid, m, sting, sting.subtract(f.multiply(2.6 * s)), 0.7 * s, 0.05, 8, BLACK, 1.0F, true);
			// Legs folded under.
			for (int k = -1; k <= 1; k += 2) {
				for (int l = 0; l < 3; l++) {
					Vec3d hip = thorax.add(side.multiply(k * 2.2 * s)).add(f.multiply((l - 1) * 1.6 * s)).subtract(up.multiply(2.0 * s));
					Vec3d knee = hip.add(side.multiply(k * 2.4 * s)).subtract(up.multiply(1.5 * s));
					Vec3d foot = knee.subtract(up.multiply(3.0 * s)).add(f.multiply((l - 1) * 0.8 * s - 1.0 * s));
					Solids.tube(solid, m, hip, knee, 0.4 * s, 0.35 * s, 5, BLACK, 1.0F, true);
					Solids.tube(solid, m, knee, foot, 0.35 * s, 0.2 * s, 5, BLACK, 1.0F, true);
				}
			}
			// Wings: two pairs, beating so fast they are a shimmer; drawn at a few angles of their beat at once.
			for (int k = -1; k <= 1; k += 2) {
				for (int ghost = 0; ghost < 3; ghost++) {
					double beat = Math.sin(a * 2.4 + ghost * 2.1) * 0.7 + 0.25;
					Vec3d root = thorax.add(up.multiply(2.8 * s)).add(side.multiply(k * 1.0 * s));
					Vec3d span = Solids.rotate(side.multiply(k), f, -k * beat);
					for (int w = 0; w < 2; w++) {
						double len = (w == 0 ? 11 : 7.5) * s, wid = (w == 0 ? 4.4 : 3.2) * s;
						Vec3d back = f.multiply(w == 0 ? -0.35 : -0.9);
						Vec3d tip = root.add(span.add(back).normalize().multiply(len));
						Vec3d mid = root.add(tip.subtract(root).multiply(0.55));
						Vec3d width = f.multiply(wid * 0.5);
						quad2(shade, m, root, mid.add(width), tip, mid.subtract(width), WING, 0.18F);
						FxDraw.ribbon(glow, m, root, tip, Vec3d.ZERO, 0.2 * s, WING, 0.14F, 0.04F);
					}
				}
			}
			FxKit.halo(consumers, m, cb, thorax, 22 * s, 0xFFD040, 0.2F * size);
		}
	}

	// ====================================================================== GEARSTORM

	/** The gears: toothed brass discs, turning and meshed; the outer six rolling off on edge; the great one lifting and slamming. */
	static final class GearsFx extends FxEffect {
		private static final int BRASS = 0xC8A040, SIDE = 0x8A6A28, HUB = 0x5A4420, DARK = 0x3A2C14;
		private final Vec3d c, h, r;
		private final double[] gy = new double[7];

		GearsFx(Vec3d c, Vec3d heading, int life) {
			super(Math.max(40, life));
			this.c = c;
			this.h = unit(heading);
			this.r = new Vec3d(-h.z, 0, h.x);
			for (int k = 0; k < 7; k++) {
				double[] g = Gears.gear(k);
				Vec3d p = c.add(FossilShapes.frame(h, g[0], 0, g[1]));
				gy[k] = NewFx.groundY(p.x, p.z, c.y);
			}
		}

		@Override
		public boolean tick(ClientWorld world) {
			if (age >= Gears.GRIND && age < Gears.SLAM && age % 6 == 0) {
				ClientFx.light(c.add(0, 4, 0), 1.2F, 0xFFC060);
			}
			return super.tick(world);
		}

		@Override
		public void render(Matrix4f m, VertexConsumerProvider consumers, Vec3d cam, float td, float yaw, float pitch) {
			float a = age + td;
			VertexConsumer solid = consumers.getBuffer(FxRenderLayers.SOLID);
			VertexConsumer glow = consumers.getBuffer(FxRenderLayers.GLOW);
			Vec3d[] cb = FxDraw.cameraBasis(yaw, pitch);
			// The big gear, lying flat, turning; lifted and slammed at the end.
			if (a < Gears.SLAM + 1) {
				double[] g = Gears.gear(0);
				Vec3d p = new Vec3d(c.x, gy[0] + Gears.lift(a), c.z).subtract(cam);
				gear(solid, m, p, UP, h, r, g[2], (int) g[3], Gears.turn(0, a), 2.2, true);
			}
			for (int k = 1; k < 7; k++) {
				double[] g = Gears.gear(k);
				double l = Math.hypot(g[0], g[1]);
				Vec3d spoke = FossilShapes.frame(h, g[0] / l, 0, g[1] / l);
				if (a < Gears.LAUNCH) {
					Vec3d p = c.add(FossilShapes.frame(h, g[0], 0, g[1]));
					p = new Vec3d(p.x, gy[k] + Gears.rise(a), p.z).subtract(cam);
					gear(solid, m, p, UP, h, r, g[2], (int) g[3], Gears.turn(k, a), 1.8, false);
					continue;
				}
				if (a > Gears.LAUNCHED + 30) {
					continue;
				}
				// Torn free: it stands up on edge and rolls away along its spoke, turning as it goes.
				double rolled = Gears.rolled(a);
				double stand = smooth((a - Gears.LAUNCH) / 10.0) * Math.PI / 2;
				Vec3d axle = spoke.crossProduct(UP).normalize();
				Vec3d normal = UP.multiply(Math.cos(stand)).add(axle.multiply(Math.sin(stand)));
				Vec3d inA = spoke, inB = normal.crossProduct(inA).normalize();
				double fall = a > Gears.LAUNCHED ? smooth((a - Gears.LAUNCHED) / 30.0) : 0;
				Vec3d centre = c.add(spoke.multiply(l + rolled + fall * 10));
				double gyNow = NewFx.groundY(centre.x, centre.z, gy[k]);
				double height = g[2] * Math.sin(stand) * (1 - fall) + 1 + Gears.rise(Gears.RISEN) - fall * (g[2] + 2);
				Vec3d p = new Vec3d(centre.x, gyNow + height, centre.z).subtract(cam);
				gear(solid, m, p, normal, inA, inB, g[2], (int) g[3], Gears.turn(k, Gears.LAUNCH) + rolled / g[2] * 1.0, 1.8, false);
				// Sparks where its teeth bite the ground.
				if (fall < 1) {
					Vec3d bite = new Vec3d(centre.x, gyNow + 0.3, centre.z).subtract(cam);
					FxKit.halo(consumers, m, cb, bite, 5, 0xFFC060, 0.6F * (float) (1 - fall));
					Solids.flare(glow, m, bite, cb, 2.0, 0xFFE0A0, 0.8F * (float) (1 - fall));
				}
			}
			// Heat and light where the teeth mesh.
			float grind = window(a, Gears.GRIND, 20, Gears.LAUNCH + 4, 6);
			if (grind > 0.01F) {
				for (int k = 1; k < 7; k++) {
					double[] g = Gears.gear(k);
					double l = Math.hypot(g[0], g[1]);
					Vec3d mesh = c.add(FossilShapes.frame(h, g[0] / l * Gears.BIG, 0, g[1] / l * Gears.BIG));
					Vec3d p = new Vec3d(mesh.x, gy[0] + 1.5, mesh.z).subtract(cam);
					FxKit.halo(consumers, m, cb, p, 4 + 3 * grind, 0xFF9030, 0.5F * grind);
				}
			}
		}

		/**
		 * A gear: a toothed disc of thickness {@code thick} with face normal {@code n} and in-plane axes {@code e1},
		 * {@code e2}; a hub, spokes and holes cut in its face.
		 */
		private static void gear(VertexConsumer vc, Matrix4f m, Vec3d c, Vec3d n, Vec3d e1, Vec3d e2, double R, int teeth, double turn, double thick,
				boolean big) {
			int per = 4;
			int pts = teeth * per;
			double root = R - (big ? 2.2 : 1.6);
			Vec3d[] top = new Vec3d[pts + 1], bot = new Vec3d[pts + 1], innerTop = new Vec3d[pts + 1], innerBot = new Vec3d[pts + 1];
			Vec3d half = n.multiply(thick * 0.5);
			double rim = root - (big ? 3.5 : 2.4);
			for (int i = 0; i <= pts; i++) {
				double ang = turn + MathHelper.TAU * i / pts;
				int phase = i % per;
				double rad = phase == 1 || phase == 2 ? R : root;
				Vec3d dir = e1.multiply(Math.cos(ang)).add(e2.multiply(Math.sin(ang)));
				top[i] = c.add(dir.multiply(rad)).add(half);
				bot[i] = c.add(dir.multiply(rad)).subtract(half);
				innerTop[i] = c.add(dir.multiply(rim)).add(half);
				innerBot[i] = c.add(dir.multiply(rim)).subtract(half);
			}
			int face = lit(BRASS, n), under = lit(BRASS, n.multiply(-1));
			for (int i = 0; i < pts; i++) {
				// The toothed rim: faces top and bottom, and its outer wall.
				quad2(vc, m, innerTop[i], innerTop[i + 1], top[i + 1], top[i], face, 1.0F);
				quad2(vc, m, innerBot[i], innerBot[i + 1], bot[i + 1], bot[i], under, 1.0F);
				Vec3d wn = top[i + 1].subtract(top[i]).crossProduct(n);
				int wall = lit(SIDE, wn.lengthSquared() < 1.0E-8 ? n : wn.normalize());
				quad2(vc, m, top[i], top[i + 1], bot[i + 1], bot[i], wall, 1.0F);
			}
			// The web inside the rim: recessed, darker, with spokes running out to it.
			Vec3d recess = n.multiply(thick * 0.2);
			Solids.tube(vc, m, c.subtract(recess), c.add(recess), rim, rim, 32, SIDE, 1.0F, true);
			int spokes = big ? 6 : 5;
			for (int s = 0; s < spokes; s++) {
				double ang = turn + MathHelper.TAU * s / spokes;
				Vec3d dir = e1.multiply(Math.cos(ang)).add(e2.multiply(Math.sin(ang)));
				Vec3d a0 = c.add(dir.multiply(rim * 0.25)), a1 = c.add(dir.multiply(rim + 0.4));
				Solids.tube(vc, m, a0, a1, thick * 0.45, thick * 0.45, 6, BRASS, 1.0F, true);
				// Bolts round the hub.
				Vec3d bolt = c.add(Solids.rotate(dir, n, Math.PI / spokes).multiply(rim * 0.45)).add(half);
				Solids.tube(vc, m, bolt, bolt.add(n.multiply(0.5)), 0.5, 0.5, 6, DARK, 1.0F, true);
			}
			// The hub and the axle hole.
			Solids.tube(vc, m, c.subtract(half.multiply(1.4)), c.add(half.multiply(1.4)), R * 0.2, R * 0.2, 20, HUB, 1.0F, true);
			Solids.tube(vc, m, c.subtract(half.multiply(1.5)), c.add(half.multiply(1.5)), R * 0.08, R * 0.08, 12, DARK, 1.0F, false);
		}
	}

	// ====================================================================== DOMINO EFFECT

	/** A finger of light reaching down out of the sky to give the city one push. */
	static final class FingerFx extends FxEffect {
		private static final int LIGHT = 0xFFF0C8, CORE = 0xFFFFFF;
		private final Vec3d c, h;

		FingerFx(Vec3d c, Vec3d heading, int life) {
			super(Math.max(40, life));
			this.c = c;
			this.h = unit(heading);
		}

		/** The fingertip: down out of the sky behind the city, to the touch, a push forward, and away. */
		private Vec3d tip(double t) {
			Vec3d touch = c.add(0, 24, 0).subtract(h.multiply(4));
			Vec3d from = touch.add(h.multiply(-90)).add(0, 180, 0);
			if (t < Domino.TOUCH) {
				double u = smooth(t / Domino.TOUCH);
				return from.add(touch.subtract(from).multiply(u));
			}
			double u = (t - Domino.TOUCH) / 8.0;
			if (u < 1) {
				return touch.add(h.multiply(6 * Math.sin(u * Math.PI / 2)));
			}
			double w = smooth((t - Domino.TOUCH - 8) / 22.0);
			Vec3d pushed = touch.add(h.multiply(6));
			return pushed.add(from.subtract(pushed).multiply(w));
		}

		@Override
		public boolean tick(ClientWorld world) {
			if (age % 4 == 0) {
				ClientFx.light(tip(age), 1.6F, LIGHT);
			}
			return super.tick(world);
		}

		@Override
		public void render(Matrix4f m, VertexConsumerProvider consumers, Vec3d cam, float td, float yaw, float pitch) {
			float a = age + td;
			float on = smooth(a / 10.0) * (1 - smooth((a - Domino.TOUCH - 18) / 12.0));
			if (on < 0.01F) {
				return;
			}
			VertexConsumer glow = consumers.getBuffer(FxRenderLayers.GLOW);
			Vec3d[] cb = FxDraw.cameraBasis(yaw, pitch);
			Vec3d t = tip(a).subtract(cam);
			// The finger leans in from behind and above, along the way it pushes.
			Vec3d dir = h.multiply(-0.45).add(0, 1, 0).normalize();
			Vec3d knuckle1 = t.add(dir.multiply(9)), knuckle2 = knuckle1.add(dir.multiply(11)), hand = knuckle2.add(dir.multiply(260));
			Solids.tube(glow, m, t, knuckle1, 3.0, 3.4, 16, LIGHT, 0.35F * on, false);
			Solids.tube(glow, m, knuckle1, knuckle2, 3.4, 3.8, 16, LIGHT, 0.32F * on, false);
			Solids.tube(glow, m, knuckle2, hand, 3.8, 9.0, 16, LIGHT, 0.26F * on, false);
			Solids.ellipsoid(glow, m, t, 3.0, 3.0, 3.0, 8, 14, (i, j, n) -> LIGHT, false, 0.35F * on);
			FxDraw.beam(glow, m, t, hand, Vec3d.ZERO, 1.6, CORE, 0.6F * on);
			// Knuckle creases.
			for (Vec3d k : new Vec3d[]{knuckle1, knuckle2}) {
				Vec3d[] bs = ArsenalEffects.basis(dir);
				FxDraw.ring(glow, m, k, bs[0], bs[1], 3.2, 4.2, CORE, 0.0F, 0.3F * on, 0.0F, 24);
			}
			FxKit.halo(consumers, m, cb, t, 12, LIGHT, 0.5F * on);
			// The touch: a flash of light on the roof it lands on.
			float touch = window(a, Domino.TOUCH - 2, 2, Domino.TOUCH + 14, 10);
			if (touch > 0.01F) {
				FxKit.halo(consumers, m, cb, t, 34, CORE, 0.6F * touch);
				FxDraw.ring(glow, m, t.add(0, -1, 0), new Vec3d(1, 0, 0), new Vec3d(0, 0, 1), 4 + (a - Domino.TOUCH) * 2, 7 + (a - Domino.TOUCH) * 2, CORE, 0.0F,
						0.5F * touch, 0.0F, 48);
			}
		}
	}

	// ====================================================================== GLASS REQUIEM

	/** The choir: tall robed figures of light standing round the city, singing; the note they hold; the high note that breaks it. */
	static final class ChoirFx extends FxEffect {
		private static final int VOICE = 0xF0F6FF, ROBE = 0xC8D8FF, NOTE = 0xFFFFFF;
		private final Vec3d c, h;
		private final double[] gy = new double[Requiem.VOICES];

		ChoirFx(Vec3d c, Vec3d heading, int life) {
			super(Math.max(40, life));
			this.c = c;
			this.h = unit(heading);
			for (int k = 0; k < Requiem.VOICES; k++) {
				Vec3d p = voice(k);
				gy[k] = NewFx.groundY(p.x, p.z, c.y);
			}
		}

		private Vec3d voice(int k) {
			double ang = k * MathHelper.TAU / Requiem.VOICES;
			return c.add(FossilShapes.frame(h, Math.cos(ang) * Requiem.CHOIR_R, 0, Math.sin(ang) * Requiem.CHOIR_R));
		}

		@Override
		public boolean tick(ClientWorld world) {
			if (age < Requiem.SHATTERED && age % 10 == 0) {
				int k = (age / 10) % Requiem.VOICES;
				Vec3d p = voice(k);
				FxEngine.play(VfxIds.CHART_TWINKLE, p.x, gy[k] + 40, p.z, 0, 1, 0, 0.8F, 0, age * 3L + k);
				ClientFx.light(new Vec3d(p.x, gy[k] + 20, p.z), 1.4F, VOICE);
			}
			return super.tick(world);
		}

		@Override
		public void render(Matrix4f m, VertexConsumerProvider consumers, Vec3d cam, float td, float yaw, float pitch) {
			float a = age + td;
			float on = smooth(a / Requiem.SUNG) * (1 - smooth((a - Requiem.SHATTERED) / 40.0));
			if (on < 0.01F) {
				return;
			}
			VertexConsumer glow = consumers.getBuffer(FxRenderLayers.GLOW);
			Vec3d[] cb = FxDraw.cameraBasis(yaw, pitch);
			// The note swells as the glass spreads; at the high note every voice flares.
			float swell = 0.5F + 0.5F * smooth((a - Requiem.VITRIFY) / (double) (Requiem.NOTE - Requiem.VITRIFY));
			float high = window(a, Requiem.NOTE - 2, 2, Requiem.NOTE + 30, 24);
			for (int k = 0; k < Requiem.VOICES; k++) {
				Vec3d p = voice(k);
				Vec3d foot = new Vec3d(p.x, gy[k], p.z).subtract(cam);
				double sway = Math.sin(a * 0.04 + k * 0.9) * 1.2;
				Vec3d toward = c.subtract(p).normalize();
				Vec3d headPos = foot.add(0, 46, 0).add(toward.multiply(sway));
				// A robed figure: a long flared cone of light, a head, arms raised a little toward the city.
				Solids.tube(glow, m, foot, foot.add(0, 38, 0).add(toward.multiply(sway * 0.7)), 7.5, 2.8, 14, ROBE, 0.16F * on * swell, false);
				Solids.tube(glow, m, foot.add(0, 26, 0), foot.add(0, 38, 0).add(toward.multiply(sway * 0.7)), 4.2, 2.6, 12, VOICE, 0.2F * on * swell, false);
				Solids.ellipsoid(glow, m, headPos, 2.6, 3.2, 2.6, 8, 12, (i, j, n) -> VOICE, false, 0.3F * on * swell);
				Vec3d shoulder = foot.add(0, 36, 0).add(toward.multiply(sway * 0.7));
				Vec3d side = new Vec3d(-toward.z, 0, toward.x);
				for (int s = -1; s <= 1; s += 2) {
					Vec3d hand = shoulder.add(side.multiply(s * 6)).add(toward.multiply(5)).add(0, 6 + high * 8, 0);
					FxDraw.ribbon(glow, m, shoulder.add(side.multiply(s * 2)), hand, Vec3d.ZERO, 1.6, VOICE, 0.35F * on, 0.15F * on);
				}
				FxKit.halo(consumers, m, cb, headPos, 9 + high * 14, VOICE, (0.35F + 0.5F * high) * on);
				FxDraw.beam(glow, m, foot, foot.add(0, 160, 0), Vec3d.ZERO, 3.0, ROBE, 0.1F * on * swell);
			}
			// The song itself: a ring of light joining the choir round the city, brightening as the note swells.
			Vec3d o = c.subtract(cam).add(0, 1, 0);
			FxDraw.ring(glow, m, o, new Vec3d(1, 0, 0), new Vec3d(0, 0, 1), Requiem.CHOIR_R - 3, Requiem.CHOIR_R + 3, VOICE, 0.0F, 0.35F * on * swell, 0.0F, 128);
			// The high note: a pulse rushing in from the choir to the middle, then out again with the shattering.
			if (high > 0.01F) {
				double u = MathHelper.clamp((a - Requiem.NOTE) / 30.0, 0, 1);
				double rad = Requiem.CHOIR_R * (1 - u);
				FxDraw.ring(glow, m, o.add(0, 8, 0), new Vec3d(1, 0, 0), new Vec3d(0, 0, 1), Math.max(0, rad - 4), rad + 4, NOTE, 0.0F, 0.6F * high, 0.0F, 128);
				FxKit.halo(consumers, m, cb, o.add(0, 20, 0), 60 * high, NOTE, 0.4F * high);
			}
			if (a >= Requiem.NOTE && a < Requiem.SHATTERED) {
				double rad = Requiem.shattered(a);
				float f = 1 - smooth((a - Requiem.SHATTERED + 30) / 30.0);
				FxDraw.ring(glow, m, o, new Vec3d(1, 0, 0), new Vec3d(0, 0, 1), Math.max(0, rad - 8), rad + 2, 0xD8F0FF, 0.0F, 0.4F * f, 0.0F, 128);
			}
		}
	}
}
