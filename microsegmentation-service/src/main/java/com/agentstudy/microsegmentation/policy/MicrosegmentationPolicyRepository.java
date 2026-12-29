package com.agentstudy.microsegmentation.policy;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** 微隔离策略仓储；策略名全局唯一。 */
public interface MicrosegmentationPolicyRepository extends JpaRepository<MicrosegmentationPolicy, UUID> {

    boolean existsByName(String name);

    boolean existsByNameAndIdNot(String name, UUID id);
}