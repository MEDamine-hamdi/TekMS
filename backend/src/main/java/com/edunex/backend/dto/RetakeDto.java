package com.edunex.backend.dto;

import com.edunex.backend.service.AcademicCalculator.SemesterResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

public final class RetakeDto {

    private RetakeDto() {
    }

    public record Rules(@NotBlank String gradePolicy, Double capGrade, @NotBlank String eligibility, @NotBlank String component, Integer maxSubjects) {
    }

    public record SessionSave(@NotBlank @Size(max = 150) String name, @NotBlank String type, @NotNull Long classId, @NotBlank String semester,
                              @NotNull LocalDate startDate, @NotNull LocalDate endDate, @Size(max = 500) String note) {
    }

    public record SessionView(Long id, String name, String type, Long classId, String className, String academicYear, String semester,
                              LocalDate startDate, LocalDate endDate, String status, String note, int entries, int graded, int validated,
                              LocalDateTime publishedAt, LocalDateTime completedAt, LocalDateTime resultsPublishedAt) {
    }

    public record SlotInput(@NotNull Long subjectId, @NotNull LocalDate date, @NotNull LocalTime startTime, @NotNull LocalTime endTime,
                            @Size(max = 100) String room, Long professorId) {
    }

    public record SlotsSave(@NotNull @Size(max = 60) @Valid List<SlotInput> slots) {
    }

    public record SlotView(Long id, Long subjectId, String subjectName, LocalDate date, LocalTime startTime, LocalTime endTime, String room,
                           Long professorId, String professorName, int students, int submitted, int validated) {
    }

    public record EntryView(Long id, Long studentId, String studentName, String studentNumber, Long subjectId, String subjectName, String reason,
                            Double originalGrade, Double originalAverage, String participation, Double grade, String gradeStatus,
                            Double finalGrade, String returnNote) {
    }

    public record ProfOption(Long id, String name) {
    }

    public record SessionDetail(SessionView session, List<SlotView> slots, List<EntryView> entries, List<AcademicDto.SubjectOption> subjects,
                                Map<Long, List<ProfOption>> professors) {
    }

    public record GradeRequest(Double grade, Boolean absent) {
    }

    public record CorrectRequest(@NotNull Double grade, @NotBlank @Size(max = 500) String reason) {
    }

    public record ParticipationRequest(@NotBlank String participation) {
    }

    public record HistoryRow(Long id, String student, String subject, String action, Double oldGrade, Double newGrade, String actor, String reason,
                             LocalDateTime at) {
    }

    public record ResultRow(Long studentId, String name, String number, Double before, String beforeStatus, Double after, String afterStatus) {
    }

    public record ResultDetail(String name, String number, SemesterResult before, SemesterResult after, List<EntryView> entries) {
    }

    public record ProfSlot(Long slotId, Long sessionId, String sessionName, String className, String semester, String subjectName, LocalDate date,
                           LocalTime startTime, LocalTime endTime, String room, String sessionStatus, boolean canEnter, List<EntryView> entries) {
    }

    public record EligibleSubject(String subject, String basket, Double average, String reason) {
    }

    public record EligibleGroup(String className, String academicYear, String semester, List<EligibleSubject> subjects) {
    }

    public record StudentSlot(String subject, LocalDate date, LocalTime startTime, LocalTime endTime, String room, String participation,
                              Double originalGrade, Double retakeGrade, Double finalGrade) {
    }

    public record StudentSession(Long sessionId, String name, String status, String className, LocalDate startDate, LocalDate endDate,
                                 List<StudentSlot> subjects, SemesterResult updated, Double previousAverage, Double updatedAverage) {
    }

    public record StudentRetakes(List<EligibleGroup> eligible, List<StudentSession> sessions) {
    }
}