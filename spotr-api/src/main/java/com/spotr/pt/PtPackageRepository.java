package com.spotr.pt;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PtPackageRepository extends JpaRepository<PtPackage, UUID> {

    // SELECT * FROM pt_packages WHERE id = ? AND gym_id = ?
    Optional<PtPackage> findByIdAndGymId(UUID id, UUID gymId);

    // Same, row locked until the transaction ends (WITH (UPDLOCK, HOLDLOCK, ROWLOCK)): two taps on "log session"
    // run one after the other, so the sessions-left check can't be passed twice.
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<PtPackage> findForUpdateByIdAndGymId(UUID id, UUID gymId);

    // SELECT * FROM pt_packages WHERE gym_id = ? AND member_id = ? ORDER BY start_date DESC   (member page)
    List<PtPackage> findAllByGymIdAndMemberIdOrderByStartDateDesc(UUID gymId, UUID memberId);

    // SELECT * FROM pt_packages WHERE gym_id = ? AND trainer_id = ? ORDER BY start_date DESC   ("my clients")
    List<PtPackage> findAllByGymIdAndTrainerIdOrderByStartDateDesc(UUID gymId, UUID trainerId);
}
