package com.buddymc.buddy.api.client.screen.settings;

import com.buddymc.buddy.api.client.ui.IDrawSurface;
import com.buddymc.buddy.api.client.ui.BuddyStyle;
import com.buddymc.buddy.api.client.ui.BuddyTheme;
import com.buddymc.buddy.api.client.ui.widget.Button;
import com.buddymc.buddy.api.client.ui.widget.Label;
import com.buddymc.buddy.api.client.ui.widget.TextField;
import com.buddymc.buddy.api.client.ui.widget.UiRoot;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/**
 * MCP 服务器的编辑表单——BuddyUI 版的瓤:名称 + 类型自标注按钮
 * (http ↔ stdio,切换即换 URL/命令与请求头/环境变量两行的标签与占位符,
 * 已输入的值全保)+ 目标 + 附加项。名称/目标留空是内联校验错误;
 * spec 组装(命令切分/键值对解析)留在宿主。
 */
import com.buddymc.buddy.api.data.ModLanguageData;

public final class McpFormPanel {

    /** 表单草稿。 */
    public static final class Draft {
        public boolean stdio;
        public String name = "";
        public String target = "";
        public String extra = "";
        /** 这台服务器用钥匙串里哪个服务的 key(作为 Bearer 带上);空 = 不带。 */
        public String service = "";
    }

    private final UiRoot ui = new UiRoot();
    private final Consumer<Draft> onSave;
    private final Runnable onCancel;

    private Draft draft = new Draft();
    private TextField nameField, targetField;
    private int formX, formY, formW, formH;

    public McpFormPanel(Consumer<Draft> onSave, Runnable onCancel) {
        this.onSave = onSave;
        this.onCancel = onCancel;
        Minecraft mc = Minecraft.getInstance();
        ui.setClipboard(() -> mc.keyboardHandler.getClipboard(),
                s -> mc.keyboardHandler.setClipboard(s));
        // 文本编辑交给真 EditBox(只收事件、不自绘),画面仍归 BuddyUI。
        // 这是输入法辅助模组能认出这些框的前提——见 McTextInput。
        ui.setInputFactory(com.buddymc.buddy.api.client.ui.mc.McTextInput.factory());
    }

    /** 载入待编辑的草稿(新建=空草稿;编辑=从 spec 拷来)。宿主随后 build。 */
    public void open(Draft d) {
        this.draft = d;
    }

    public void build(int x, int y, int w, int h) {
        this.formX = x;
        this.formY = y;
        this.formW = w;
        this.formH = h;
        ui.clear();

        int ry = y;
        Label nameLabel = labelWidget(x, ry, "buddy.mcp.form_name");
        ry += BuddyStyle.LABEL_PITCH;
        nameField = ui.add(new TextField(draft.name, v -> draft.name = v).placeholder("kfc").withLabel(nameLabel));
        nameField.setBounds(x, ry, w, BuddyStyle.CONTROL_H);
        ry += BuddyStyle.ROW_PITCH;

        // 类型行:自标注按钮循环 http ↔ stdio(草稿字段全保,行标签/占位符随切换)。
        Button typeBtn = ui.add(new Button(
                t(draft.stdio ? "buddy.mcp.type_stdio" : "buddy.mcp.type_http"),
                Button.Style.NORMAL, this::onTypeToggle));
        typeBtn.setBounds(x, ry, w, BuddyStyle.CONTROL_H);
        ry += BuddyStyle.CONTROL_H + 5;   // 钮的底边下面留一道缝,下一行的标签才不压在钮上

        ry = label(x, ry, draft.stdio ? "buddy.mcp.form_command" : "buddy.mcp.form_url");
        targetField = ui.add(new TextField(draft.target, v -> draft.target = v)
                .placeholder(draft.stdio ? "cmd /c npx -y <server>" : "https://mcp.mcd.cn"));
        targetField.setBounds(x, ry, w, BuddyStyle.CONTROL_H);
        ry += BuddyStyle.ROW_PITCH;

        // 第四行:HTTP → 请求头 "Name: Value";stdio → 环境变量 "KEY=value"(';' 分隔)。
        ry = label(x, ry, draft.stdio ? "buddy.mcp.form_env" : "buddy.mcp.form_header");
        TextField extraField = ui.add(new TextField(draft.extra, v -> draft.extra = v)
                .placeholder(draft.stdio ? "KEY=value; KEY2=value2" : "Authorization: Bearer <token>"));
        extraField.setBounds(x, ry, w, BuddyStyle.CONTROL_H);
        ry += BuddyStyle.ROW_PITCH;

        // 第五行:要带 key 的服务器写它用钥匙串里哪个服务的 key(key 本身在 设置 → 模型配置 的钥匙串里存,不写在这里)
        ry = label(x, ry, "buddy.mcp.form_service");
        TextField serviceField = ui.add(new TextField(draft.service, v -> draft.service = v)
                .placeholder("kfc"));
        serviceField.setBounds(x, ry, w, BuddyStyle.CONTROL_H);

        DialogButtons.cancelSave(ui, x, y, w, h, onCancel, this::save);
    }

    // ---- 宿主转发面 ----

    public void render(IDrawSurface s, BuddyTheme.Colors c, int mouseX, int mouseY, long nowMs) {
        ui.render(s, c, mouseX, mouseY, nowMs);
    }

    public boolean mouseClicked(double mx, double my, int button) {
        return ui.mouseClicked(mx, my, button);
    }

    public boolean keyPressed(int keyCode, int modifiers) {
        return ui.keyPressed(keyCode, modifiers);
    }

    public boolean charTyped(char ch) {
        return ui.charTyped(ch);
    }

    // ---- 内部 ----

    private int label(int lx, int ly, String key) {
        labelWidget(lx, ly, key);
        return ly + BuddyStyle.LABEL_PITCH;
    }

    /** 标签控件本体:会报错的字段用 withLabel 认领它(出错时自动让位)。 */
    private Label labelWidget(int lx, int ly, String key) {
        Label l = ui.add(new Label(t(key), Label.Role.SECONDARY));
        l.setBounds(lx, ly, 200, 9);
        return l;
    }

    private void onTypeToggle() {
        draft.stdio = !draft.stdio;
        build(formX, formY, formW, formH);   // 行标签/占位符随类型换,草稿值全保
    }

    private void save() {
        boolean ok = true;
        if (draft.name == null || draft.name.isBlank()) {
            nameField.setError(t(ModLanguageData.Keys.GUI_INLINE_REQUIRED));   // 校验错误内联在错误发生处
            ok = false;
        }
        if (draft.target == null || draft.target.isBlank()) {
            targetField.setError(t(ModLanguageData.Keys.GUI_INLINE_REQUIRED));
            ok = false;
        }
        if (ok) onSave.accept(draft);
    }

    private static String t(String key) {
        return Component.translatable(key).getString();
    }
}
