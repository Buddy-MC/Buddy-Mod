package com.buddymc.buddy.gametest;

import com.buddymc.buddy.api.gametest.GameTestSuites;
import java.util.List;

/**
 * Buddy 的 GameTest 套件:命名空间就是模组 id {@code buddy}。日常批({@code buddy})收时限不超过 {@link GameTestSuites#FAST_TICKS} 的,
 * 慢批({@link Slow},{@code buddy_slow})收超过的;同一份用例类,用例名与结构模板都不因分批而变。测试服的表与等待见
 * {@link CompanionGameTestSuite}。
 */
public class BuddyGameTestSuite extends CompanionGameTestSuite {

    /** 慢批:{@code -Pgametest=buddy_slow}。 */
    public static final class Slow extends BuddyGameTestSuite {
        @Override
        public Pace pace() {
            return Pace.SLOW;
        }
    }

    @Override
    public Pace pace() {
        return Pace.FAST;
    }

    @Override
    public List<Class<?>> classes() {
        return List.of(
                BodyReportGameTests.class,
                BrainGameTests.class,
                BuildGameTests.class,
                CellRouteGameTests.class,
                ClientlessGameTests.class,
                CollectGameTests.class,
                CombatGameTests.class,
                CommandGameTests.class,
                DigGameTests.class,
                ElytraGameTests.class,
                FishGameTests.class,
                FlyGameTests.class,
                FloatGameTests.class,
                GearGameTests.class,
                HearingGameTests.class,
                IdleGameTests.class,
                InteractGameTests.class,
                ItemComponentsGameTests.class,
                InventoryGameTests.class,
                LibraryCommandGameTests.class,
                LocateGameTests.class,
                ModeGameTests.class,
                MovementGameTests.class,
                PerceptionGameTests.class,
                PermissionGameTests.class,
                PermissionPanelGameTests.class,
                PluginGameTests.class,
                RespawnGameTests.class,
                WalkGameTests.class,
                ScriptGameTests.class,
                ShapeGameTests.class,
                GeneratorGameTests.class,
                SleepGameTests.class,
                StationGameTests.class,
                SurvivalGameTests.class,
                SwimGameTests.class,
                TaskControlGameTests.class
        );
    }
}
