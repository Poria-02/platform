package cn.poria.upms.service;

import cn.poria.upms.api.entity.SysDict;
import cn.poria.upms.api.vo.request.dict.ExportDictModel;
import com.baomidou.mybatisplus.extension.service.IService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

public interface SysDictService extends IService<SysDict> {

    /** 删除字典及其所有字典项，系统内置字典禁止删除。 */
    boolean removeDict(String id);

    /** 仅允许修改非系统内置的字典。 */
    boolean updateDict(SysDict sysDict);

    /** 按字典类型导出字典和字典项，未指定类型时导出全部有效字典。 */
    void exportDict(ExportDictModel exportDictModel, HttpServletResponse response) throws IOException;

    /** 整批校验通过后按类型更新或新增字典，已有字典的条目由文件内容整体替换。 */
    void importDict(MultipartFile file) throws IOException;
}
