package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Rectangle;
import java.util.ArrayList;
import ru.gigabyteartur.weights_of_war.buildings.BattleBuildingCommon;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.buildings.BuildingTower;
import ru.gigabyteartur.weights_of_war.commands.CommandUnit;
import ru.gigabyteartur.weights_of_war.Sensors.SensorCommon;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;
import ru.gigabyteartur.weights_of_war.units.UnitArcher;
import ru.gigabyteartur.weights_of_war.units.UnitPriest;
import ru.gigabyteartur.weights_of_war.units.UnitScout;
import ru.gigabyteartur.weights_of_war.units.UnitShieldman;
import ru.gigabyteartur.weights_of_war.units.UnitSwordman;

// Командная панель слева: занимает область экрана, свободную от мира
// (область просмотра мира смещена вправо на COMMAND_PANEL_WIDTH, см. RtsCameraController).
public class CommandPanel
{
    public final static float BUTTONS_BLOCK_HEIGHT = 160f;                  // Высота блока кнопок Exit и «Отладка» под мини-картой, px.

    // Кирпичный тайл 512 px рисуется мельче своего пиксельного размера (как трава
    // в мире): кирпич 128x64 px текстуры становится 64x32 px на экране.
    private final static float BRICK_TILE = 256f;

    // Кладка светлая, поэтому текст панели рисуется тёмным — белый шрифт не читался бы.
    private final static Color TEXT_COLOR = new Color(0.20f, 0.18f, 0.16f, 1f);

    private final MiniMap miniMap = new MiniMap();                          // Мини-карта в верхней части панели.
    private final Color prevFontColor = new Color();                        // Цвет шрифта до перекраски под текст панели.
    private Texture brickTexture;                                           // Бесшовная белая кладка (assets/bricks.png), грузится при первой отрисовке.

    // Y-координата верха области под мини-картой: кнопки и информация о выбранном
    // объекте выводятся ниже этой границы, чтобы не залезать на мини-карту.
    public static float GetBelowMinimapTop()
    {
        return MiniMap.GetBelowTop();
    }

    // Отрисовывает фон командной панели: бесшовная белая кирпичная кладка замощает
    // её область экрана (мир там не рисуется). Крайние плитки обрезаются исходным
    // прямоугольником текстуры, а не квадом: узор продолжается через границу плитки,
    // поэтому швов нет ни на стыках тайлов, ни на краях панели.
    public void Show(SpriteBatch batch)
    {
        if (brickTexture == null)
        {
            brickTexture = TextureCache.GetTexture("bricks.png", true);
        }

        float height = Gdx.graphics.getHeight();
        int texWidth = brickTexture.getWidth();
        int texHeight = brickTexture.getHeight();

        batch.setColor(Color.WHITE);
        for (float y = 0; y < height; y += BRICK_TILE)
        {
            float tileHeight = Math.min(BRICK_TILE, height - y);
            int srcHeight = Math.round(tileHeight / BRICK_TILE * texHeight);
            for (float x = 0; x < GameWorld.COMMAND_PANEL_WIDTH; x += BRICK_TILE)
            {
                float tileWidth = Math.min(BRICK_TILE, GameWorld.COMMAND_PANEL_WIDTH - x);
                int srcWidth = Math.round(tileWidth / BRICK_TILE * texWidth);
                batch.draw(brickTexture, x, y, tileWidth, tileHeight,
                        0, texHeight - srcHeight, srcWidth, srcHeight, false, false);
            }
        }
    }

    // Мини-карта командной панели (отриска и обработка кликов).
    public MiniMap GetMiniMap()
    {
        return miniMap;
    }

    // Мини-карта в верхней части панели: юниты — одна точка, строения — четыре точки, цвет по фракции.
    public void ShowMinimap(ShapeRenderer shapeRenderer, GameWorld world, Rectangle visibleWorld)
    {
        miniMap.Show(shapeRenderer, world, visibleWorld);
    }

    // Отображает на панели информацию о выделенном объекте.
    public void ShowUnitInfo(SpriteBatch batch, BitmapFont font, BattleObject selected, GameWorld world)
    {
        if (selected == null)
        {
            return;
        }

        // Уменьшаем масштаб шрифта, чтобы текст помещался в панель.
        float prevScaleX = font.getData().scaleX;
        float prevScaleY = font.getData().scaleY;
        font.getData().setScale(0.6f);
        prevFontColor.set(font.getColor());
        font.setColor(TEXT_COLOR);

        float x = 15f;
        float lineHeight = 22f;
        // Выводим информацию под мини-картой, ниже блока кнопок Exit и «Отладка»,
        // чтобы текст не залезал на мини-карту.
        float y = GetBelowMinimapTop() - BUTTONS_BLOCK_HEIGHT;

        if (selected instanceof BuildingCore)
        {
            ShowCoreInfo(batch, font, (BuildingCore) selected, world, x, y, lineHeight);
        }
        else if (selected instanceof BuildingTower)
        {
            ShowTowerInfo(batch, font, (BuildingTower) selected, x, y, lineHeight);
        }
        else if (selected instanceof BattleUnitCommon)
        {
            ShowUnitStats(batch, font, (BattleUnitCommon) selected, world, x, y, lineHeight);
        }

        font.getData().setScale(prevScaleX, prevScaleY);
        font.setColor(prevFontColor);
    }

    // Информация о выделенном юните: класс, фракция, команда, здоровье,
    // фитнесс, действие, окружение и значения сенсоров.
    private void ShowUnitStats(SpriteBatch batch, BitmapFont font, BattleUnitCommon unit, GameWorld world, float x, float y, float lineHeight)
    {
        font.draw(batch, "Класс: " + unit.GetClassName(), x, y);
        font.draw(batch, FractionLine(unit), x, y - lineHeight);
        font.draw(batch, TeamLine(unit), x, y - lineHeight * 2);
        font.draw(batch, "Здоровье: " + unit.getHealth() + " / " + unit.getMaxHealth(), x, y - lineHeight * 3);
        font.draw(batch, "Фитнесс: " + unit.getFit(), x, y - lineHeight * 4);
        font.draw(batch, "Действие: " + ActionName(unit), x, y - lineHeight * 5);
        font.draw(batch, "Застревание: " + Math.round(unit.getStuck()), x, y - lineHeight * 6);
        font.draw(batch, "Союзников рядом: " + world.CountAllies(unit, unit.getSightRange()), x, y - lineHeight * 7);
        font.draw(batch, "Врагов рядом: " + world.CountEnemies(unit, unit.getSightRange()), x, y - lineHeight * 8);

        // Цель юнита (если задана).
        BattleObject target = unit.getTargetObject();
        if (target != null)
        {
            font.draw(batch, "Цель: " + TargetName(target), x, y - lineHeight * 9);
        }

        // Значения сенсоров юнита.
        font.draw(batch, "Сенсоры:", x, y - lineHeight * 10);
        ArrayList<SensorCommon> sensors = unit.CreateSensors();
        for (int i = 0; i < sensors.size(); i++)
        {
            SensorCommon sensor = sensors.get(i);
            int value = sensor.CheckSensor(unit, world);
            font.draw(batch, sensor.GetName() + ": " + value, x, y - lineHeight * (11 + i));
        }
    }

    // Информация о выделенном ядре: класс, фракция, команда, здоровье, лучший фитнесс
    // живых юнитов и фитнесс сохранённых нейросетей.
    private void ShowCoreInfo(SpriteBatch batch, BitmapFont font, BuildingCore core, GameWorld world, float x, float y, float lineHeight)
    {
        font.draw(batch, "Класс: " + core.GetClassName(), x, y);
        font.draw(batch, FractionLine(core), x, y - lineHeight);
        font.draw(batch, TeamLine(core), x, y - lineHeight * 2);
        font.draw(batch, "Здоровье: " + core.getHealth() + " / " + core.getMaxHealth(), x, y - lineHeight * 3);
        font.draw(batch, "Лучший фитнесс:", x, y - lineHeight * 5);
        font.draw(batch, "Мечник: " + BestFit(world, UnitSwordman.class, core.getFraction()), x, y - lineHeight * 6);
        font.draw(batch, "Лучник: " + BestFit(world, UnitArcher.class, core.getFraction()), x, y - lineHeight * 7);
        font.draw(batch, "Щитовик: " + BestFit(world, UnitShieldman.class, core.getFraction()), x, y - lineHeight * 8);
        font.draw(batch, "Жрец: " + BestFit(world, UnitPriest.class, core.getFraction()), x, y - lineHeight * 9);
        font.draw(batch, "Разведчик: " + BestFit(world, UnitScout.class, core.getFraction()), x, y - lineHeight * 10);
        font.draw(batch, "Фитнесс ядра:", x, y - lineHeight * 12);
        font.draw(batch, "Мечник: " + core.getNetSwordmanFit(), x, y - lineHeight * 13);
        font.draw(batch, "Лучник: " + core.getNetArcherFit(), x, y - lineHeight * 14);
        font.draw(batch, "Щитовик: " + core.getNetShieldmanFit(), x, y - lineHeight * 15);
        font.draw(batch, "Жрец: " + core.getNetPriestFit(), x, y - lineHeight * 16);
        font.draw(batch, "Разведчик: " + core.getNetScoutFit(), x, y - lineHeight * 17);
    }

    // Информация о выделенной сторожевой башне: класс, фракция, команда, здоровье.
    private void ShowTowerInfo(SpriteBatch batch, BitmapFont font, BuildingTower tower, float x, float y, float lineHeight)
    {
        font.draw(batch, "Класс: " + tower.GetClassName(), x, y);
        font.draw(batch, FractionLine(tower), x, y - lineHeight);
        font.draw(batch, TeamLine(tower), x, y - lineHeight * 2);
        font.draw(batch, "Здоровье: " + tower.getHealth() + " / " + tower.getMaxHealth(), x, y - lineHeight * 3);
    }

    // Лучший фитнесс заданного класса юнитов указанной фракции (по живым юнитам).
    private int BestFit(GameWorld world, Class<? extends BattleUnitCommon> unitClass, Fraction fraction)
    {
        ArrayList<? extends BattleUnitCommon> top = world.GetTopAliveUnits(unitClass, 1, fraction);
        if (!top.isEmpty())
        {
            return top.get(0).getFit();
        }
        return 0;
    }

    // Что панель пишет фракции без команды: такая фракция играет сама за себя
    // (Team.SameTeam), и молчать об этом нельзя — по пустому месту не отличить
    // «команды нет» от «панель её не показывает».
    private final static String NO_TEAM = "нет";

    // Строка «Команда» для панели: имя команды (Team) фракции объекта, отдельной
    // строкой под строкой «Фракция». Имя берётся у самой фракции
    // (Fraction.getTeamName) — команда остаётся единственным владельцем отношения
    // «свой-чужой», панель его только показывает.
    // Возвращается ровно тот текст, который панель рисует, поэтому его можно
    // проверить тестом без запуска отрисовки.
    public static String TeamLine(BattleObject object)
    {
        Fraction fraction = object.getFraction();
        if (fraction == null)
        {
            return "Команда: " + NO_TEAM;
        }
        String teamName = fraction.getTeamName();
        return "Команда: " + ((teamName == null) ? NO_TEAM : teamName);
    }

    // Строка «Фракция» для панели: имя фракции объекта (команда — см. TeamLine).
    // Возвращается ровно тот текст, который панель рисует.
    public static String FractionLine(BattleObject object)
    {
        return "Фракция: " + FractionName(object);
    }

    // Имя фракции объекта или «Нет», если фракция отсутствует (строка цели тоже).
    public static String FractionName(BattleObject object)
    {
        if (object.getFraction() != null)
        {
            return object.getFraction().getName();
        }
        return "Нет";
    }

    // Возвращает название выполняемого действия юнита или «—», если команд нет.
    private String ActionName(BattleUnitCommon unit)
    {
        CommandUnit command = unit.GetCurrentCommand();
        if (command != null)
        {
            return command.GetName();
        }
        return "—";
    }

    // Возвращает краткое описание цели: класс, фракция и здоровье.
    private String TargetName(BattleObject target)
    {
        String className;
        if (target instanceof BattleUnitCommon)
        {
            className = ((BattleUnitCommon) target).GetClassName();
        }
        else if (target instanceof BattleBuildingCommon)
        {
            className = ((BattleBuildingCommon) target).GetClassName();
        }
        else
        {
            className = target.getClass().getSimpleName();
        }
        return className + " (" + FractionName(target) + ", " + target.getHealth() + "/" + target.getMaxHealth() + " HP)";
    }
}
