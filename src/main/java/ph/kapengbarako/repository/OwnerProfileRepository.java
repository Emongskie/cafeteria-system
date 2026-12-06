package ph.kapengbarako.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ph.kapengbarako.entity.OwnerProfile;

public interface OwnerProfileRepository extends JpaRepository<OwnerProfile, Long> {
    boolean existsByPhotoUrl(String photoUrl);
}
