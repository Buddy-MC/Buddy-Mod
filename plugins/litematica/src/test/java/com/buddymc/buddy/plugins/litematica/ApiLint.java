package com.buddymc.buddy.plugins.litematica;

import com.buddymc.buddy.api.BuddyPlugins;
import com.buddymc.buddy.ApiLintReport;
import com.buddymc.buddy.BuddyApiFixture;
import com.buddymc.buddy.api.sdk.ApiTester;

import java.io.IOException;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;

/**
 * Litematica 联动的 lint 报告,不是守卫:{@code litematica} 名字空间下的函数的写法,与随它发的技能文档里写着的调用,对着 Buddy 的组与本组读一遍。
 * 本组经 {@link BuddyPlugins} 那扇门、用联动自己登记它的那一段装上。报告写进 {@code build/reports/api-lint.txt},不让构建失败。
 */
public class ApiLint {

    public static void main(String[] args) throws IOException, URISyntaxException {
        BuddyApiFixture.install();
        BuddyPlugins.register(LitematicaApi.NAMESPACE, LitematicaApi::install);
        List<ApiTester.Lint> lint = new ArrayList<>(ApiTester.lint().stream()
                .filter(l -> l.where().startsWith("litematica.")).toList());
        lint.addAll(ApiTester.lint(ApiLintReport.documents("plugins/litematica/buddy/skills")));
        ApiLintReport.write(lint);
    }
}
