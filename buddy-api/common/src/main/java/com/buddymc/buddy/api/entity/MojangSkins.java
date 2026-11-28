package com.buddymc.buddy.api.entity;


/**
 * 皮肤数据的形状与命名规则——Mojang 签名的 textures 与合法的正版玩家名。
 *
 * <p>签名由挑皮肤的人的客户端做({@code SkinSigning}:MineSkin 代签,或向 Mojang 借正版玩家的),服务端用 Mojang 的服务公钥验过
 * ({@code SkinDresser})才挂到身体上。Mojang 的签名自验证,伪造不了。
 */
public final class MojangSkins {

    /** Mojang 签名的 textures 属性对。{@code signature} 可为空串(理论上不该发生)。 */
    public record Skin(String value, String signature) {}

    private MojangSkins() {}

    /** 合法的身体名:1~16 位 Unicode 字母/数字/下划线。中文名没有 Mojang 皮肤，会回退到默认皮肤。 */
    public static boolean validName(String s) {
        return s != null && s.matches("[\\p{L}\\p{N}_]{1,16}");
    }

}
