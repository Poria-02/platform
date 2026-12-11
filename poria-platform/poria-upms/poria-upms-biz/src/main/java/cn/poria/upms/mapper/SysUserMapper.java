package cn.poria.upms.mapper;

import cn.poria.common.data.datascope.DataScope;
import cn.poria.upms.api.dto.UserDTO;
import cn.poria.upms.api.entity.SysUser;
import cn.poria.upms.api.vo.response.user.UserVO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface SysUserMapper extends BaseMapper<SysUser> {
   boolean hasAdminPermission(@Param("userId") String userId, @Param("permission") String permission);

   UserVO getUserVoByUsername(String username);

   IPage<UserVO> getUserVosPage(Page page, @Param("query") UserDTO userDTO, DataScope dataScope);

   UserVO getUserVoById(Integer id);
}
