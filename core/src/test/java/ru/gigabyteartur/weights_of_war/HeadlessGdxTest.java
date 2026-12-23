package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.headless.HeadlessApplication;
import com.badlogic.gdx.backends.headless.HeadlessApplicationConfiguration;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import org.junit.jupiter.api.BeforeAll;

import ru.gigabyteartur.weights_of_war.chronicle.ChronicleWriter;

import java.io.File;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * База для тестов, которым нужна инициализированная среда libGDX (headless).
 * <p>
 * Headless-бэкенд не выставляет GL-контекст, а {@link Texture} требует {@link Gdx#gl}.
 * Поэтому здесь подставляется no-op заглушка GL20, а загрузка текстур подменяется
 * заглушками — так конструкторы юнитов и зданий не обращаются к реальному GPU и файлам.
 */
public abstract class HeadlessGdxTest
{
    private static boolean initialized = false;

    @BeforeAll
    public static void initGdx()
    {
        if (initialized)
        {
            return;
        }
        initialized = true;

        HeadlessApplicationConfiguration config = new HeadlessApplicationConfiguration();
        new HeadlessApplication(new ApplicationAdapter() {}, config);

        // Настоящий MockGraphics запоминается именно здесь: классы, идущие позже,
        // ставят свои заглушки, и поймать оригинал после них было бы уже нельзя.
        realGraphics = Gdx.graphics;

        Gdx.gl = noOpGL20();
        Gdx.gl20 = Gdx.gl;

        // Заглушки текстур (без чтения файлов и нативного Pixmap).
        TextureCache.PutTexture("core.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("tower.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("goldmine.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("lifewell.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("ballista.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("cannon.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("medicaltent.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("outpost.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("engineersworkshop.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("barbarian_camp.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("swordman.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("archer.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("shieldman.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("priest.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("scout.png", new Texture(1, 1, Pixmap.Format.RGBA8888));

        HideChroniclesOutsideUserDirectory();
    }

    private static File chroniclesStubDir;

    // Тесты доходят до конца партии (конец игры выгружает летопись на диск), и почти
    // ни один из них про ChronicleWriter не знает. Без подмены каждая такая партия
    // оставляла бы файл в домашнем каталоге пользователя, где его создаёт только игра.
    private static void HideChroniclesOutsideUserDirectory()
    {
        chroniclesStubDir = new File(System.getProperty("java.io.tmpdir"),
                "wow-test-chronicles-" + System.nanoTime());
        chroniclesStubDir.mkdirs();
        SetChronicleDirectory(chroniclesStubDir.getAbsolutePath());
        final File leftovers = chroniclesStubDir;
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable()
        {
            @Override
            public void run()
            {
                DeleteRecursively(leftovers);
                leftovers.delete();
            }
        }));
    }

    // Куда летопись пишет процесс тестов — туда же возвращают управление классы,
    // которые временно уводят её в свой каталог.
    public static String GetChroniclesDirForTests()
    {
        return chroniclesStubDir.getAbsolutePath();
    }

    // Путь к каталогу летописи задаёт package-private хук ChronicleWriter: доступ к нему
    // через рефлексию, чтобы тестовая обвязка не превращалась в часть боевого API.
    public static void SetChronicleDirectory(String path)
    {
        try
        {
            Method method = ChronicleWriter.class.getDeclaredMethod("SetDirectoryForTests", String.class);
            method.setAccessible(true);
            method.invoke(null, path);
        }
        catch (Exception e)
        {
            throw new RuntimeException(e);
        }
    }

    private static void DeleteRecursively(File file)
    {
        File[] children = file.listFiles();
        if (children != null)
        {
            for (File child : children)
            {
                DeleteRecursively(child);
            }
        }
    }

    private static Graphics realGraphics;
    private static Graphics sizeStub;
    private static int screenWidth;
    private static int screenHeight;

    // Задаёт «размер окна», который видят Gdx.graphics.getWidth()/getHeight().
    // Headless-бэкенд всегда отвечает 0x0 (MockGraphics), а camera.unproject берёт оттуда
    // высоту окна для Y-инверсии и для перевода пикселей в мир — без этой подмены
    // проверять соответствие «экран <-> мир» в тестах бессмысленно.
    // setScreenSize(0, 0) возвращает исходное поведение headless.
    //
    // Заглушка ставится при каждом вызове, а не один раз на процесс: часть классов
    // подменяет Gdx.graphics своей заглушкой (часы, дельта-тайм), и однократная
    // установка отдавала им экран назад — следующий класс получал 0x0 вместо своего
    // размера, и вёрстка окна разбирались уже не те, что проверялись.
    public static void setScreenSize(int width, int height)
    {
        screenWidth = width;
        screenHeight = height;
        if (realGraphics == null)
        {
            realGraphics = Gdx.graphics;
        }
        if (sizeStub == null)
        {
            final Graphics delegate = realGraphics;
            sizeStub = (Graphics) Proxy.newProxyInstance(
                Graphics.class.getClassLoader(),
                new Class<?>[] { Graphics.class },
                new InvocationHandler()
                {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable
                    {
                        String name = method.getName();
                        if ("getWidth".equals(name) || "getBackBufferWidth".equals(name))
                        {
                            return screenWidth;
                        }
                        if ("getHeight".equals(name) || "getBackBufferHeight".equals(name))
                        {
                            return screenHeight;
                        }
                        try
                        {
                            return method.invoke(delegate, args);
                        }
                        catch (InvocationTargetException e)
                        {
                            throw e.getCause();
                        }
                    }
                });
        }
        Gdx.graphics = sizeStub;
    }

    // Возвращает GL20-заглушку, все методы которой возвращают значение по умолчанию.
    private static GL20 noOpGL20()
    {
        return (GL20) Proxy.newProxyInstance(
            GL20.class.getClassLoader(),
            new Class<?>[] { GL20.class },
            new InvocationHandler()
            {
                @Override
                public Object invoke(Object proxy, Method method, Object[] args)
                {
                    Class<?> returnType = method.getReturnType();
                    if (returnType == boolean.class) return false;
                    if (returnType == int.class) return 0;
                    if (returnType == float.class) return 0f;
                    if (returnType == long.class) return 0L;
                    if (returnType == double.class) return 0d;
                    if (returnType == short.class) return (short) 0;
                    if (returnType == byte.class) return (byte) 0;
                    if (returnType == char.class) return (char) 0;
                    return null;
                }
            }
        );
    }
}
