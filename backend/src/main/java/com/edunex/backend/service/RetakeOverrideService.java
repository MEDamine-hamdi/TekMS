package com.edunex.backend.service;

import com.edunex.backend.dto.RetakeDto;
import com.edunex.backend.entity.RetakeExclusion;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Allows an excluded student to retake, then rebuilds the list of the session in the same transaction. */
@Service
@RequiredArgsConstructor
public class RetakeOverrideService {

    private final AttendanceRestrictionService restriction;
    private final RetakeService retakeService;

    @Transactional
    public RetakeDto.SessionDetail allow(Long exclusionId, String reason, String actor) {
        RetakeExclusion x = restriction.markOverridden(exclusionId, reason, actor);
        return retakeService.generate(x.getSessionId(), actor);
    }
}