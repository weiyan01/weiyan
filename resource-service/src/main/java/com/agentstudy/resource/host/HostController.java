package com.agentstudy.resource.host;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 暴露主机资源的创建、查询、更新和删除 HTTP 接口。 */
@RestController
@RequestMapping("/hosts")
public class HostController {

    private final HostService hostService;

    public HostController(HostService hostService) {
        this.hostService = hostService;
    }

    /** 返回所有已登记主机。 */
    @GetMapping
    public List<HostResponse> findAll() {
        return hostService.findAll();
    }

    /** 按 UUID 查询单台主机。 */
    @GetMapping("/{id}")
    public HostResponse findById(@PathVariable UUID id) {
        return hostService.findById(id);
    }

    /** 创建主机并通过 Location 响应头返回新资源地址。 */
    @PostMapping
    public ResponseEntity<HostResponse> create(@Valid @RequestBody HostRequest request) {
        HostResponse host = hostService.create(request);
        return ResponseEntity.created(URI.create("/hosts/" + host.id())).body(host);
    }

    /** 使用请求中的字段更新指定主机。 */
    @PutMapping("/{id}")
    public HostResponse update(@PathVariable UUID id, @Valid @RequestBody HostRequest request) {
        return hostService.update(id, request);
    }

    /** 删除指定主机并返回无响应体的成功状态。 */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        hostService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
