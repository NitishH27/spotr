package com.spotr.attendance;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Check-ins. Public because MemberService reads visit counts for the member pages. Every method filters by gym. */
public interface CheckInRepository extends JpaRepository<CheckIn, UUID> {

    // SELECT * FROM check_ins WHERE gym_id = ? AND member_id = ? AND checked_in_on = ?   (today's, if any)
    Optional<CheckIn> findByGymIdAndMemberIdAndCheckedInOn(UUID gymId, UUID memberId, LocalDate on);

    // SELECT COUNT(*) … WHERE gym_id = ? AND member_id = ? AND checked_in_on BETWEEN ? AND ?   (visits this month)
    long countByGymIdAndMemberIdAndCheckedInOnBetween(UUID gymId, UUID memberId, LocalDate from, LocalDate to);

    // SELECT TOP 1 * … WHERE gym_id = ? AND member_id = ? ORDER BY checked_in_on DESC   (last visit)
    Optional<CheckIn> findFirstByGymIdAndMemberIdOrderByCheckedInOnDesc(UUID gymId, UUID memberId);

    interface TodayRowView {
        UUID getMemberId();
        String getName();
        Instant getCheckedInAt();
        CheckInSource getSource();
    }

    /**
     * Today's check-ins with names, newest first. JPQL (entities), not native SQL: a native query hands back the
     * SQL Server driver's own DateTimeOffset type, which Spring can't turn into an Instant; through the entities,
     * Hibernate converts it. "from CheckIn ci, Member m where m.id = ci.memberId" joins two entities that have no
     * Java link between them, by matching ids.
     */
    @Query("""
        select ci.memberId as memberId, m.name as name, ci.checkedInAt as checkedInAt, ci.source as source
        from CheckIn ci, com.spotr.member.Member m
        where m.id = ci.memberId and m.gymId = ci.gymId and ci.gymId = :gymId and ci.checkedInOn = :day
        order by ci.checkedInAt desc
        """)
    List<TodayRowView> forDay(@Param("gymId") UUID gymId, @Param("day") LocalDate day);
}
