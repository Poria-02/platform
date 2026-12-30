package cn.poria.common.excel.kit;

import java.io.Serial;

/**
 * 报告 Excel 处理中的运行时错误，例如无效的导出数据类型或工作表配置。
 *
 * @date 2020/3/31
 */
public class ExcelException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public ExcelException(String message) {
        super(message);
    }
}
