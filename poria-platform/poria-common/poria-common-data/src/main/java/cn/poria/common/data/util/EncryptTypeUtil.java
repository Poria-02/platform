package cn.poria.common.data.util;

import cn.hutool.crypto.SecureUtil;
import cn.hutool.json.JSONUtil;

/**
 * 提供数据库字段值的 AES 加密和解密方法，供类型处理器与字段转换复用。
 */
public class EncryptTypeUtil {

    private static final byte[] KEY = "3e2f4e970DF3a3eA6e6W1b6248E64b08".getBytes();

    public static String setResultEncrypt( Object columnIndex)  {
        return   SecureUtil.aes(KEY).encryptHex(JSONUtil.toJsonStr(columnIndex));
    }

    public static String getResultDecrypt( String columnIndex)  {
        return SecureUtil.aes(KEY).decryptStr(columnIndex);
    }

}
