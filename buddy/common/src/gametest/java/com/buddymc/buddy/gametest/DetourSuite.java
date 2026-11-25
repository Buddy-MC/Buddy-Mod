package com.buddymc.buddy.gametest;

import java.util.List;

/** 绕路的代价,从入口量:只用 {@code -Pgametest=buddy_detour} 手动选跑,不在日常批里。读数与用法见 {@link DetourGameTests}。 */
public final class DetourSuite extends CompanionGameTestSuite {

    @Override
    public List<Class<?>> classes() {
        return List.of(DetourGameTests.class);
    }
}
