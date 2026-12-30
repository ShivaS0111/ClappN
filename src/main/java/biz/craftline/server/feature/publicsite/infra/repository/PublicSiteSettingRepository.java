package biz.craftline.server.feature.publicsite.infra.repository;

import biz.craftline.server.feature.publicsite.infra.entity.PublicSiteSettingEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PublicSiteSettingRepository extends JpaRepository<PublicSiteSettingEntity, Long> {
}
