package cn.poria.common.data.handler;

import cn.poria.common.security.service.PlatUser;
import cn.poria.common.security.util.SecurityUtils;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import java.util.Date;

/**
 * 在 MyBatis 写入和更新记录时填充操作者、时间和来源等公共字段。
 */
@Slf4j
@Component
public class PlatMetaObjectHandler implements MetaObjectHandler {

    //插入操作，注入租户，创建人，创建部门，创建时间
    @Override
    public void insertFill(MetaObject metaObject) {
        strictInsertFill(metaObject, "createBy", String.class, getCreateBy());
        strictInsertFill(metaObject, "createTime", Date.class, new Date());
        strictInsertFill(metaObject, "isDelete", Integer.class, 0);
        strictInsertFill(metaObject, "source", String.class, SourceContextHolder.getSource());
    }

    //插入操作，注入修改人，修改时间
    @Override
    public void updateFill(MetaObject metaObject) {
        //将需要填充的字段置空
        if (metaObject.hasSetter("updateTime")) {
            metaObject.setValue("updateTime", null);
        }
        if (metaObject.hasSetter("updateBy")) {
            metaObject.setValue("updateBy", null);
        }

        strictUpdateFill(metaObject, "updateBy", String.class, getCreateBy());
        strictUpdateFill(metaObject, "updateTime", Date.class, new Date());
    }

    private String getCreateBy() {
        try {
            PlatUser user = SecurityUtils.getUser();
            return user == null ? "" : user.getId();
        } catch (RuntimeException ex) {
            log.error("获取当前登录用户失败");
            return "";
        }
    }
}
