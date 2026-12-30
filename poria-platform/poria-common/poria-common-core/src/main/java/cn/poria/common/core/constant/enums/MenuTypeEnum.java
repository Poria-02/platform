package cn.poria.common.core.constant.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 定义左侧菜单、顶部菜单和按钮的类型编码。
 */
@Getter
@AllArgsConstructor
public enum MenuTypeEnum {

    /**
     * 左侧菜单
     */
    LEFT_MENU("0", "left", "左侧菜单"),

    /**
     * 顶部菜单
     */
    TOP_MENU("2", "top", "顶部菜单"),

    /**
     * 按钮
     */
    BUTTON("1", "button", "按钮");

    /**
     * 类型
     */
    private final String type;

    /**
     * 描述
     */
    private final String description;

    private final String label;
}
