package cn.poria.common.excel.head;

import lombok.Data;

import java.util.List;
import java.util.Set;

/**
 * 保存动态表头的各列标题层级和导出时应忽略的字段。
 *
 * @author Yakir
 * @date 2021/4/26 10:58
 */
@Data
public class HeadMeta {

    /** 每个内层列表对应一列，按层级依次存放标题。 */
    private List<List<String>> head;

    /** 生成表头时需要忽略的字段名。 */
    private Set<String> ignoreHeadFields;
}
