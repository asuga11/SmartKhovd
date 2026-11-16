package com.backend.dto;

import jakarta.validation.constraints.*;
import jakarta.validation.Valid;

import java.time.Instant;
import java.util.List;

public final class MeetingDtos {
    private MeetingDtos() {}

    public static final int MAX_REPLIES_PER_ENTRY = 50;

    public record Details(@NotBlank @Size(max = 150) String title,
                          @Size(max = 200) String location,
                          @Size(max = 4000) String agenda,
                          @NotNull Instant startsAt,
                          List<@NotNull @Positive Long> participantIds,
                          List<@NotNull @Positive Long> participantDepartmentIds) {}

    public record Meeting(Long id, String title, String location, String agenda,
                          Instant startsAt, Instant attendanceUntil, Instant checkedInAt, Long minutesRecorderId,
                          List<Participant> participants) {}

    public record Participant(Long id, String fullName) {}

    public record ParticipantOption(Long id, String fullName, Long departmentId, String departmentName, String position) {}

    public record DepartmentOption(Long id, String name) {}

    public record ParticipantOptions(List<ParticipantOption> members, List<DepartmentOption> departments) {}

    public record AttendanceWindow(@NotNull @Min(5) @Max(720) Integer minutes) {}

    public record CheckIn(@NotBlank @Size(min = 36, max = 36) String token) {}

    public record Attendance(Long userId, String name, Instant checkedInAt) {}

    public record RecorderAssignment(@NotNull @Positive Long userId, @PositiveOrZero Long revision) {}

    public record MinutesPerson(Long userId, String name, boolean attended, boolean activeMember) {}

    public record MinutesReply(@NotNull @Positive Long responderId, @NotBlank @Size(max = 4000) String text) {}

    public record MinutesEntry(@NotBlank @Size(max = 150) String topic, @Positive Long speakerId,
                               @NotBlank @Size(max = 4000) String discussion,
                               @Size(max = 2000) String decision,
                               @Size(max = MAX_REPLIES_PER_ENTRY) List<@NotNull @Valid MinutesReply> replies) {}

    public record SaveMinutes(@NotNull @PositiveOrZero Long revision,
                              @NotNull @Size(max = 100) List<@NotNull @Valid MinutesEntry> entries,
                              Boolean clearEntries) {}

    public record Minutes(Long recorderId, String recorderName, long revision, boolean canEdit,
                          List<MinutesPerson> people, List<MinutesEntry> entries, int maxRepliesPerEntry) {}
}
