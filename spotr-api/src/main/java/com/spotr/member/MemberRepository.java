package com.spotr.member;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Members, plus the one piece of SQL that works out every member's status (grill Q15).
 * The list, the status filter, the dashboard counts and the member page all use {@link #CURRENT}, so they can't
 * disagree (build plan D2). "Today" is a parameter computed in Java in the gym's timezone.
 */
interface MemberRepository extends JpaRepository<Member, UUID> {

    // SELECT * FROM members WHERE id = ? AND gym_id = ?
    Optional<Member> findByIdAndGymId(UUID id, UUID gymId);

    /**
     * SELECT * FROM members WHERE phone = ? AND archived = 0: across ALL gyms. The one deliberate cross-gym query
     * (PRD-004 Q10): only used at member sign-in, after the person proved they hold the phone with a code.
     */
    java.util.List<Member> findAllByPhoneAndArchivedFalse(String phone);

    // SELECT * FROM members WHERE gym_id = ? AND phone = ?   (uses ux_members_gym_phone)
    Optional<Member> findByGymIdAndPhone(UUID gymId, String phone);

    /**
     * Each member of the gym, their latest membership (if any) and their status.
     * OUTER APPLY = "for each member row, run this little query"; OUTER means members with no membership stay
     * in the result with NULLs (they become NO_PLAN). The CASE turns the end date into a status for :today.
     */
    String CURRENT_FROM = """
        FROM members m
        OUTER APPLY (
            SELECT TOP 1 ms.plan_name, ms.end_date
            FROM memberships ms
            WHERE ms.gym_id = m.gym_id AND ms.member_id = m.id
            ORDER BY ms.end_date DESC
        ) cur
        CROSS APPLY (
            SELECT CASE
                WHEN cur.end_date IS NULL                    THEN 'NO_PLAN'
                WHEN :today > cur.end_date                   THEN 'EXPIRED'
                WHEN :today > DATEADD(day, -7, cur.end_date) THEN 'EXPIRING'
                ELSE 'ACTIVE'
            END AS status
        ) s
        """;

    /** CURRENT_FROM + "only this gym". Split so other queries can add their own APPLY before the WHERE (PRD-005). */
    String CURRENT = CURRENT_FROM + "WHERE m.gym_id = :gymId\n";

    interface InactiveView {
        UUID getId();
        String getName();
        String getPhone();
        String getStatus();
        LocalDate getLastVisit();
    }

    /**
     * Members still on a running plan (ACTIVE / EXPIRING) whose last visit is before :since, or who never came
     * (PRD-005 Q6). Ascending order puts NULL (never came) first, then the longest-absent.
     */
    @Query(nativeQuery = true, value = "SELECT m.id, m.name, m.phone, s.status, lv.last_visit AS lastVisit "
        + CURRENT_FROM + """
        OUTER APPLY (
            SELECT MAX(ci.checked_in_on) AS last_visit
            FROM check_ins ci
            WHERE ci.gym_id = m.gym_id AND ci.member_id = m.id
        ) lv
        WHERE m.gym_id = :gymId
          AND m.archived = 0
          AND s.status IN ('ACTIVE', 'EXPIRING')
          AND (lv.last_visit IS NULL OR lv.last_visit < :since)
        ORDER BY lv.last_visit, m.name, m.id
        """)
    List<InactiveView> inactive(@Param("gymId") UUID gymId, @Param("today") LocalDate today, @Param("since") LocalDate since);

    /** Optional filters. '' means "no filter" (binding NULL here trips SQL Server's type guessing, so we use ''). */
    String FILTERS = """
          AND m.archived = :archived
          AND (:status = '' OR s.status = :status)
          AND (:name = '' OR m.name LIKE '%' + :name + '%'
               OR (:digits <> '' AND m.phone LIKE '%' + :digits + '%'))
        """;

    String SORT_AND_PAGE = """
        ORDER BY
            CASE WHEN :sort = 'endDate' AND cur.end_date IS NULL THEN 1 ELSE 0 END,
            CASE WHEN :sort = 'endDate' THEN cur.end_date END,
            m.name, m.id
        OFFSET :offset ROWS FETCH NEXT :size ROWS ONLY
        """;

    /** One row of the member list. Spring fills this in from the query's column names. */
    interface MemberRowView {
        UUID getId();
        String getName();
        String getPhone();
        String getStatus();
        String getPlanName();
        LocalDate getEndDate();
    }

    interface SummaryView {
        Long getActive();
        Long getExpiring();
        Long getExpired();
        Long getNoPlan();
    }

    @Query(nativeQuery = true, value = "SELECT m.id, m.name, m.phone, s.status, cur.plan_name AS planName, cur.end_date AS endDate "
        + CURRENT + FILTERS + SORT_AND_PAGE)
    List<MemberRowView> findPage(@Param("gymId") UUID gymId, @Param("today") LocalDate today,
                                 @Param("archived") boolean archived, @Param("status") String status,
                                 @Param("name") String name, @Param("digits") String digits,
                                 @Param("sort") String sort, @Param("offset") int offset, @Param("size") int size);

    @Query(nativeQuery = true, value = "SELECT COUNT(*) " + CURRENT + FILTERS)
    long countPage(@Param("gymId") UUID gymId, @Param("today") LocalDate today,
                   @Param("archived") boolean archived, @Param("status") String status,
                   @Param("name") String name, @Param("digits") String digits);

    /** COUNT(CASE … THEN 1 END) counts only the rows where the CASE gives 1 (COUNT skips NULLs). */
    @Query(nativeQuery = true, value = """
        SELECT COUNT(CASE WHEN s.status = 'ACTIVE'   THEN 1 END) AS active,
               COUNT(CASE WHEN s.status = 'EXPIRING' THEN 1 END) AS expiring,
               COUNT(CASE WHEN s.status = 'EXPIRED'  THEN 1 END) AS expired,
               COUNT(CASE WHEN s.status = 'NO_PLAN'  THEN 1 END) AS noPlan
        """ + CURRENT + " AND m.archived = 0")
    SummaryView summary(@Param("gymId") UUID gymId, @Param("today") LocalDate today);

    @Query(nativeQuery = true, value = "SELECT s.status " + CURRENT + " AND m.id = :id")
    String statusOf(@Param("gymId") UUID gymId, @Param("id") UUID id, @Param("today") LocalDate today);
}
