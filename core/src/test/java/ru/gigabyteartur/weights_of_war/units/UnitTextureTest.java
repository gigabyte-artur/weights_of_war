package ru.gigabyteartur.weights_of_war.units;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;
import ru.gigabyteartur.weights_of_war.TextureCache;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class UnitTextureTest extends HeadlessGdxTest
{
    private final boolean originalDebugMode = GameWorld.getDebugMode();

    static Stream<Arguments> unitTypes()
    {
        return Stream.of(
                Arguments.of("swordman.png", UnitSwordman.class),
                Arguments.of("archer.png", UnitArcher.class),
                Arguments.of("shieldman.png", UnitShieldman.class),
                Arguments.of("priest.png", UnitPriest.class),
                Arguments.of("scout.png", UnitScout.class));
    }

    private GL20 originalGl;

    @BeforeEach
    void allowBatchBuffers()
    {
        originalGl = Gdx.gl;
        Gdx.gl = Gdx.gl20 = (GL20) Proxy.newProxyInstance(GL20.class.getClassLoader(),
                new Class<?>[]{GL20.class}, (proxy, method, args) ->
                {
                    if (method.getName().equals("glGenBuffer")) return 1;
                    return method.invoke(originalGl, args);
                });
    }

    @AfterEach
    void restoreGlobalState()
    {
        GameWorld.setDebugMode(originalDebugMode);
        Gdx.gl = Gdx.gl20 = originalGl;
    }

    @ParameterizedTest
    @MethodSource("unitTypes")
    void renderingSwitchesTexturesAndClassBackgroundOnExistingAndReusedUnits(
            String filename, Class<? extends BattleUnitCommon> type) throws Exception
    {
        Texture original = TextureCache.GetTexture(filename);
        Texture transparent = new Texture(1, 1, com.badlogic.gdx.graphics.Pixmap.Format.RGBA8888);
        TextureCache.PutTexture("transparent/" + filename, transparent);
        BattleUnitCommon unit = type.getDeclaredConstructor().newInstance();
        unit.setXY(40, 50);

        try (RecordingBatch batch = new RecordingBatch())
        {
            GameWorld.setDebugMode(false);
            unit.Show(batch);
            assertSame(transparent, batch.objectTextures.get(0));
            assertEquals(1, batch.objectTextures.size(), "ordinary mode must not draw a class background");

            batch.objectTextures.clear();
            GameWorld.setDebugMode(true);
            unit.Show(batch);
            assertEquals(2, batch.objectTextures.size());
            assertNotSame(original, batch.objectTextures.get(0));
            assertSame(original, batch.objectTextures.get(1));

            type.getMethod("Reset", int.class, int.class).invoke(unit, 40, 50);
            batch.objectTextures.clear();
            GameWorld.setDebugMode(false);
            unit.Show(batch);
            assertSame(transparent, batch.objectTextures.get(0));
            assertEquals(1, batch.objectTextures.size());
        }
    }

    @ParameterizedTest
    @MethodSource("unitTypes")
    void ordinaryModeAssetsHaveTransparentBackgroundAndPreserveDimensions(
            String filename, Class<? extends BattleUnitCommon> type) throws Exception
    {
        BufferedImage original = ImageIO.read(Path.of("../assets", filename).toFile());
        Path path = Path.of("../assets/transparent", filename);
        assertTrue(path.toFile().isFile(), "transparent texture missing: " + filename);
        BufferedImage transparent = ImageIO.read(path.toFile());
        assertNotNull(transparent);
        assertTrue(transparent.getColorModel().hasAlpha());
        assertEquals(original.getWidth(), transparent.getWidth());
        assertEquals(original.getHeight(), transparent.getHeight());
        int width = transparent.getWidth();
        int height = transparent.getHeight();
        assertEquals(0, transparent.getRGB(0, 0) >>> 24);
        assertEquals(0, transparent.getRGB(width - 1, 0) >>> 24);
        assertEquals(0, transparent.getRGB(0, height - 1) >>> 24);
        assertEquals(0, transparent.getRGB(width - 1, height - 1) >>> 24);
        int clearPixels = 0;
        int opaquePixels = 0;
        for (int y = 0; y < height; y++)
        {
            for (int x = 0; x < width; x++)
            {
                int alpha = transparent.getRGB(x, y) >>> 24;
                if (alpha == 0) clearPixels++;
                if (alpha == 255) opaquePixels++;
            }
        }
        assertTrue(clearPixels > width * height / 4, "background must be transparent");
        assertTrue(opaquePixels > width * height / 10, "unit must remain visible");
    }

    private static class RecordingBatch extends SpriteBatch implements AutoCloseable
    {
        private final ArrayList<Texture> objectTextures = new ArrayList<>();
        private final ShaderProgram shader;

        RecordingBatch()
        {
            this(new ShaderProgram("", ""));
        }

        private RecordingBatch(ShaderProgram shader)
        {
            super(100, shader);
            this.shader = shader;
        }

        @Override
        public void draw(Texture texture, float x, float y, float width, float height)
        {
            if (x == 40 && y == 50 && width == 25 && height == 25)
            {
                objectTextures.add(texture);
            }
        }

        @Override
        public void draw(Texture texture, float[] vertices, int offset, int count)
        {
        }

        @Override
        public void close()
        {
            dispose();
            shader.dispose();
        }
    }
}
