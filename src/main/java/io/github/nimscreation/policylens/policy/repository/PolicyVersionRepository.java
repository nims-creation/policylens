package io.github.nimscreation.policylens.policy.repository;

import io.github.nimscreation.policylens.policy.entity.PolicyVersion;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PolicyVersionRepository extends JpaRepository<PolicyVersion, Long> {
}