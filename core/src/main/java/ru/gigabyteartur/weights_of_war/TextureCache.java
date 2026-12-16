package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Texture;

import java.util.HashMap;

// Кеширует текстуры по пути, чтобы не загружать одну и ту же текстуру повторно.
public class TextureCache
{
    private static HashMap<String, Texture> textures = new HashMap<String, Texture>();

    // Возвращает текстуру по пути, загружая её при первом обращении.
    public static Texture GetTexture(String path)
    {
        return GetTexture(path, false);
    }

    // То же, но с генерацией mipmaps — нужно для текстур, рисуемых мельче их пиксельного
    // размера, иначе минификация даёт мерцание при движении камеры.
    public static Texture GetTexture(String path, boolean genMipMaps)
    {
        Texture texture = textures.get(path);
        if (texture == null)
        {
            texture = new Texture(Gdx.files.internal(path), genMipMaps);
            if (genMipMaps)
            {
                texture.setFilter(Texture.TextureFilter.MipMapLinearLinear,
                        Texture.TextureFilter.Linear);
            }
            textures.put(path, texture);
        }
        return texture;
    }

    // Регистрирует готовую текстуру в кеше (для тестов и предзагрузки).
    public static void PutTexture(String path, Texture texture)
    {
        textures.put(path, texture);
    }

    // Освобождает все закешированные текстуры.
    public static void Dispose()
    {
        for (Texture texture : textures.values())
        {
            texture.dispose();
        }
        textures.clear();
    }
}
