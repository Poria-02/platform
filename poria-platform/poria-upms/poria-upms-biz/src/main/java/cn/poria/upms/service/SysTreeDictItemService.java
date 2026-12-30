package cn.poria.upms.service;

import cn.poria.upms.api.entity.SysTreeDictItem;
import cn.poria.upms.api.vo.request.dict.ExportDictModel;
import com.baomidou.mybatisplus.extension.service.IService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

public interface SysTreeDictItemService extends IService<SysTreeDictItem> {

    /** 删除指定节点及同一字典下的所有后代，节点不存在时返回 {@code false}。 */
    boolean removeTreeItemsById(String itemId);

    /** 按编码和值查找直接上级，未找到当前项或上级时抛出业务异常。 */
    SysTreeDictItem getParentDictItem(String dictCode, String value);

    /** 按字典编码和值查询单个匹配项。 */
    SysTreeDictItem getPeerDictItem(String dictCode, String value);

    /** 按编码导出分级字典及条目，未指定编码时导出全部有效字典。 */
    void exportDict(ExportDictModel exportDictModel, HttpServletResponse response) throws IOException;

    /** 校验层级后按编码替换字典项，按新生成的 ID 重建父子关系。 */
    void importDict(MultipartFile file) throws IOException;
}
