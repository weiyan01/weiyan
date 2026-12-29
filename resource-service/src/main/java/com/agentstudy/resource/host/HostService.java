package com.agentstudy.resource.host;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** 实现主机资源业务规则，并在读写操作中协调仓储和事务。 */
@Service
@Transactional
public class HostService {

    private final HostRepository hostRepository;

    public HostService(HostRepository hostRepository) {
        this.hostRepository = hostRepository;
    }

    /** 查询主机列表并将实体转换为 API 响应。 */
    @Transactional(readOnly = true)
    public List<HostResponse> findAll() {
        return hostRepository.findAll().stream().map(HostResponse::from).toList();
    }

    /** 查询单台主机；不存在时返回 HTTP 404。 */
    @Transactional(readOnly = true)
    public HostResponse findById(UUID id) {
        return HostResponse.from(findHost(id));
    }

    /** 拒绝重复主机名后保存新主机。 */
    public HostResponse create(HostRequest request) {
        if (hostRepository.existsByHostname(request.hostname())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A host with this hostname already exists");
        }
        Host host = new Host(
                request.hostname(),
                request.ipAddress(),
                request.operatingSystem(),
                request.status(),
                request.hostGroup(),
                request.tags());
        return HostResponse.from(hostRepository.save(host));
    }

    /** 更新前排除其他主机的重名，并保存修改后的信息。 */
    public HostResponse update(UUID id, HostRequest request) {
        Host host = findHost(id);
        if (hostRepository.existsByHostnameAndIdNot(request.hostname(), id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A host with this hostname already exists");
        }
        host.update(
                request.hostname(),
                request.ipAddress(),
                request.operatingSystem(),
                request.status(),
                request.hostGroup(),
                request.tags());
        return HostResponse.from(hostRepository.save(host));
    }

    /** 删除已存在的主机；缺失 ID 会由查找逻辑转换为 HTTP 404。 */
    public void delete(UUID id) {
        hostRepository.delete(findHost(id));
    }

    /** 统一处理按 ID 查找及未找到时的 HTTP 错误映射。 */
    private Host findHost(UUID id) {
        return hostRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Host not found"));
    }
}