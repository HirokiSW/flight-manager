package com.hiroki.flight_manager.crew;

import com.hiroki.flight_manager.common.dto.PageResponse;
import com.hiroki.flight_manager.common.exception.NotFoundException;
import com.hiroki.flight_manager.crew.dto.CrewRequest;
import com.hiroki.flight_manager.crew.dto.CrewResponse;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CrewService {

    private static final Sort LIST_SORT = Sort.by("lastName", "firstName");

    private final CrewMemberRepository crewMemberRepository;

    public CrewService(CrewMemberRepository crewMemberRepository) {
        this.crewMemberRepository = crewMemberRepository;
    }

    @Transactional
    public CrewResponse createCrew(CrewRequest request) {
        CrewMember crewMember = new CrewMember(
                UUID.randomUUID(),
                request.firstName(),
                request.lastName());
        return CrewResponse.from(crewMemberRepository.save(crewMember));
    }

    @Transactional(readOnly = true)
    public PageResponse<CrewResponse> listCrew(Pageable pageable) {
        Pageable sorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), LIST_SORT);
        return PageResponse.from(crewMemberRepository.findAll(sorted).map(CrewResponse::from));
    }

    @Transactional
    public CrewResponse updateCrew(UUID id, CrewRequest request) {
        CrewMember crewMember = crewMemberRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Crew member not found"));
        crewMember.update(request.firstName(), request.lastName());
        return CrewResponse.from(crewMember);
    }
}
