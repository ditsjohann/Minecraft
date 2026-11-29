package com.armageddon.client.vfx;

import com.armageddon.client.render.FxSprites;
import com.armageddon.client.vfx.EmitterDef.Layer;
import com.armageddon.client.vfx.EmitterDef.Mode;
import com.armageddon.client.vfx.EmitterDef.Priority;
import com.armageddon.vfx.VfxIds;

import static com.armageddon.client.vfx.Gradient.argb;
import static com.armageddon.client.vfx.VfxLibrary.flash;
import static com.armageddon.client.vfx.VfxLibrary.smoke;

/**
 * Effects for the twelve curiosities. Each bomb has a particle of its own in the atlas (see {@link FxSprites#CRANE}
 * and on): paper cranes, sound rings, rust flakes, sand, mercury beads, stars, spores, ice shards, honeycomb cells,
 * cogs, glass shards and brick chips.
 */
final class CurioVfx {
	private CurioVfx() {
	}

	static final Gradient PAPER = Gradient.of(0, 0xFFFFFF, 0.5F, 0xF6F0E2, 1, 0xEAE0CC);
	static final Gradient BRONZE = Gradient.of(0, 0xFFF0B0, 0.3F, 0xF0B850, 0.7F, 0xC07A28, 1, argb(0x603810, 0));
	static final Gradient RUST = Gradient.of(0, 0xD8783A, 0.5F, 0xA84A1E, 1, 0x6A3016);
	static final Gradient SAND = Gradient.of(0, 0xF0DCA0, 0.5F, 0xE0C47E, 1, 0xC8A866);
	static final Gradient MERCURY = Gradient.of(0, 0xF2F6FA, 0.5F, 0xC8D0DA, 1, 0xA8B2BE);
	static final Gradient STARLIGHT = Gradient.of(0, 0xFFFFFF, 0.4F, 0xD8E8FF, 1, argb(0x7090FF, 0));
	static final Gradient SPORE = Gradient.of(0, 0xF0FFD0, 0.4F, 0x90F0A0, 1, argb(0x40B890, 0));
	static final Gradient SPORE_HAZE = Gradient.of(0, 0x9AC8A0, 0.5F, 0x7AA890, 1, 0x6A9488);
	static final Gradient ICE = Gradient.of(0, 0xFFFFFF, 0.4F, 0xC8F0FF, 1, argb(0x70C0FF, 0));
	static final Gradient HONEY = Gradient.of(0, 0xFFF6B0, 0.35F, 0xFFC830, 0.75F, 0xE08A10, 1, argb(0x804008, 0));
	static final Gradient BRASS = Gradient.of(0, 0xE8C870, 0.5F, 0xC8A040, 1, 0x8A6A28);
	static final Gradient SPARK = Gradient.of(0, 0xFFFFE0, 0.3F, 0xFFC060, 1, argb(0xE05010, 0));
	static final Gradient BRICK = Gradient.of(0, 0xB8806A, 0.5F, 0x9A8A80, 1, 0x7A6E66);
	static final Gradient CONCRETE = Gradient.of(0, 0x9A968E, 1, 0xB4B0A8);
	static final Gradient PRISM = Gradient.of(0, 0xFFD0F0, 0.25F, 0xD0E0FF, 0.5F, 0xC8FFE0, 0.75F, 0xFFF4C0, 1, argb(0xFFFFFF, 0));
	static final Gradient GLASS = Gradient.of(0, 0xF4FCFF, 0.5F, 0xD8ECF8, 1, 0xC0DCEC);

	static void register() {
		mythic();
		celestial();
		city();
	}

	private static EmitterDef.Builder shock(float size, int life, int rgb, float alpha) {
		return EmitterDef.builder("shock").burst(1).onGround().offset(0, 0.4F, 0).mode(Mode.FLAT).fixedRotation().size(size, size).life(life, life)
				.sprite(FxSprites.SHOCK).sizeOverLife(Curve.EASE_OUT).color(rgb).alpha(alpha).alphaOverLife(Curve.FADE_OUT);
	}

	private static EmitterDef.Builder dust(String name, Gradient color, float alpha) {
		return smoke(name).color(color).alpha(alpha);
	}

	// ------------------------------------------------------------------ mythic

	private static void mythic() {
		// ORIGAMI: a flock of paper cranes bursting up out of a fold as it lands, fluttering off on the wind.
		FxEngine.register(EffectDef.builder(VfxIds.ORIGAMI_CRANES).lod(500, 3000).maxAge(220)
				.emit(EmitterDef.builder("cranes").priority(Priority.HERO).layer(Layer.SMOKE).burst(28).shape(Shape.disc(10))
						.velocity(Velocity.up(0.25F, 0.6F, 0.5F)).velocity(Velocity.random(0.1F, 0.3F)).module(Module.curl(9, 0.025F)).drag(0.03F)
						.life(90, 170).size(0.7F, 1.3F).spin(-0.05F, 0.05F).sprite(FxSprites.CRANE).color(PAPER).shade(0.8F)
						.alphaOverLife(Curve.keys(0, 0, 0.06F, 1, 0.8F, 1, 1, 0)).emissive(Curve.constant(0)).build())
				.emit(EmitterDef.builder("scraps").layer(Layer.SMOKE).burst(40).shape(Shape.disc(12)).velocity(Velocity.up(0.2F, 0.5F, 0.7F))
						.gravity(0.012F).drag(0.04F).module(Module.curl(5, 0.02F)).life(40, 90).size(0.18F, 0.32F).spin(-0.4F, 0.4F)
						.sprite(FxSprites.CRANE).color(0xF8F4EA).shade(0.8F).alphaOverLife(Curve.FADE_OUT).emissive(Curve.constant(0)).build())
				.build());

		// ORIGAMI: a fold coming down - a soft white puff of paper dust and a shock along the ground.
		FxEngine.register(EffectDef.builder(VfxIds.ORIGAMI_FOLD).lod(600, 3600).maxAge(160)
				.emit(dust("paper", PAPER, 0.5F).priority(Priority.HERO).burst(40).onGround().shape(Shape.box(18, 0, 6)).velocity(Velocity.radial(0.4F, 1.0F))
						.velocity(Velocity.up(0.1F, 0.3F, 0.3F)).drag(0.04F).life(50, 100).size(4, 7).build())
				.emit(EmitterDef.builder("glint").burst(20).shape(Shape.box(18, 1, 6)).velocity(Velocity.up(0.1F, 0.4F, 0.6F)).life(14, 30)
						.size(0.3F, 0.6F).sprite(FxSprites.FLARE).color(0xFFFFFF).alphaOverLife(Curve.FADE_OUT).build())
				.emit(shock(70, 26, 0xFFFFFF, 0.4F).build())
				.build());

		// GREAT BELL: a toll - rings of sound flying out from the bell in every direction, a ring rolling across the land.
		FxEngine.register(EffectDef.builder(VfxIds.BELL_TOLL).lod(800, 5000).maxAge(120)
				.cue(0, EffectDef.light(0.8F, 0xFFC860))
				.emit(EmitterDef.builder("rings").priority(Priority.HERO).burst(36).shape(Shape.sphere(5)).velocity(Velocity.radial(1.2F, 1.9F))
						.life(30, 46).size(2.5F, 4.0F).sizeOverLife(Curve.RISE).sprite(FxSprites.TOLL).color(BRONZE).alpha(0.8F)
						.alphaOverLife(Curve.FADE_OUT).build())
				.emit(EmitterDef.builder("ground").priority(Priority.HERO).burst(1).offset(0, -34, 0).mode(Mode.FLAT).fixedRotation().size(150, 150)
						.life(40, 40).sizeOverLife(Curve.EASE_OUT).sprite(FxSprites.TOLL).color(BRONZE).alpha(0.7F).alphaOverLife(Curve.FADE_OUT).build())
				.emit(EmitterDef.builder("halo").burst(1).mode(Mode.BILLBOARD).size(30, 30).life(18, 18).sizeOverLife(Curve.EASE_OUT)
						.sprite(FxSprites.TOLL).color(0xFFE8B0).alphaOverLife(Curve.FADE_OUT).build())
				.build());

		// GREAT BELL: the bell landing - a burst of earth and bronze chips, dust rolling out, its last toll.
		FxEngine.register(EffectDef.builder(VfxIds.BELL_LAND).lod(800, 5000).maxAge(220)
				.cue(0, EffectDef.light(1.0F, 0xFFC860))
				.emit(EmitterDef.builder("chips").priority(Priority.HERO).layer(Layer.SMOKE).burst(120).onGround().shape(Shape.ring(10, 3))
						.velocity(Velocity.radial(0.4F, 1.2F)).velocity(Velocity.up(0.5F, 1.4F, 0.4F)).gravity(0.05F).collide(0.3F, 0.5F, 1).life(40, 70)
						.size(0.35F, 0.7F).spin(-0.4F, 0.4F).sprite(FxSprites.DUST).color(0x9A7040).shade(0.7F).emissive(Curve.constant(0)).build())
				.emit(dust("dust", Gradient.of(0, 0x8A7E6C, 1, 0xA89C88), 0.65F).burst(90).onGround().shape(Shape.ring(12, 5))
						.velocity(Velocity.radial(1.0F, 1.8F)).velocity(Velocity.up(0.1F, 0.4F, 0.3F)).drag(0.03F).life(70, 130).size(5, 9).build())
				.emit(EmitterDef.builder("rings").burst(24).shape(Shape.sphere(6)).velocity(Velocity.radial(1.0F, 1.6F)).life(24, 40).size(3, 5)
						.sizeOverLife(Curve.RISE).sprite(FxSprites.TOLL).color(BRONZE).alphaOverLife(Curve.FADE_OUT).build())
				.emit(shock(110, 34, 0xFFE0A0, 0.6F).build())
				.build());

		// RUST BLOOM: flakes of rust lifting off the corroding ground, turning over as they drift.
		FxEngine.register(EffectDef.builder(VfxIds.RUST_FLAKES).lod(300, 2000).maxAge(160)
				.emit(EmitterDef.builder("flakes").layer(Layer.SMOKE).burst(14).onGround().shape(Shape.disc(3)).velocity(Velocity.up(0.04F, 0.16F, 0.6F))
						.module(Module.curl(6, 0.012F)).drag(0.02F).life(70, 140).size(0.25F, 0.55F).spin(-0.12F, 0.12F).sprite(FxSprites.RUST)
						.color(RUST).shade(0.7F).alphaOverLife(Curve.FADE).emissive(Curve.constant(0)).build())
				.emit(EmitterDef.builder("glow").burst(4).onGround().shape(Shape.disc(2)).velocity(Velocity.up(0.05F, 0.15F, 0.5F)).life(16, 30)
						.size(0.4F, 0.8F).sprite(FxSprites.GLOW).color(Gradient.of(0, 0xFFA040, 1, argb(0xC03010, 0))).alphaOverLife(Curve.FADE_OUT).build())
				.build());

		// RUST BLOOM: a rusted thing crumbling - red dust sloughing down, flakes tumbling.
		FxEngine.register(EffectDef.builder(VfxIds.RUST_CRUMBLE).lod(400, 2600).maxAge(200)
				.emit(dust("dust", Gradient.of(0, 0xA05A32, 1, 0xB87A58), 0.6F).priority(Priority.HERO).burst(12).shape(Shape.column(2, 8))
						.velocity(Velocity.random(0.05F, 0.2F)).gravity(-0.002F).drag(0.03F).life(70, 130).size(3, 6).build())
				.emit(EmitterDef.builder("flakes").layer(Layer.SMOKE).burst(30).shape(Shape.column(2, 8)).velocity(Velocity.random(0.05F, 0.25F))
						.gravity(0.02F).drag(0.03F).collide(0.1F, 0.8F, 1).life(40, 90).size(0.25F, 0.5F).spin(-0.3F, 0.3F).sprite(FxSprites.RUST)
						.color(RUST).shade(0.7F).emissive(Curve.constant(0)).build())
				.build());

		// HOURGLASS: the stream of sand hitting the dune - a splash of grains, a haze of fine dust.
		FxEngine.register(EffectDef.builder(VfxIds.SAND_POUR).lod(500, 3000).maxAge(80)
				.emit(EmitterDef.builder("grains").priority(Priority.HERO).layer(Layer.SMOKE).burst(16).shape(Shape.disc(2))
						.velocity(Velocity.radial(0.2F, 0.6F)).velocity(Velocity.up(0.3F, 0.7F, 0.5F)).gravity(0.05F).collide(0.2F, 0.7F, 1).life(14, 30)
						.size(0.5F, 0.9F).spin(-0.3F, 0.3F).sprite(FxSprites.SAND).color(SAND).shade(0.75F).emissive(Curve.constant(0)).build())
				.emit(dust("haze", SAND, 0.4F).burst(3).shape(Shape.disc(4)).velocity(Velocity.radial(0.2F, 0.5F)).velocity(Velocity.up(0.05F, 0.2F, 0.4F))
						.drag(0.04F).life(40, 80).size(4, 7).build())
				.build());

		// HOURGLASS: the land drunk back up - sand streaming upward in a spiral toward the glass.
		FxEngine.register(EffectDef.builder(VfxIds.SAND_RISE).lod(500, 3000).maxAge(140)
				.emit(EmitterDef.builder("grains").priority(Priority.HERO).layer(Layer.SMOKE).burst(24).onGround().shape(Shape.disc(14))
						.velocity(Velocity.up(0.5F, 1.0F, 0.1F)).module(Module.vortex(0.08F, 0.03F)).life(50, 90).size(0.5F, 1.0F).spin(-0.2F, 0.2F)
						.sprite(FxSprites.SAND).color(SAND).shade(0.8F).alphaOverLife(Curve.FADE).emissive(Curve.constant(0)).build())
				.emit(dust("veil", SAND, 0.35F).burst(4).onGround().shape(Shape.disc(12)).velocity(Velocity.up(0.3F, 0.6F, 0.2F))
						.module(Module.vortex(0.05F, 0.02F)).life(50, 90).size(5, 8).build())
				.build());

		// QUICKSILVER: mercury rain - beads falling out of a clear sky, bouncing where they land.
		EmitterDef splash = EmitterDef.builder("splash").layer(Layer.SMOKE).burst(5).velocity(Velocity.radial(0.06F, 0.18F))
				.velocity(Velocity.up(0.1F, 0.25F, 0.4F)).gravity(0.04F).life(8, 16).size(0.12F, 0.22F).sprite(FxSprites.BEAD).color(MERCURY)
				.shade(1.0F).emissive(Curve.constant(0)).build();
		FxEngine.register(EffectDef.builder(VfxIds.QUICK_RAIN).lod(400, 2600).maxAge(120)
				.emit(EmitterDef.builder("beads").priority(Priority.HERO).layer(Layer.SMOKE).rate(14, 30).shape(Shape.disc(40)).offset(0, 45, 0)
						.velocity(Velocity.up(-0.8F, -0.5F, 0.05F)).gravity(0.04F).collide(0.3F, 0.6F, 1).onHit(0.5F, splash).life(50, 70)
						.size(0.3F, 0.55F).sprite(FxSprites.BEAD).color(MERCURY).shade(1.0F).emissive(Curve.constant(0)).build())
				.build());

		// QUICKSILVER: beads splashing up off silvered ground.
		FxEngine.register(EffectDef.builder(VfxIds.QUICK_SPLASH).lod(300, 2000).maxAge(60)
				.emit(EmitterDef.builder("beads").layer(Layer.SMOKE).burst(12).shape(Shape.disc(1.5F)).velocity(Velocity.radial(0.1F, 0.3F))
						.velocity(Velocity.up(0.2F, 0.5F, 0.4F)).gravity(0.05F).collide(0.3F, 0.6F, 1).life(14, 28).size(0.18F, 0.36F)
						.sprite(FxSprites.BEAD).color(MERCURY).shade(1.0F).emissive(Curve.constant(0)).build())
				.build());

		// QUICKSILVER: the sphere bursting - a shell of beads flung out, a silver shock across the land.
		FxEngine.register(EffectDef.builder(VfxIds.QUICK_BURST).lod(800, 5000).maxAge(200)
				.cue(0, EffectDef.light(0.9F, 0xE8F0FF))
				.emit(EmitterDef.builder("beads").priority(Priority.HERO).layer(Layer.SMOKE).burst(320).shape(Shape.sphere(12))
						.velocity(Velocity.radial(0.8F, 2.2F)).velocity(Velocity.up(0.2F, 0.6F, 0.5F)).gravity(0.04F).collide(0.3F, 0.5F, 1)
						.onHit(0.2F, splash).life(40, 90).size(0.35F, 0.8F).sprite(FxSprites.BEAD).color(MERCURY).shade(1.0F)
						.emissive(Curve.constant(0)).build())
				.emit(flash("flash", 40, 8, 0xE8F0FF).build())
				.emit(shock(150, 40, 0xE0E8F4, 0.55F).offset(0, -25.6F, 0).build())
				.build());
	}

	// ------------------------------------------------------------------ celestial

	private static void celestial() {
		// STAR CHART: glitter round a star in the sky.
		FxEngine.register(EffectDef.builder(VfxIds.CHART_TWINKLE).lod(900, 6000).maxAge(60)
				.emit(EmitterDef.builder("glitter").priority(Priority.HERO).layer(Layer.GLOW_TOP).burst(6).shape(Shape.sphere(5))
						.velocity(Velocity.random(0.02F, 0.08F)).life(20, 44).size(0.8F, 1.8F).spin(-0.05F, 0.05F).sprite(FxSprites.STAR)
						.color(STARLIGHT).alphaOverLife(Curve.BELL).build())
				.build());

		// STAR CHART: a star striking the land - a white flash, a crown of stars flying off, dust, a shock.
		FxEngine.register(EffectDef.builder(VfxIds.CHART_IMPACT).lod(900, 6000).maxAge(200)
				.cue(0, EffectDef.light(1.2F, 0xD8E8FF))
				.emit(flash("flash", 22, 7, 0xC0D8FF).build())
				.emit(EmitterDef.builder("stars").priority(Priority.HERO).burst(40).shape(Shape.sphere(2)).velocity(Velocity.radial(0.5F, 1.4F))
						.velocity(Velocity.up(0.3F, 0.9F, 0.5F)).gravity(0.02F).drag(0.02F).life(30, 60).size(0.8F, 1.6F).spin(-0.1F, 0.1F)
						.sprite(FxSprites.STAR).color(STARLIGHT).alphaOverLife(Curve.FADE_OUT).build())
				.emit(dust("dust", Gradient.of(0, 0x6E6A78, 1, 0x8E8A98), 0.6F).burst(40).onGround().shape(Shape.ring(5, 3))
						.velocity(Velocity.radial(0.6F, 1.2F)).velocity(Velocity.up(0.2F, 0.6F, 0.4F)).drag(0.03F).life(60, 110).size(4, 7).build())
				.emit(shock(60, 26, 0xC8D8FF, 0.6F).build())
				.build());

		// STAR CHART: the arrow of starlight striking - bigger: a column of light, a ring of stars.
		FxEngine.register(EffectDef.builder(VfxIds.CHART_ARROW).lod(900, 6000).maxAge(240)
				.cue(0, EffectDef.light(1.5F, 0xE0ECFF))
				.emit(flash("flash", 50, 10, 0xD0E0FF).build())
				.emit(EmitterDef.builder("pillar").priority(Priority.HERO).burst(30).shape(Shape.column(2, 50)).velocity(Velocity.up(0.2F, 0.6F, 0.1F))
						.life(20, 40).size(2, 4).sprite(FxSprites.GLOW).color(STARLIGHT).alphaOverLife(Curve.FADE_OUT).build())
				.emit(EmitterDef.builder("crown").burst(90).onGround().shape(Shape.ring(4, 1)).velocity(Velocity.radial(1.0F, 2.2F))
						.velocity(Velocity.up(0.1F, 0.5F, 0.3F)).drag(0.03F).life(30, 60).size(1.0F, 2.0F).spin(-0.1F, 0.1F).sprite(FxSprites.STAR)
						.color(STARLIGHT).alphaOverLife(Curve.FADE_OUT).build())
				.emit(shock(130, 36, 0xD8E4FF, 0.7F).build())
				.build());

		// SPOREFALL: spores seeping out of the cracking ground.
		FxEngine.register(EffectDef.builder(VfxIds.SPORE_SEEP).lod(400, 2600).maxAge(200)
				.emit(EmitterDef.builder("spores").layer(Layer.GLOW).burst(16).onGround().shape(Shape.disc(5)).velocity(Velocity.up(0.03F, 0.1F, 0.5F))
						.module(Module.curl(8, 0.008F)).life(90, 170).size(0.3F, 0.6F).spin(-0.03F, 0.03F).sprite(FxSprites.SPORE).color(SPORE)
						.alphaOverLife(Curve.BELL).build())
				.build());

		// SPOREFALL: the cloud the cap let go, drifting - glowing spores in a green haze.
		FxEngine.register(EffectDef.builder(VfxIds.SPORE_DRIFT).lod(600, 4000).maxAge(260)
				.emit(EmitterDef.builder("spores").priority(Priority.HERO).layer(Layer.GLOW).burst(26).shape(Shape.sphere(12))
						.velocity(Velocity.random(0.02F, 0.08F)).module(Module.curl(14, 0.01F)).life(120, 220).size(0.4F, 0.9F).spin(-0.03F, 0.03F)
						.sprite(FxSprites.SPORE).color(SPORE).alphaOverLife(Curve.BELL).build())
				.emit(dust("haze", SPORE_HAZE, 0.28F).burst(4).shape(Shape.sphere(10)).velocity(Velocity.random(0.02F, 0.06F)).module(Module.curl(18, 0.006F))
						.life(160, 240).size(9, 15).build())
				.build());

		// SPOREFALL: the cap bursting - a rolling shell of spores, the haze boiling out under it.
		FxEngine.register(EffectDef.builder(VfxIds.SPORE_BURST).lod(900, 6000).maxAge(320)
				.cue(0, EffectDef.light(0.8F, 0x90F0A0))
				.emit(EmitterDef.builder("spores").priority(Priority.HERO).layer(Layer.GLOW).burst(420).shape(Shape.dome(20))
						.velocity(Velocity.radial(0.4F, 1.4F)).drag(0.025F).module(Module.curl(14, 0.012F)).life(140, 260).size(0.5F, 1.2F)
						.spin(-0.04F, 0.04F).sprite(FxSprites.SPORE).color(SPORE).alphaOverLife(Curve.BELL).build())
				.emit(dust("haze", SPORE_HAZE, 0.45F).burst(80).shape(Shape.dome(18)).velocity(Velocity.radial(0.5F, 1.2F)).drag(0.025F)
						.module(Module.curl(20, 0.008F)).life(180, 280).size(12, 20).build())
				.build());

		// GRAZING COMET: the tail streaming off the head - ice shards and glowing gas.
		FxEngine.register(EffectDef.builder(VfxIds.COMET_TAIL).lod(1500, 9000).maxAge(120)
				.emit(EmitterDef.builder("shards").priority(Priority.HERO).burst(10).inherit(0.5F).shape(Shape.sphere(7)).velocity(Velocity.random(0.1F, 0.4F))
						.drag(0.02F).life(40, 90).size(0.8F, 1.8F).spin(-0.1F, 0.1F).sprite(FxSprites.ICE_SHARD).color(ICE).alphaOverLife(Curve.FADE_OUT).build())
				.emit(EmitterDef.builder("gas").burst(6).inherit(0.65F).shape(Shape.sphere(8)).velocity(Velocity.random(0.1F, 0.3F)).drag(0.015F)
						.life(50, 100).size(7, 12).sizeOverLife(Curve.RISE).sprite(FxSprites.GLOW).color(Gradient.of(0, 0xD8F4FF, 1, argb(0x4080FF, 0)))
						.alpha(0.55F).alphaOverLife(Curve.FADE_OUT).build())
				.build());

		// GRAZING COMET: the head ploughing the ground - snow and ice thrown up off both sides of the furrow.
		FxEngine.register(EffectDef.builder(VfxIds.COMET_PLOW).lod(800, 5000).maxAge(120)
				.emit(EmitterDef.builder("ice").priority(Priority.HERO).layer(Layer.SMOKE).burst(30).onGround().shape(Shape.disc(8))
						.velocity(Velocity.radial(0.6F, 1.4F)).velocity(Velocity.up(0.6F, 1.3F, 0.4F)).gravity(0.05F).collide(0.3F, 0.5F, 1).life(30, 60)
						.size(0.5F, 1.1F).spin(-0.3F, 0.3F).sprite(FxSprites.ICE_SHARD).color(ICE).shade(0.9F).emissive(Curve.constant(0)).build())
				.emit(dust("snow", Gradient.of(0, 0xF4F8FF, 1, 0xD8E4F0), 0.65F).burst(10).onGround().shape(Shape.disc(9)).velocity(Velocity.radial(0.6F, 1.2F))
						.velocity(Velocity.up(0.3F, 0.8F, 0.4F)).drag(0.03F).life(50, 100).size(5, 9).build())
				.build());

		// GRAZING COMET: the head shattering - a storm of ice, a flash, freezing mist.
		FxEngine.register(EffectDef.builder(VfxIds.COMET_SHATTER).lod(1200, 8000).maxAge(260)
				.cue(0, EffectDef.light(1.5F, 0xC8F0FF))
				.emit(flash("flash", 70, 10, 0xC8F0FF).build())
				.emit(EmitterDef.builder("shards").priority(Priority.HERO).layer(Layer.SMOKE).burst(360).shape(Shape.sphere(8))
						.velocity(Velocity.radial(0.8F, 2.4F)).velocity(Velocity.up(0.4F, 1.4F, 0.5F)).gravity(0.04F).collide(0.3F, 0.5F, 1).life(50, 110)
						.size(0.7F, 1.8F).spin(-0.3F, 0.3F).sprite(FxSprites.ICE_SHARD).color(ICE).shade(0.9F).emissive(Curve.constant(0)).build())
				.emit(dust("mist", Gradient.of(0, 0xE8F6FF, 1, 0xC8DCEC), 0.55F).burst(70).shape(Shape.sphere(10)).velocity(Velocity.radial(0.8F, 1.6F))
						.drag(0.03F).life(100, 180).size(10, 16).build())
				.emit(shock(180, 40, 0xD8F0FF, 0.6F).build())
				.build());

		// HIVE QUEEN: cells of light lifting off the rising comb, honey dripping.
		FxEngine.register(EffectDef.builder(VfxIds.HIVE_RISE).lod(400, 2600).maxAge(120)
				.emit(EmitterDef.builder("cells").burst(8).onGround().shape(Shape.disc(3)).velocity(Velocity.up(0.1F, 0.3F, 0.3F)).module(Module.curl(6, 0.01F))
						.life(30, 60).size(0.7F, 1.4F).spin(-0.05F, 0.05F).sprite(FxSprites.HEX).color(HONEY).alphaOverLife(Curve.BELL).build())
				.emit(EmitterDef.builder("drips").burst(6).shape(Shape.disc(3)).offset(0, 4, 0).gravity(0.04F).collide(0.0F, 1.0F, 1).life(20, 40)
						.size(0.2F, 0.35F).sprite(FxSprites.GLOW).color(Gradient.of(0, 0xFFD040, 1, 0xC07010)).alphaOverLife(Curve.FADE_OUT).build())
				.build());

		// HIVE QUEEN: the swarm - golden motes wheeling up into the sky.
		FxEngine.register(EffectDef.builder(VfxIds.HIVE_SWARM).lod(600, 4000).maxAge(120)
				.emit(EmitterDef.builder("bees").priority(Priority.HERO).burst(40).shape(Shape.sphere(10)).velocity(Velocity.swirl(0.3F, 0.7F))
						.velocity(Velocity.up(0.1F, 0.4F, 0.4F)).module(Module.vortex(0.12F, 0.02F)).module(Module.jitter(0.08F)).life(40, 80)
						.size(0.3F, 0.5F).sprite(FxSprites.FLARE).color(HONEY).alphaOverLife(Curve.BELL).build())
				.emit(EmitterDef.builder("cells").burst(6).shape(Shape.sphere(8)).velocity(Velocity.random(0.05F, 0.2F)).life(20, 40).size(1, 2)
						.sprite(FxSprites.HEX).color(HONEY).alphaOverLife(Curve.BELL).build())
				.build());

		// HIVE QUEEN: the sting - a golden flash, a burst of honeycomb light, a shock.
		FxEngine.register(EffectDef.builder(VfxIds.HIVE_STING).lod(900, 6000).maxAge(220)
				.cue(0, EffectDef.light(1.4F, 0xFFC830))
				.emit(flash("flash", 50, 9, 0xFFC830).build())
				.emit(EmitterDef.builder("cells").priority(Priority.HERO).burst(120).shape(Shape.sphere(6)).velocity(Velocity.radial(0.6F, 1.6F))
						.drag(0.03F).life(30, 70).size(1.5F, 3.0F).spin(-0.08F, 0.08F).sprite(FxSprites.HEX).color(HONEY).alphaOverLife(Curve.FADE_OUT).build())
				.emit(dust("dust", Gradient.of(0, 0x9A8460, 1, 0xB8A888), 0.55F).burst(60).onGround().shape(Shape.ring(10, 4)).velocity(Velocity.radial(0.8F, 1.6F))
						.velocity(Velocity.up(0.1F, 0.4F, 0.3F)).drag(0.03F).life(70, 120).size(5, 9).build())
				.emit(shock(120, 36, 0xFFD060, 0.6F).build())
				.build());

		// GEARSTORM: sparks where the teeth mesh, and chips of brass thrown off.
		FxEngine.register(EffectDef.builder(VfxIds.GEAR_SPARKS).lod(400, 2600).maxAge(60)
				.emit(VfxLibrary.sparkShower("sparks", 50, 0.3F, 0.9F, SPARK, null))
				.emit(EmitterDef.builder("cogs").layer(Layer.SMOKE).burst(5).shape(Shape.sphere(1)).velocity(Velocity.random(0.2F, 0.5F))
						.velocity(Velocity.up(0.2F, 0.5F, 0.5F)).gravity(0.05F).collide(0.3F, 0.6F, 1).life(20, 40).size(0.3F, 0.55F).spin(-0.5F, 0.5F)
						.sprite(FxSprites.COG).color(BRASS).shade(0.75F).emissive(Curve.constant(0)).build())
				.build());

		// GEARSTORM: a gear rolling through the land like a saw - earth sprayed up behind it, sparks, cogs.
		FxEngine.register(EffectDef.builder(VfxIds.GEAR_SAW).lod(600, 4000).maxAge(100)
				.emit(EmitterDef.builder("earth").priority(Priority.HERO).layer(Layer.SMOKE).burst(24).onGround().shape(Shape.disc(2))
						.velocity(Velocity.along(0.6F, 1.4F, 0.5F)).velocity(Velocity.up(0.5F, 1.2F, 0.3F)).gravity(0.05F).collide(0.3F, 0.5F, 1)
						.life(30, 60).size(0.4F, 0.8F).spin(-0.4F, 0.4F).sprite(FxSprites.DUST).color(0x6A5C4A).shade(0.7F).emissive(Curve.constant(0)).build())
				.emit(VfxLibrary.sparkShower("sparks", 40, 0.4F, 1.1F, SPARK, null))
				.emit(EmitterDef.builder("cogs").layer(Layer.SMOKE).burst(6).shape(Shape.sphere(1)).velocity(Velocity.along(0.3F, 0.8F, 0.6F))
						.gravity(0.05F).collide(0.3F, 0.6F, 1).life(20, 40).size(0.3F, 0.6F).spin(-0.5F, 0.5F).sprite(FxSprites.COG).color(BRASS)
						.shade(0.75F).emissive(Curve.constant(0)).build())
				.emit(dust("dust", Gradient.of(0, 0x7A6C5A, 1, 0x9A8C7A), 0.5F).burst(4).onGround().shape(Shape.disc(3)).velocity(Velocity.up(0.2F, 0.5F, 0.4F))
						.drag(0.04F).life(50, 90).size(4, 7).build())
				.build());

		// GEARSTORM: the great gear slamming down - cogs and earth burst out, a shock rings across the land.
		FxEngine.register(EffectDef.builder(VfxIds.GEAR_SLAM).lod(900, 6000).maxAge(220)
				.cue(0, EffectDef.light(1.0F, 0xFFD080))
				.emit(EmitterDef.builder("cogs").priority(Priority.HERO).layer(Layer.SMOKE).burst(140).onGround().shape(Shape.ring(20, 3))
						.velocity(Velocity.radial(0.5F, 1.4F)).velocity(Velocity.up(0.5F, 1.4F, 0.4F)).gravity(0.05F).collide(0.3F, 0.5F, 1).life(40, 80)
						.size(0.6F, 1.4F).spin(-0.4F, 0.4F).sprite(FxSprites.COG).color(BRASS).shade(0.75F).emissive(Curve.constant(0)).build())
				.emit(dust("dust", Gradient.of(0, 0x8A7E6C, 1, 0xA89C88), 0.65F).burst(120).onGround().shape(Shape.ring(22, 5))
						.velocity(Velocity.radial(1.0F, 1.8F)).velocity(Velocity.up(0.1F, 0.5F, 0.3F)).drag(0.03F).life(80, 140).size(6, 10).build())
				.emit(VfxLibrary.sparkShower("sparks", 120, 0.5F, 1.5F, SPARK, null))
				.emit(shock(160, 40, 0xFFE0A0, 0.6F).build())
				.build());
	}

	// ------------------------------------------------------------------ city

	private static void city() {
		// DOMINO EFFECT: a building coming down - brick chips flung on ahead, a plume of dust off its whole length.
		FxEngine.register(EffectDef.builder(VfxIds.DOMINO_FALL).lod(600, 4000).maxAge(200)
				.emit(EmitterDef.builder("chips").priority(Priority.HERO).layer(Layer.SMOKE).burst(40).shape(Shape.sphere(5))
						.velocity(Velocity.along(0.4F, 1.1F, 0.6F)).velocity(Velocity.up(0.3F, 0.8F, 0.4F)).gravity(0.05F).collide(0.3F, 0.5F, 1)
						.life(30, 60).size(0.6F, 1.1F).spin(-0.4F, 0.4F).sprite(FxSprites.CHIPS).color(BRICK).shade(0.7F).emissive(Curve.constant(0)).build())
				.emit(dust("plume", CONCRETE, 0.6F).burst(26).onGround().shape(Shape.box(4, 1, 4)).velocity(Velocity.along(0.3F, 0.8F, 0.6F))
						.velocity(Velocity.up(0.2F, 0.6F, 0.3F)).drag(0.03F).module(Module.curl(10, 0.008F)).life(80, 140).size(5, 9)
						.sizeOverLife(Curve.RISE).build())
				.build());

		// DOMINO EFFECT: the finger touching the first building - a flash and a ring.
		FxEngine.register(EffectDef.builder(VfxIds.DOMINO_PUSH).lod(800, 5000).maxAge(80)
				.cue(0, EffectDef.light(1.0F, 0xFFF0C0))
				.emit(flash("flash", 16, 8, 0xFFF0C0).build())
				.emit(EmitterDef.builder("ring").burst(1).mode(Mode.BILLBOARD).size(24, 24).life(16, 16).sizeOverLife(Curve.EASE_OUT)
						.sprite(FxSprites.RING).color(0xFFF4D8).alphaOverLife(Curve.FADE_OUT).build())
				.build());

		// GLASS REQUIEM: the city turning to glass - glints running over it in every colour.
		FxEngine.register(EffectDef.builder(VfxIds.GLASS_VITRIFY).lod(500, 3600).maxAge(80)
				.emit(EmitterDef.builder("glints").burst(14).shape(Shape.column(3, 14)).velocity(Velocity.up(0.05F, 0.2F, 0.4F)).life(16, 36)
						.size(0.5F, 1.0F).spin(-0.1F, 0.1F).sprite(FxSprites.GLASS_SHARD).color(PRISM).alphaOverLife(Curve.BELL).build())
				.emit(EmitterDef.builder("stars").burst(6).shape(Shape.column(3, 14)).life(8, 16).size(0.4F, 0.8F).sprite(FxSprites.FLARE).color(0xFFFFFF)
						.alphaOverLife(Curve.FADE_OUT).build())
				.build());

		// GLASS REQUIEM: a building shattering - shards of every colour bursting out and raining down.
		FxEngine.register(EffectDef.builder(VfxIds.GLASS_SHATTER).lod(600, 4000).maxAge(160)
				.emit(EmitterDef.builder("shards").priority(Priority.HERO).layer(Layer.SMOKE).burst(70).shape(Shape.column(4, 16))
						.velocity(Velocity.radial(0.3F, 1.0F)).velocity(Velocity.up(0.2F, 0.6F, 0.5F)).gravity(0.045F).collide(0.25F, 0.6F, 2).life(40, 90)
						.size(0.4F, 1.0F).spin(-0.5F, 0.5F).sprite(FxSprites.GLASS_SHARD).color(GLASS).shade(1.0F).alpha(0.9F).emissive(Curve.constant(0.4F))
						.build())
				.emit(EmitterDef.builder("glints").burst(30).shape(Shape.column(4, 16)).velocity(Velocity.radial(0.2F, 0.8F)).life(10, 24).size(0.4F, 0.9F)
						.sprite(FxSprites.GLASS_SHARD).color(PRISM).alphaOverLife(Curve.FADE_OUT).build())
				.build());

		// GLASS REQUIEM: the note - a white flash, a ring of light rolling out over the city.
		FxEngine.register(EffectDef.builder(VfxIds.GLASS_NOTE).lod(1200, 8000).maxAge(160)
				.cue(0, EffectDef.light(1.5F, 0xFFFFFF))
				.emit(flash("flash", 90, 12, 0xF0F8FF).build())
				.emit(EmitterDef.builder("ring").priority(Priority.HERO).burst(1).onGround().offset(0, 1, 0).mode(Mode.FLAT).fixedRotation().size(260, 260)
						.life(60, 60).sizeOverLife(Curve.EASE_OUT).sprite(FxSprites.TOLL).color(0xF4FAFF).alphaOverLife(Curve.FADE_OUT).build())
				.emit(EmitterDef.builder("shards").burst(80).shape(Shape.sphere(12)).velocity(Velocity.radial(0.6F, 1.6F)).life(30, 60).size(0.6F, 1.4F)
						.spin(-0.2F, 0.2F).sprite(FxSprites.GLASS_SHARD).color(PRISM).alphaOverLife(Curve.FADE_OUT).build())
				.build());
	}
}
