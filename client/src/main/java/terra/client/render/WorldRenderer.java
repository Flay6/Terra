package terra.client.render;

import java.util.Comparator;
import java.util.List;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.ScreenUtils;

import terra.shared.base.BaseState;
import terra.shared.data.DungeonConfig;
import terra.shared.dungeon.TrapCycle;
import terra.shared.world.TileMap;
import terra.shared.world.TileType;

/**
 * Zeichnet die Welt in mehreren Durchgängen: Welt, Schatten, Lichtkarte, Sonnenstrahlen, Partikel,
 * Bloom, Farbkorrektur. Alles läuft in der internen Auflösung, vergrößert wird erst am Ende.
 */
public final class WorldRenderer implements Disposable {
    /**
     * Alles, was ein Bild außer der Karte braucht.
     *
     * @param place    {@code null} für die Tageszeit
     * @param trapTick Tick, zu dem die Stacheln gezeigt werden
     */
    public record Scene(CameraView camera, List<Figure> figures, List<Mark> marks, List<Glow> glows, Bursts bursts,
                        double hour, String place, int trapTick, float delta) {
    }

    private static final int WIDTH = PixelViewport.WIDTH;
    private static final int HEIGHT = PixelViewport.HEIGHT;
    private static final float FLAME_FRAME_SECONDS = 0.11f;
    private static final int TREE_MAX_WIDTH = 96;
    private static final int TREE_MAX_HEIGHT = 128;
    /** So weit außerhalb des Bildes kann ein Baum stehen, dessen Schatten noch hineinreicht. */
    private static final int SHADOW_REACH_X = 230;
    /** So viele Figuren können zugleich hinter Baumkronen sichtbar bleiben, siehe world.frag. */
    private static final int MAX_UNCOVERED_FIGURES = 20;
    private static final float FIGURE_HEIGHT_ABOVE = 0.1f;
    private static final int TORCH_LIGHT_HEIGHT = 22;
    private static final int TORCH_LIGHT_RADIUS = 108;
    private static final int TORCH_FLAME_HEIGHT = 17;
    private static final int PORTAL_GLOW_HEIGHT = 5;
    private static final int RUNE_GLOW_HEIGHT = 9;
    /** Wert in der Höhe des Weltbildes, ab dem ein Pixel von selbst leuchtet, siehe compose.frag. */
    private static final float EMISSIVE = 1;
    private static final float SHADOW_BLUR = 0.85f;

    private final TileMap map;
    private final DungeonConfig traps;
    private final GraphicsSettings settings;
    private final LightMoods moods;
    private final Scenery scenery;
    private final Trample trample;
    private final Particles particles;
    private final SpriteAtlas atlas = SpriteAtlas.ofWorld();
    private final Texture ground;
    private final Texture noise = Textures.noise();
    private final Texture glow = Textures.glow();
    private final Texture dot = Textures.dot();

    private final Shaders shaders = new Shaders();
    private final ShaderProgram groundShader = shaders.load("screen", "ground");
    private final ShaderProgram worldShader = shaders.load("world", "world");
    private final ShaderProgram shadowShader = shaders.load("world", "shadow");
    private final ShaderProgram blurShader = shaders.load("screen", "blur");
    private final ShaderProgram lightShader = shaders.load("screen", "light");
    private final ShaderProgram composeShader = shaders.load("screen", "compose");
    private final ShaderProgram raysShader = shaders.load("screen", "rays");
    private final ShaderProgram brightShader = shaders.load("screen", "bright");
    private final ShaderProgram gradeShader = shaders.load("screen", "grade");

    private final FrameBuffer worldTarget = ScreenPass.target(WIDTH, HEIGHT, TextureFilter.Nearest);
    private final FrameBuffer shadowTarget = ScreenPass.target(WIDTH, HEIGHT, TextureFilter.Linear);
    private final FrameBuffer softShadowA = ScreenPass.target(WIDTH / 2, HEIGHT / 2, TextureFilter.Linear);
    private final FrameBuffer softShadowB = ScreenPass.target(WIDTH / 2, HEIGHT / 2, TextureFilter.Linear);
    private final FrameBuffer lightTarget = ScreenPass.target(WIDTH, HEIGHT, TextureFilter.Nearest);
    private final FrameBuffer sceneTarget = ScreenPass.target(WIDTH, HEIGHT, TextureFilter.Linear);
    private final FrameBuffer bloomA = ScreenPass.target(WIDTH / 4, HEIGHT / 4, TextureFilter.Linear);
    private final FrameBuffer bloomB = ScreenPass.target(WIDTH / 4, HEIGHT / 4, TextureFilter.Linear);

    private final ScreenPass pass = new ScreenPass();
    private final WorldBatch sprites = new WorldBatch();
    private final SpriteBatch batch = new SpriteBatch();
    private final Matrix4 projection = new Matrix4();
    private final ShapeRenderer shapes = new ShapeRenderer();
    private final float[] figureData = new float[MAX_UNCOVERED_FIGURES * 3];
    private float time;
    private LightMood mood;
    private SunDirection sun;
    private int spriteCount;
    private int drawCalls;

    public WorldRenderer(TileMap map, long seed, DungeonConfig traps, GraphicsSettings settings, LightMoods moods) {
        this.map = map;
        this.traps = traps;
        this.settings = settings;
        this.moods = moods;
        Terrain terrain = new Terrain(map, seed);
        scenery = new Scenery(map, terrain, seed);
        ground = GroundBaker.bake(map, terrain, seed);
        trample = new Trample(map.pixelWidth(), map.pixelHeight());
        particles = new Particles(seed);
        batch.setBlendFunction(GL20.GL_ONE, GL20.GL_ONE);
    }

    /** Übernimmt ein geändertes Tile in die Landschaft. */
    public void change(int tileX, int tileY, TileType type) {
        scenery.change(tileX, tileY, type);
    }

    /** Zeigt die Gebäude der Basis in ihrer jetzigen Ausbaustufe. */
    public void show(BaseState base) {
        scenery.show(base);
    }

    /** Sprites im letzten Bild, für die Anzeige der Infos. */
    public int spriteCount() {
        return spriteCount;
    }

    /** Zeichenaufrufe für Sprites im letzten Bild. */
    public int drawCalls() {
        return drawCalls;
    }

    /** Berechnet das Bild in eigene Puffer. Danach gibt {@link #present} es aus. */
    public void render(Scene scene) {
        time += scene.delta();
        CameraView camera = scene.camera();
        List<Figure> figures = scene.figures().stream().filter(figure -> isInView(figure, camera))
                .sorted(Comparator.comparingInt(Figure::y).reversed()).toList();
        mood = scene.place() == null ? moods.at(scene.hour()) : moods.place(scene.place());
        sun = scene.place() == null ? SunDirection.at(scene.hour()) : SunDirection.FIXED;
        trample.press(figures, time);
        particles.update(camera, time, scene.delta(), mood.darkness(), settings.isOn(Effect.WIND));
        spriteCount = 0;
        drawCalls = 0;

        Gdx.gl.glDisable(GL20.GL_BLEND);
        drawWorld(camera, figures, scene.trapTick());
        drawShadows(camera, figures);
        drawLight(camera, figures, scene.glows());
        compose();
        drawMarks(camera, scene.marks());
        if (settings.isOn(Effect.SUN_RAYS)) {
            drawRays(camera);
        }
        if (settings.isOn(Effect.PARTICLES)) {
            drawParticles(camera);
        }
        drawGlows(camera, scene.glows(), scene.bursts());
        if (settings.isOn(Effect.BLOOM)) {
            drawBloom();
        }
    }

    /** Gibt das fertige Bild mit Farbkorrektur in den gerade aktiven Puffer aus. */
    public void present() {
        boolean grading = settings.isOn(Effect.GRADING);
        gradeShader.bind();
        ScreenPass.bind(gradeShader, "u_bloom", bloomA.getColorBufferTexture(), 1);
        ScreenPass.bind(gradeShader, "u_scene", sceneTarget.getColorBufferTexture(), 0);
        gradeShader.setUniformf("u_bloomStrength", settings.isOn(Effect.BLOOM) ? 0.38f : 0);
        float[] tint = mood.tint();
        gradeShader.setUniformf("u_tint", grading ? tint[0] : 1, grading ? tint[1] : 1, grading ? tint[2] : 1);
        gradeShader.setUniformf("u_saturation", grading ? mood.saturation() : 1);
        gradeShader.setUniformf("u_contrast", grading ? mood.contrast() : 1);
        gradeShader.setUniformf("u_vignette", grading ? 0.28f : 0);
        Gdx.gl.glDisable(GL20.GL_BLEND);
        pass.draw(gradeShader);
    }

    private void drawWorld(CameraView camera, List<Figure> figures, int trapTick) {
        worldTarget.begin();
        groundShader.bind();
        setCamera(groundShader, camera);
        ScreenPass.bind(groundShader, "u_noise", noise, 1);
        ScreenPass.bind(groundShader, "u_ground", ground, 0);
        groundShader.setUniformf("u_mapSize", map.pixelWidth(), map.pixelHeight());
        groundShader.setUniformf("u_time", time);
        pass.draw(groundShader);

        worldShader.bind();
        setCamera(worldShader, camera);
        worldShader.setUniformf("u_texel", 1f / atlas.texture().getWidth(), 1f / atlas.texture().getHeight());
        worldShader.setUniformf("u_time", time);
        for (int i = 0; i < Math.min(figures.size(), MAX_UNCOVERED_FIGURES); i++) {
            figureData[i * 3] = figures.get(i).x();
            figureData[i * 3 + 1] = figures.get(i).y() + Figure.HEIGHT / 2f;
        }
        worldShader.setUniform3fv("u_figures", figureData, 0, figureData.length);
        sprites.begin(worldShader, atlas.texture());
        drawSpikes(camera, trapTick);
        drawSorted(camera, figures);
        drawCalls += sprites.end();
        worldTarget.end();
    }

    /** Liegen flach am Boden und damit unter allen Figuren. */
    private void drawSpikes(CameraView camera, int tick) {
        int size = SpriteSheet.SPIKES.frameWidth();
        for (Scenery.Spikes spikes : scenery.spikes()) {
            if (spikes.x() + size <= camera.left() || spikes.x() >= camera.left() + WIDTH
                    || spikes.y() + size <= camera.bottom() || spikes.y() >= camera.bottom() + HEIGHT) {
                continue;
            }
            int column = switch (TrapCycle.phase(traps, spikes.type(), tick)) {
                case REST -> 0;
                case WARN -> tick / 6 % 2 == 0 ? 1 : 2;
                case ACTIVE -> 3;
            };
            sprites.draw(atlas.get(SpriteSheet.SPIKES, column, 0), spikes.x(), spikes.y(), 0, 0, 0, 0, 0, 0);
            spriteCount++;
        }
    }

    /** Hintere Dinge zuerst. {@code figures} ist schon von hinten nach vorne sortiert. */
    private void drawSorted(CameraView camera, List<Figure> figures) {
        int drawn = 0;
        int firstRow = rowOf(camera.bottom() - TREE_MAX_HEIGHT);
        for (int row = rowOf(camera.bottom() + HEIGHT); row >= firstRow; row--) {
            for (Prop prop : scenery.row(row)) {
                while (drawn < figures.size() && figures.get(drawn).y() > prop.y()) {
                    drawFigure(figures.get(drawn++));
                }
                if (visible(prop, camera, 0)) {
                    drawProp(prop, figures, drawn);
                }
            }
        }
        while (drawn < figures.size()) {
            drawFigure(figures.get(drawn++));
        }
    }

    /** @param behind so viele der Figuren stehen weiter hinten als das Ding */
    private void drawProp(Prop prop, List<Figure> figures, int behind) {
        spriteCount++;
        boolean windy = settings.isOn(Effect.WIND) && prop.sway() > 0;
        float gust = windy ? Wind.gust(prop.x(), prop.y(), time) : 0;
        float bend = windy ? Wind.sway(prop.x(), prop.y(), time, gust) * prop.sway() : 0;
        if (!prop.solid() && prop.sway() > 0) {
            bend += trample.bendAt(prop.x(), prop.y(), time) * Math.min(1, prop.sway() / 2.5f);
        }
        float flutter = windy ? prop.flutter() * (0.55f + 0.6f * gust) : 0;
        int mask = prop.isCovering() ? coveredFigures(prop, figures, behind) : 0;
        float glimmer = prop.solid() ? 0 : gust * 0.24f;
        float top = Math.min(0.9f, prop.sheet().frameHeight() / 110f);
        sprites.draw(atlas.get(prop.sheet(), prop.variant(), 0), prop.left(), prop.y(), bend, flutter, mask,
                glimmer, 0, top);
        if (prop.shining()) {
            drawShining(prop);
        }
        if (prop.sheet() == SpriteSheet.TORCH) {
            int frame = (int) (time / FLAME_FRAME_SECONDS + prop.x()) % SpriteSheet.FLAME.columns();
            sprites.draw(atlas.get(SpriteSheet.FLAME, frame, 0), prop.x() - SpriteSheet.FLAME.frameWidth() / 2f,
                    prop.y() + TORCH_FLAME_HEIGHT, bend, 0, 0, 0, EMISSIVE, EMISSIVE);
        }
    }

    private void drawShining(Prop prop) {
        boolean portal = prop.sheet() == SpriteSheet.PORTAL;
        SpriteSheet sheet = portal ? SpriteSheet.PORTAL_GLOW : SpriteSheet.RUNE_GLOW;
        int frame = (int) (time * (portal ? 7 : 3) + prop.x()) % sheet.columns();
        sprites.draw(atlas.get(sheet, frame, 0), prop.x() - sheet.frameWidth() / 2f,
                prop.y() + (portal ? PORTAL_GLOW_HEIGHT : RUNE_GLOW_HEIGHT), 0, 0, 0, 0, EMISSIVE, EMISSIVE);
    }

    private static int coveredFigures(Prop tree, List<Figure> figures, int behind) {
        int mask = 0;
        for (int i = 0; i < Math.min(behind, MAX_UNCOVERED_FIGURES); i++) {
            Figure figure = figures.get(i);
            boolean covered = Math.abs(figure.x() - tree.x()) < (tree.sheet().frameWidth() + Figure.WIDTH) / 2
                    && figure.y() - Figure.FOOT_OFFSET < tree.y() + tree.sheet().frameHeight();
            mask |= covered ? 1 << i : 0;
        }
        return mask;
    }

    private void drawFigure(Figure figure) {
        Figure.Held held = figure.held();
        if (held != null && held.behind()) {
            drawHeld(figure, held);
        }
        sprites.drawTurned(region(figure), figure.x(), figure.centerY(), figure.turn(), figure.flash(),
                figure.flash() > 0 ? EMISSIVE : FIGURE_HEIGHT_ABOVE);
        if (held != null && !held.behind()) {
            drawHeld(figure, held);
        }
    }

    private void drawHeld(Figure figure, Figure.Held held) {
        double angle = Math.toRadians(held.degrees());
        sprites.drawTurned(atlas.get(held.weapon(), 0, 0), figure.x() + (float) Math.cos(angle) * held.reach(),
                figure.y() + Figure.HAND_HEIGHT + (float) Math.sin(angle) * held.reach(), held.degrees(), 0,
                FIGURE_HEIGHT_ABOVE);
    }

    private TextureRegion region(Figure figure) {
        return atlas.get(figure.sheet(), figure.column(), figure.row());
    }

    private static boolean isInView(Figure figure, CameraView camera) {
        int margin = 48;
        return figure.x() > camera.left() - margin && figure.x() < camera.left() + WIDTH + margin
                && figure.y() > camera.bottom() - margin && figure.y() < camera.bottom() + HEIGHT + margin;
    }

    /** Ankündigungen von Angriffen liegen über der Landschaft, kein Gras und kein Schatten verdeckt sie. */
    private void drawMarks(CameraView camera, List<Mark> marks) {
        if (marks.isEmpty()) {
            return;
        }
        sceneTarget.begin();
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(projection.setToOrtho2D(camera.left(), camera.bottom(), WIDTH, HEIGHT));
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        marks.forEach(mark -> mark.fill(shapes));
        shapes.end();
        shapes.begin(ShapeRenderer.ShapeType.Line);
        marks.forEach(mark -> mark.outline(shapes));
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);
        sceneTarget.end();
    }

    /** Geschosse, Hiebe und Funken leuchten selbst und stehen vor allem anderen. */
    private void drawGlows(CameraView camera, List<Glow> glows, Bursts bursts) {
        sceneTarget.begin();
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        beginBatch(camera);
        for (Glow shining : glows) {
            TextureRegion region = atlas.get(shining.sheet(), shining.column(), 0);
            float width = region.getRegionWidth();
            float height = region.getRegionHeight();
            batch.setColor(shining.tint());
            batch.draw(region, Math.round(shining.x()) - width / 2, Math.round(shining.y()) - height / 2, width / 2,
                    height / 2, width, height, shining.scale(), shining.scale(), shining.degrees());
        }
        bursts.forEachActive(spark -> {
            batch.setColor(spark.red, spark.green, spark.blue, spark.opacity());
            batch.draw(dot, Math.round(spark.x), Math.round(spark.y), spark.size, spark.size);
        });
        batch.end();
        batch.setBlendFunction(GL20.GL_ONE, GL20.GL_ONE);
        sceneTarget.end();
    }

    /** Rot: Schatten der Sonne, Grün: Kontaktschatten direkt unter den Dingen. */
    private void drawShadows(CameraView camera, List<Figure> figures) {
        shadowTarget.begin();
        ScreenUtils.clear(0, 0, 0, 1);
        shadowShader.bind();
        setCamera(shadowShader, camera);
        sprites.begin(shadowShader, atlas.texture());
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_ONE, GL20.GL_ONE);
        boolean cast = settings.isOn(Effect.SHADOWS);
        int lastRow = rowOf(camera.bottom() + HEIGHT + TREE_MAX_HEIGHT);
        for (int row = rowOf(camera.bottom()); row <= lastRow; row++) {
            for (Prop prop : scenery.row(row)) {
                if (prop.solid() && visible(prop, camera, SHADOW_REACH_X)) {
                    drawPropShadow(prop, cast);
                }
            }
        }
        for (Figure figure : figures) {
            sprites.drawContact(atlas.blob(), figure.x(), figure.y() - 2, 18, 8);
            if (cast && figure.turn() == 0) {
                sprites.drawShadow(region(figure), figure.x() - figure.width() / 2f, figure.y() - 2, sun, 0);
            }
        }
        drawCalls += sprites.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);
        shadowTarget.end();
        blur(shadowTarget, softShadowA, softShadowB, SHADOW_BLUR);
    }

    private void drawPropShadow(Prop prop, boolean cast) {
        float width = prop.isTree() ? 34 : prop.sheet().frameWidth() + 2;
        sprites.drawContact(atlas.blob(), prop.x(), prop.y() + 3, width, width * 0.42f);
        if (cast) {
            float bend = settings.isOn(Effect.WIND)
                    ? Wind.sway(prop.x(), prop.y(), time, Wind.gust(prop.x(), prop.y(), time)) * prop.sway() : 0;
            sprites.drawShadow(atlas.get(prop.sheet(), prop.variant(), 0), prop.left(), prop.y() + 2, sun, bend);
        }
    }

    private void drawLight(CameraView camera, List<Figure> figures, List<Glow> glows) {
        lightTarget.begin();
        lightShader.bind();
        setCamera(lightShader, camera);
        setSun(lightShader);
        ScreenPass.bind(lightShader, "u_noise", noise, 2);
        ScreenPass.bind(lightShader, "u_shadow", softShadowA.getColorBufferTexture(), 1);
        ScreenPass.bind(lightShader, "u_world", worldTarget.getColorBufferTexture(), 0);
        float[] ambient = mood.ambient();
        lightShader.setUniformf("u_ambient", ambient[0], ambient[1], ambient[2]);
        lightShader.setUniformf("u_rays", settings.isOn(Effect.SUN_RAYS) ? mood.rays() : 0);
        lightShader.setUniformf("u_clouds", settings.isOn(Effect.CLOUDS) ? 1 : 0);
        lightShader.setUniformf("u_time", time);
        pass.draw(lightShader);
        if (settings.isOn(Effect.POINT_LIGHTS)) {
            drawPointLights(camera, figures, glows);
        }
        lightTarget.end();
    }

    private void drawPointLights(CameraView camera, List<Figure> figures, List<Glow> glows) {
        beginBatch(camera);
        for (Prop torch : scenery.torches()) {
            double flicker = 0.9 + 0.06 * Math.sin(time * 11 + torch.x()) + 0.05 * Math.sin(time * 17.3 + torch.y());
            float strength = (float) flicker * (0.1f + 0.62f * mood.darkness());
            pointLight(camera, torch.x(), torch.y() + TORCH_LIGHT_HEIGHT, TORCH_LIGHT_RADIUS,
                    strength, strength * 0.62f, strength * 0.27f);
        }
        for (Prop building : scenery.buildings()) {
            if (building.variant() > 0) {
                // Warmer Schein aus Tür und Fenstern, am Tag kaum zu sehen.
                float warm = 0.08f + 0.42f * mood.darkness();
                pointLight(camera, building.x(), building.y() + 12, 70, warm, warm * 0.66f, warm * 0.32f);
            }
        }
        for (Prop thing : scenery.furniture()) {
            if (thing.shining()) {
                boolean portal = thing.sheet() == SpriteSheet.PORTAL;
                float pulse = 0.42f + 0.06f * (float) Math.sin(time * 2.3 + thing.x());
                pointLight(camera, thing.x(), thing.y() + 20, portal ? 96 : 52, pulse * 0.35f, pulse * 0.9f, pulse);
            }
        }
        // Ein schwacher Schein hält alle Figuren auch nachts gut sichtbar.
        float around = 0.32f * mood.darkness();
        for (Figure figure : figures) {
            pointLight(camera, figure.x(), figure.y() + 10, 54, around, around * 0.95f, around * 0.8f);
        }
        for (Glow shining : glows) {
            if (shining.lightRadius() > 0) {
                pointLight(camera, shining.x(), shining.y(), shining.lightRadius(), shining.light().r * 0.4f,
                        shining.light().g * 0.4f, shining.light().b * 0.4f);
            }
        }
        if (settings.isOn(Effect.PARTICLES)) {
            particles.forEachVisible(particle -> {
                if (particle.kind == Particles.Kind.FIREFLY) {
                    float strength = particle.brightness * 0.3f;
                    pointLight(camera, particle.x, particle.y, 20, strength * 0.8f, strength, strength * 0.3f);
                }
            });
        }
        batch.end();
    }

    private void pointLight(CameraView camera, float x, float y, float radius, float red, float green, float blue) {
        if (x + radius < camera.left() || x - radius > camera.left() + WIDTH
                || y + radius < camera.bottom() || y - radius > camera.bottom() + HEIGHT) {
            return;
        }
        batch.setColor(Math.min(1, red), Math.min(1, green), Math.min(1, blue), 1);
        batch.draw(glow, x - radius, y - radius * 0.8f, radius * 2, radius * 1.6f);
    }

    private void compose() {
        sceneTarget.begin();
        composeShader.bind();
        ScreenPass.bind(composeShader, "u_light", lightTarget.getColorBufferTexture(), 1);
        ScreenPass.bind(composeShader, "u_world", worldTarget.getColorBufferTexture(), 0);
        pass.draw(composeShader);
        sceneTarget.end();
    }

    private void drawRays(CameraView camera) {
        sceneTarget.begin();
        raysShader.bind();
        setCamera(raysShader, camera);
        setSun(raysShader);
        ScreenPass.bind(raysShader, "u_noise", noise, 1);
        ScreenPass.bind(raysShader, "u_light", lightTarget.getColorBufferTexture(), 0);
        raysShader.setUniformf("u_rays", mood.rays());
        raysShader.setUniformf("u_fog", mood.fog());
        raysShader.setUniformf("u_time", time);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_ONE, GL20.GL_ONE);
        pass.draw(raysShader);
        Gdx.gl.glDisable(GL20.GL_BLEND);
        sceneTarget.end();
    }

    private void drawParticles(CameraView camera) {
        sceneTarget.begin();
        beginBatch(camera);
        particles.forEachVisible(this::drawGlowing);
        batch.end();
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        beginBatch(camera);
        float[] ambient = mood.ambient();
        float[] light = mood.sun();
        batch.setColor(Math.min(1, ambient[0] + light[0] * 0.7f), Math.min(1, ambient[1] + light[1] * 0.7f),
                Math.min(1, ambient[2] + light[2] * 0.7f), 1);
        particles.forEachVisible(this::drawSolid);
        batch.end();
        batch.setBlendFunction(GL20.GL_ONE, GL20.GL_ONE);
        sceneTarget.end();
    }

    private void drawGlowing(Particles.Particle particle) {
        float x = Math.round(particle.x);
        float y = Math.round(particle.y);
        float power = particle.brightness;
        if (particle.kind == Particles.Kind.POLLEN) {
            int size = particle.variant % 4 == 0 ? 2 : 1;
            batch.setColor(0.62f * power, 0.54f * power, 0.3f * power, 1);
            batch.draw(dot, x, y, size, size);
        } else if (particle.kind == Particles.Kind.FIREFLY) {
            batch.setColor(0.4f * power, 0.5f * power, 0.12f * power, 1);
            batch.draw(glow, x - 5, y - 5, 12, 12);
            batch.setColor(power, power, 0.55f * power, 1);
            batch.draw(dot, x, y, 2, 2);
        }
    }

    private void drawSolid(Particles.Particle particle) {
        float x = Math.round(particle.x);
        float y = Math.round(particle.y);
        if (particle.kind == Particles.Kind.LEAF) {
            int frame = (int) (time * 5 + particle.phase * 3) % SpriteSheet.LEAF.columns();
            batch.draw(atlas.get(SpriteSheet.LEAF, frame, particle.variant % SpriteSheet.LEAF.rows()), x, y);
        } else if (particle.kind == Particles.Kind.BUTTERFLY) {
            int step = (int) (time * 13 + particle.phase * 5) % 4;
            batch.draw(atlas.get(SpriteSheet.BUTTERFLY, step == 3 ? 1 : step,
                    particle.variant % SpriteSheet.BUTTERFLY.rows()), x, y);
        }
    }

    private void drawBloom() {
        bloomA.begin();
        brightShader.bind();
        ScreenPass.bind(brightShader, "u_texture", sceneTarget.getColorBufferTexture(), 0);
        pass.draw(brightShader);
        bloomA.end();
        blur(bloomA, bloomA, bloomB, 1);
        blur(bloomA, bloomA, bloomB, 2);
    }

    /** Zeichnet {@code source} waagerecht und senkrecht weich in {@code result}. */
    private void blur(FrameBuffer source, FrameBuffer result, FrameBuffer helper, float radius) {
        blurShader.bind();
        helper.begin();
        ScreenPass.bind(blurShader, "u_texture", source.getColorBufferTexture(), 0);
        blurShader.setUniformf("u_step", radius / helper.getWidth(), 0);
        pass.draw(blurShader);
        helper.end();
        result.begin();
        ScreenPass.bind(blurShader, "u_texture", helper.getColorBufferTexture(), 0);
        blurShader.setUniformf("u_step", 0, radius / result.getHeight());
        pass.draw(blurShader);
        result.end();
    }

    private void beginBatch(CameraView camera) {
        batch.setProjectionMatrix(projection.setToOrtho2D(camera.left(), camera.bottom(), WIDTH, HEIGHT));
        // Der SpriteBatch bindet seine Textur ohne Angabe der Einheit.
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0);
        batch.begin();
    }

    private void setCamera(ShaderProgram shader, CameraView camera) {
        shader.setUniformf("u_camera", camera.left(), camera.bottom());
        shader.setUniformf("u_size", WIDTH, HEIGHT);
    }

    private void setSun(ShaderProgram shader) {
        shader.setUniformf("u_sunDirection", sun.x(), sun.y());
        shader.setUniformf("u_sun", mood.sun()[0], mood.sun()[1], mood.sun()[2]);
    }

    private boolean visible(Prop prop, CameraView camera, int reach) {
        int half = TREE_MAX_WIDTH / 2 + reach;
        return prop.rank() <= settings.plantDensity()
                && prop.x() + half > camera.left() && prop.x() - half < camera.left() + WIDTH;
    }

    private int rowOf(int y) {
        return Math.clamp(Math.floorDiv(y, Scenery.ROW_HEIGHT), 0, scenery.rowCount() - 1);
    }

    @Override
    public void dispose() {
        atlas.dispose();
        ground.dispose();
        noise.dispose();
        glow.dispose();
        dot.dispose();
        shaders.dispose();
        for (FrameBuffer target : List.of(worldTarget, shadowTarget, softShadowA, softShadowB, lightTarget,
                sceneTarget, bloomA, bloomB)) {
            target.dispose();
        }
        pass.dispose();
        sprites.dispose();
        batch.dispose();
        shapes.dispose();
    }
}
