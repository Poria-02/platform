package cn.poria.upms.api.feign;

import cn.poria.common.core.constant.SecurityConstants;
import cn.poria.common.core.constant.ServiceNameConstants;
import cn.poria.common.core.util.R;
import cn.poria.upms.api.entity.SysDept;
import jakarta.validation.Valid;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

import java.util.List;

@FeignClient(name = "remoteDeptService", url = ServiceNameConstants.UPMS_SERVICE)
public interface RemoteDeptService {

    @PostMapping("/dept")
    R<SysDept> save(@RequestBody @Valid SysDept sysDept);

    @PostMapping("/dept/inner/save")
    R<SysDept> saveInner(@RequestBody @Valid SysDept sysDept, @RequestHeader(SecurityConstants.FROM) String from);

    @PutMapping("/dept")
    R<Boolean> update(@RequestBody @Valid SysDept sysDept);

    @PutMapping("/dept/inner/update")
    R<Boolean> updateInner(@RequestBody @Valid SysDept sysDept,
            @RequestHeader(SecurityConstants.FROM) String from);

    @GetMapping("/dept/detail/{id}")
    R<SysDept> getById(@PathVariable("id") Long id);

    @GetMapping("/dept/inner/descendants/{deptId}")
    R<List<Long>> getDeptIdsWithChildrenInner(@PathVariable("deptId") Long deptId,
            @RequestHeader(SecurityConstants.FROM) String from);

    @DeleteMapping("/dept/{id}")
    R<Boolean> removeById(@PathVariable("id") Long id);

    @DeleteMapping("/dept/inner/{id}")
    R<Boolean> removeByIdInner(@PathVariable("id") Long id, @RequestHeader(SecurityConstants.FROM) String from);
}
