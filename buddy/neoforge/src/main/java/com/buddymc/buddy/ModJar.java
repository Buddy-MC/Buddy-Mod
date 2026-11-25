package com.buddymc.buddy;

import net.neoforged.fml.ModList;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 本模组 jar 里的一条路径对应的 {@link Path},给 Buddy API 同步(内置内容那种"整个目录"的东西)。
 *
 * <p>jar 内路径怎么映射成 Path 只有加载器知道(开发运行是磁盘目录,成品是挂在 union
 * 文件系统上的 jar),所以走 FML 的 mod-file 口 {@code IModFile.findResource},不经类加载器。
 * Buddy 自己的 {@code buddy} 目录和内嵌联动的 {@code plugins/<模块>/buddy} 目录都从这里取,
 * 只此一个出处。
 */
public final class ModJar {

    private ModJar() {}

    /**
     * @param inJar jar 内路径,如 {@code buddy} 或 {@code plugins/ysm/buddy}
     * @return 对应的 Path;jar 里没有这条路径就 null——{@code findResource} 对不存在的路径
     *         也给一个 Path,存在与否在这里判
     */
    public static Path find(String inJar) {
        Path path = ModList.get().getModFileById(Constants.MOD_ID).getFile().findResource(inJar);
        return Files.exists(path) ? path : null;
    }
}
