package cn.poria.common.log.service;

/**
 * 约定操作日志的提交方式和调用来源标识。
 *
 * @author zhangchunlei
 * @date 2023年02月27日 2:46 PM
 */
public interface RemotePoriaLogService {

    void saveLog(SysLog sysLog, String fromIn);
}
