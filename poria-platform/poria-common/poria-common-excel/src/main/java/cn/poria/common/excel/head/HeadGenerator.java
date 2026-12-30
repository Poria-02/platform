package cn.poria.common.excel.head;

/**
 * 根据导出行的类型生成动态表头及需排除的字段。
 *
 * @author Hccake 2020/10/27
 * @version 1.0
 */
public interface HeadGenerator {

    /** 根据当前工作表的行类型返回 {@link HeadMeta}，包含各列标题层级和排除字段。 */
    HeadMeta head(Class<?> clazz);
}
