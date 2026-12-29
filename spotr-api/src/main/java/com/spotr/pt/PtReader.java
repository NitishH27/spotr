package com.spotr.pt;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.spotr.pt.PtDtos.PtPackageDto;
import com.spotr.pt.PtDtos.PtSessionDto;
import com.spotr.staff.Staff;
import com.spotr.staff.StaffRepository;

/**
 * Builds a member's PT packages for the member page. Read-only and made only of repositories, so both
 * MemberService (member page) and PtService (which needs MemberService) can use it without the two services
 * depending on each other.
 */
@Component
public class PtReader {

    private final PtPackageRepository packages;
    private final PtSessionRepository sessions;
    private final StaffRepository staff;

    public PtReader(PtPackageRepository packages, PtSessionRepository sessions, StaffRepository staff) {
        this.packages = packages;
        this.sessions = sessions;
        this.staff = staff;
    }

    @Transactional(readOnly = true)
    public List<PtPackageDto> forMember(UUID gymId, UUID memberId) {
        List<PtPackage> list = packages.findAllByGymIdAndMemberIdOrderByStartDateDesc(gymId, memberId);
        if (list.isEmpty()) {
            return List.of();
        }
        // one query for all sessions of all packages, grouped in Java (no query per package)
        Map<UUID, List<PtSessionDto>> byPackage = sessions
            .findAllByGymIdAndPackageIdInOrderBySessionOnDesc(gymId, list.stream().map(PtPackage::getId).toList()).stream()
            .collect(Collectors.groupingBy(PtSession::getPackageId,
                Collectors.mapping(s -> new PtSessionDto(s.getId(), s.getSessionOn()), Collectors.toList())));
        return list.stream().map(p -> {
            List<PtSessionDto> used = byPackage.getOrDefault(p.getId(), List.of());
            String trainerName = staff.findById(p.getTrainerId()).map(Staff::getName).orElse("");
            return new PtPackageDto(p.getId(), p.getTrainerId(), trainerName, p.getSessionsTotal(), used.size(),
                p.getPriceMinor(), p.getStartDate(), used);
        }).toList();
    }
}
