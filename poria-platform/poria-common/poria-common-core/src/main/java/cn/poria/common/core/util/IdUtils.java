package cn.poria.common.core.util;

import cn.hutool.core.lang.Snowflake;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.system.SystemUtil;

import java.net.Inet4Address;

/**
 * 以主机 IP 和主机名确定节点编号，同一实例复用同一个雪花 ID 生成器。
 *
 * @author zhangchunlei
 * @date 2022年12月06日 5:16 下午
 */
public class IdUtils {

    private static final Snowflake SNOWFLAKE = IdUtil.getSnowflake(getWorkId(), getDataCenterId());

    public static String getSnowflakeId() {
        return SNOWFLAKE.nextIdStr();
    }

    private static long getWorkId() {
        try {
            return Inet4Address.getLocalHost().getHostAddress().codePoints().sum() % 32;
        } catch (Exception e) {
            return RandomUtil.randomLong(0, 31);
        }
    }

    private static long getDataCenterId() {
        try {
            return SystemUtil.getHostInfo().getName().codePoints().sum() % 32;
        } catch (Exception e) {
            return RandomUtil.randomLong(0, 31);
        }
    }
}
