package com.spotr.member;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface MembershipRepository extends JpaRepository<Membership, UUID> {

    // SELECT * FROM memberships WHERE gym_id = ? AND member_id = ? ORDER BY end_date DESC   (history, newest first)
    List<Membership> findAllByGymIdAndMemberIdOrderByEndDateDesc(UUID gymId, UUID memberId);

    // SELECT TOP 1 * FROM memberships WHERE gym_id = ? AND member_id = ? ORDER BY end_date DESC   (the latest one)
    Optional<Membership> findFirstByGymIdAndMemberIdOrderByEndDateDesc(UUID gymId, UUID memberId);

    // SELECT TOP 1 * FROM memberships WHERE gym_id = ? AND member_id = ? AND start_date <= ? AND end_date >= ?
    // (the plan running on a day; plans never overlap, PRD-002 Q11, so there is at most one)
    Optional<Membership> findFirstByGymIdAndMemberIdAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
        UUID gymId, UUID memberId, java.time.LocalDate onOrAfterStart, java.time.LocalDate onOrBeforeEnd);

    // SELECT * FROM memberships WHERE id = ? AND gym_id = ? AND member_id = ?
    Optional<Membership> findByIdAndGymIdAndMemberId(UUID id, UUID gymId, UUID memberId);

    // Same, but locks the row until the transaction ends: SELECT … WITH (UPDLOCK, HOLDLOCK, ROWLOCK).
    // Two payments for one plan then run one after the other, so both can't pass the balance check.
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<Membership> findForUpdateByIdAndGymIdAndMemberId(UUID id, UUID gymId, UUID memberId);
}
