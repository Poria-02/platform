package cn.poria.common.excel.processor;

import java.lang.reflect.Method;

/**
 * 约定根据导出方法、实参和名称配置计算文件名的接口。
 *
 * @date 2020/3/29
 */
public interface NameProcessor {

    /**
     * 解析导出文件名。
     *
     * @param args 导出方法的实际参数
     * @param method 当前导出方法
     * @param key 配置的文件名或表达式
     * @return 不含扩展名的文件名，结果为空时由导出处理器生成默认名称
     */
    String doDetermineName(Object[] args, Method method, String key);
}
