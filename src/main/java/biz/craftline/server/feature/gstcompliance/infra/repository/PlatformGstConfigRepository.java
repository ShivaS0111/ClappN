package biz.craftline.server.feature.gstcompliance.infra.repository;

import biz.craftline.server.feature.gstcompliance.infra.entity.PlatformGstConfigEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlatformGstConfigRepository extends JpaRepository<PlatformGstConfigEntity, Long> {
}
