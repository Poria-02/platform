package cn.poria.common.data.handler;

import cn.poria.common.data.util.EncryptTypeUtil;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.TypeHandler;

import java.io.IOException;
import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * 对映射字段在写入数据库时加密，在读取时解密。
 * 实体类添加@TableName(value = "表名",autoResultMap = true)
 * 加密字段上添加 @TableField(typeHandler = EncryptTypeHandler.class)
 * 使用自定义 SQL 查询时，在结果映射中为相应字段显式配置此类型处理器。
 * {@code <result column="idCard" property="idCard" jdbcType="INTEGER" typeHandler="cn.poria.common.data.handler.EncryptTypeHandler"/>}
 */
public class EncryptTypeHandler implements TypeHandler {

    @Override
    public void setParameter(PreparedStatement ps, int i, Object parameter, JdbcType jdbcType) throws SQLException {
        ps.setString(i, EncryptTypeUtil.setResultEncrypt(parameter));
    }

    @Override
    public String getResult(ResultSet rs, String columnName) throws SQLException {
        String encryptedValue = rs.getString(columnName);
        return  EncryptTypeUtil.getResultDecrypt(encryptedValue);

    }


    @Override
    public String getResult(ResultSet rs, int columnIndex) throws SQLException {
        String encryptedValue = rs.getString(columnIndex);
        return EncryptTypeUtil.getResultDecrypt(encryptedValue);
    }

    @Override
    public String getResult(CallableStatement cs, int columnIndex) throws SQLException {
        String encryptedValue = cs.getString(columnIndex);
        return EncryptTypeUtil.getResultDecrypt(encryptedValue);
    }


}