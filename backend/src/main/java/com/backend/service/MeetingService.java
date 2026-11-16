package com.backend.service;

import com.backend.dto.MeetingDtos.*;
import com.backend.exception.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.backend.dto.MeetingDtos.MAX_REPLIES_PER_ENTRY;

@Service
@RequiredArgsConstructor
public class MeetingService {
    private static final Set<String> MANAGERS = Set.of("ORG_OWNER", "ORG_ADMIN", "CLUB_OWNER", "CLUB_ADMIN");
    private static final Instant EARLIEST_START = Instant.parse("1000-01-01T00:00:00Z");
    private static final Instant LATEST_START = Instant.parse("9999-12-31T23:59:59Z");
    private static final String MEETING_QUERY = """
            SELECT m.*, a.checked_in_at FROM meetings m LEFT JOIN meeting_attendance a
              ON a.meeting_id=m.id AND a.user_id=? WHERE m.tenant_id=?
            """;

    private final JdbcTemplate jdbc;
    private final TenantAccessService access;
    private final ModuleCatalogService modules;
    private final WorkspaceService workspaces;
    private final NotificationService notifications;

    public List<Meeting> list(Long actor, Long tenant) {
        requireMember(actor, tenant);
        return jdbc.query(MEETING_QUERY + " ORDER BY m.starts_at DESC,m.id DESC", MeetingService::mapMeeting, actor, tenant);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Meeting get(Long actor, Long tenant, Long id) {
        requireMember(actor, tenant);
        return getMeeting(actor, tenant, id);
    }

    public ParticipantOptions participantOptions(Long actor, Long tenant) {
        requireManager(actor, tenant);
        return participantOptions(tenant);
    }

    private ParticipantOptions participantOptions(Long tenant) {
        var departments = modules.enabledFeatureCodes(tenant).contains("DEPARTMENTS")
                ? jdbc.query("SELECT id,name FROM org_departments WHERE tenant_id=? AND is_active=TRUE ORDER BY name,id",
                    (rs, row) -> new DepartmentOption(rs.getLong("id"), rs.getString("name")), tenant)
                : List.<DepartmentOption>of();
        boolean showDepartments = !departments.isEmpty();
        var members = workspaces.listActiveMembers(tenant).stream()
                .map(member -> new ParticipantOption(member.userId(),
                        member.fullName() == null || member.fullName().isBlank() ? member.username() : member.fullName(),
                        showDepartments ? member.departmentId() : null,
                        showDepartments ? member.departmentName() : null, member.position()))
                .toList();
        return new ParticipantOptions(members, departments);
    }

    @Transactional
    public Meeting create(Long actor, Long tenant, Details details) {
        requireManager(actor, tenant);
        var participants = resolveParticipants(tenant, details, Set.of());
        var key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement(
                    "INSERT INTO meetings(tenant_id,title,location,agenda,starts_at) VALUES(?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, tenant);
            statement.setString(2, details.title().strip());
            statement.setString(3, text(details.location()));
            statement.setString(4, text(details.agenda()));
            statement.setObject(5, startTime(details));
            return statement;
        }, key);
        long meetingId = key.getKey().longValue();
        insertParticipants(meetingId, participants);
        notifications.meetingCreated(tenant, actor, meetingId, details.title().strip(),
                participants.isEmpty() ? null : participants);
        return getMeeting(actor, tenant, meetingId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Meeting update(Long actor, Long tenant, Long id, Details details) {
        requireManager(actor, tenant);
        meetingState(tenant, id, true);
        jdbc.update("UPDATE meetings SET title=?,location=?,agenda=?,starts_at=? WHERE tenant_id=? AND id=?",
                details.title().strip(), text(details.location()), text(details.agenda()), startTime(details), tenant, id);
        if (details.participantIds() != null || details.participantDepartmentIds() != null) {
            var current = new LinkedHashSet<>(jdbc.queryForList(
                    "SELECT user_id FROM meeting_participants WHERE meeting_id=?", Long.class, id));
            var selected = resolveParticipants(tenant, details, current);
            if (!current.equals(selected)) {
                jdbc.update("DELETE FROM meeting_participants WHERE meeting_id=?", id);
                insertParticipants(id, selected);
                selected.removeAll(current);
                notifications.meetingCreated(tenant, actor, id, details.title().strip(), selected);
            }
        }
        return getMeeting(actor, tenant, id);
    }

    private Set<Long> resolveParticipants(Long tenant, Details details, Set<Long> current) {
        var selected = new LinkedHashSet<Long>();
        if (details.participantIds() != null) selected.addAll(details.participantIds());
        var departmentIds = details.participantDepartmentIds() == null
                ? Set.<Long>of() : new LinkedHashSet<>(details.participantDepartmentIds());
        if (selected.isEmpty() && departmentIds.isEmpty()) return selected;

        var options = participantOptions(tenant);
        var eligible = new LinkedHashSet<>(current);
        options.members().forEach(member -> eligible.add(member.id()));
        if (!eligible.containsAll(selected)) {
            throw new ApiException(400, "Оролцогчдыг тухайн нэгжийн идэвхтэй гишүүдээс сонгоно уу.");
        }
        var availableDepartments = options.departments().stream().map(DepartmentOption::id).toList();
        if (!availableDepartments.containsAll(departmentIds)) {
            throw new ApiException(400, "Тухайн нэгжийн идэвхтэй хэлтсийг сонгоно уу.");
        }
        for (Long departmentId : departmentIds) {
            var members = options.members().stream().filter(member -> departmentId.equals(member.departmentId())).toList();
            if (members.isEmpty()) throw new ApiException(400, "Сонгосон хэлтэст идэвхтэй гишүүн алга.");
            members.forEach(member -> selected.add(member.id()));
        }
        return selected;
    }

    private void insertParticipants(Long id, Set<Long> participants) {
        if (participants.isEmpty()) return;
        jdbc.batchUpdate("INSERT INTO meeting_participants(meeting_id,user_id) VALUES(?,?)",
                participants.stream().map(userId -> new Object[]{id, userId}).toList());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Minutes minutes(Long actor, Long tenant, Long id) {
        String role = requireMember(actor, tenant);
        var state = meetingState(tenant, id, false);
        if (!actor.equals(state.recorderId()) && !canManage(actor, tenant, role)) {
            throw new ApiException(403, "Хурлын тэмдэглэлийг харах эрх хүрэлцэхгүй байна.");
        }
        return minutesView(actor, tenant, id, state.recorderId(), state.revision());
    }

    @Transactional
    public Minutes assignRecorder(Long actor, Long tenant, Long id, RecorderAssignment assignment) {
        requireManager(actor, tenant);
        var state = meetingState(tenant, id, true);
        Long recorderId = assignment.userId();
        String role = access.membershipRole(recorderId, tenant);
        if (role == null || "PLATFORM_ADMIN".equals(role) || "SUPER_ADMIN".equals(role)) {
            throw new ApiException(400, "Тухайн нэгжийн идэвхтэй гишүүнийг сонгоно уу.");
        }
        long revision = state.revision();
        if (!recorderId.equals(state.recorderId())) {
            if (assignment.revision() != null) requireCurrentRevision(revision, assignment.revision());
            revision++;
            jdbc.update("UPDATE meetings SET minutes_recorder_id=?,minutes_revision=? WHERE tenant_id=? AND id=?",
                    recorderId, revision, tenant, id);
        }
        return minutesView(actor, tenant, id, recorderId, revision);
    }

    @Transactional
    public Minutes saveMinutes(Long actor, Long tenant, Long id, SaveMinutes request) {
        requireMember(actor, tenant);
        var state = meetingState(tenant, id, true);
        if (!actor.equals(state.recorderId())) {
            throw new ApiException(403, "Томилогдсон тэмдэглэл хөтлөгч тэмдэглэлийг засна.");
        }
        requireCurrentRevision(state.revision(), request.revision());
        var entries = request.entries();
        boolean clear = Boolean.TRUE.equals(request.clearEntries());
        if (clear && !entries.isEmpty()) {
            throw new ApiException(400, "Бүх тэмдэглэлийг устгах хүсэлтэд тэмдэглэлийн жагсаалт хоосон байна.");
        }
        if (!clear && (entries.isEmpty() || entries.stream().anyMatch(entry -> entry.replies() == null))
                && jdbc.queryForObject("SELECT COUNT(*) FROM meeting_minutes_replies WHERE meeting_id=?", Long.class, id) > 0) {
            throw new ApiException(400, "Хариулттай тэмдэглэлийг хадгалах эсвэл устгахын тулд аппын шинэ хувилбарыг ашиглана уу.");
        }
        var people = minutesPeople(tenant, id);
        List<Object[]> rows = new ArrayList<>();
        List<Object[]> replies = new ArrayList<>();
        for (var entry : entries) {
            if (entry.speakerId() != null && !people.containsKey(entry.speakerId())) {
                throw new ApiException(400, "Тэмдэглэлд тухайн нэгжийн гишүүн эсвэл хурлын оролцогчийг сонгоно уу.");
            }
            int entryOrder = rows.size();
            rows.add(new Object[]{id, entryOrder, entry.topic().strip(), entry.speakerId(),
                    entry.discussion().strip(), text(entry.decision())});
            if (entry.replies() == null) continue;
            int replyOrder = 0;
            for (var reply : entry.replies()) {
                if (!people.containsKey(reply.responderId())) {
                    throw new ApiException(400, "Хариулсан хүнийг тухайн нэгжийн гишүүд эсвэл хурлын оролцогчдоос сонгоно уу.");
                }
                replies.add(new Object[]{id, entryOrder, replyOrder++, reply.responderId(), reply.text().strip()});
            }
        }
        jdbc.update("DELETE FROM meeting_minutes_entries WHERE meeting_id=?", id);
        if (!rows.isEmpty()) {
            jdbc.batchUpdate("""
                    INSERT INTO meeting_minutes_entries(meeting_id,entry_order,topic,speaker_id,discussion,decision)
                    VALUES(?,?,?,?,?,?)
                    """, rows);
        }
        if (!replies.isEmpty()) {
            jdbc.batchUpdate("""
                    INSERT INTO meeting_minutes_replies(meeting_id,entry_order,reply_order,responder_id,reply_text)
                    VALUES(?,?,?,?,?)
                    """, replies);
        }
        long revision = state.revision() + 1;
        jdbc.update("UPDATE meetings SET minutes_revision=? WHERE tenant_id=? AND id=?", revision, tenant, id);
        return minutesView(actor, tenant, id, actor, revision);
    }

    private Minutes minutesView(Long actor, Long tenant, Long id, Long recorderId, long revision) {
        var people = minutesPeople(tenant, id);
        var repliesByEntry = new LinkedHashMap<Integer, List<MinutesReply>>();
        jdbc.query("""
                SELECT entry_order,responder_id,reply_text FROM meeting_minutes_replies
                WHERE meeting_id=? ORDER BY entry_order,reply_order
                """, rs -> {
            repliesByEntry.computeIfAbsent(rs.getInt("entry_order"), key -> new ArrayList<>())
                    .add(new MinutesReply(rs.getLong("responder_id"), rs.getString("reply_text")));
        }, id);
        var entries = jdbc.query("""
                SELECT entry_order,topic,speaker_id,discussion,decision FROM meeting_minutes_entries
                WHERE meeting_id=? ORDER BY entry_order
                """, (rs, row) -> new MinutesEntry(rs.getString("topic"), rs.getObject("speaker_id", Long.class),
                rs.getString("discussion"), rs.getString("decision"),
                repliesByEntry.getOrDefault(rs.getInt("entry_order"), List.of())), id);
        return new Minutes(recorderId, recorderName(recorderId, people), revision, actor.equals(recorderId),
                List.copyOf(people.values()), entries, MAX_REPLIES_PER_ENTRY);
    }

    private String recorderName(Long recorderId, LinkedHashMap<Long, MinutesPerson> people) {
        if (recorderId == null) return null;
        var recorder = people.get(recorderId);
        return recorder != null ? recorder.name() : jdbc.queryForObject(
                "SELECT COALESCE(NULLIF(full_name,''),username) FROM users WHERE id=?", String.class, recorderId);
    }

    private LinkedHashMap<Long, MinutesPerson> minutesPeople(Long tenant, Long id) {
        var people = new LinkedHashMap<Long, MinutesPerson>();
        for (var attendee : attendanceRoster(tenant, id)) {
            people.put(attendee.userId(), new MinutesPerson(attendee.userId(), attendee.name(), true, false));
        }
        for (var member : workspaces.listActiveMembers(tenant)) {
            String name = member.fullName() == null || member.fullName().isBlank() ? member.username() : member.fullName();
            boolean attended = people.containsKey(member.userId());
            people.put(member.userId(), new MinutesPerson(member.userId(), name, attended, true));
        }
        // Keep historical speakers and respondents available when editing old minutes.
        jdbc.query("""
                SELECT DISTINCT u.id, COALESCE(NULLIF(u.full_name,''),u.username) AS name
                FROM users u JOIN (
                    SELECT speaker_id AS user_id FROM meeting_minutes_entries WHERE meeting_id=?
                    UNION
                    SELECT responder_id AS user_id FROM meeting_minutes_replies WHERE meeting_id=?
                ) contributors ON contributors.user_id=u.id
                """, rs -> {
            Long userId = rs.getLong("id");
            people.putIfAbsent(userId, new MinutesPerson(userId, rs.getString("name"), false, false));
        }, id, id);
        return people;
    }

    @Transactional
    public Meeting openAttendance(Long actor, Long tenant, Long id, int minutes) {
        requireManager(actor, tenant);
        var state = meetingState(tenant, id, true);
        var now = Instant.now();
        if (isOpen(state, now)) {
            var meeting = getMeeting(actor, tenant, id);
            return new Meeting(id, meeting.title(), meeting.location(), meeting.agenda(), meeting.startsAt(),
                    state.until(), meeting.checkedInAt(), state.recorderId(), meeting.participants());
        }
        jdbc.update("UPDATE meetings SET attendance_token=?,attendance_until=? WHERE tenant_id=? AND id=?",
                UUID.randomUUID().toString(), utc(now.plus(minutes, ChronoUnit.MINUTES)), tenant, id);
        return getMeeting(actor, tenant, id);
    }

    @Transactional
    public Meeting closeAttendance(Long actor, Long tenant, Long id) {
        requireManager(actor, tenant);
        meetingState(tenant, id, true);
        jdbc.update("UPDATE meetings SET attendance_token=NULL,attendance_until=NULL WHERE tenant_id=? AND id=?", tenant, id);
        return getMeeting(actor, tenant, id);
    }

    public String qrToken(Long actor, Long tenant, Long id) {
        requireManager(actor, tenant);
        var code = meetingState(tenant, id, false);
        requireOpen(code, Instant.now());
        return code.token();
    }

    public List<Attendance> attendance(Long actor, Long tenant, Long id) {
        requireManager(actor, tenant);
        meetingState(tenant, id, false);
        return attendanceRoster(tenant, id);
    }

    private List<Attendance> attendanceRoster(Long tenant, Long id) {
        return jdbc.query("""
                SELECT a.user_id, COALESCE(NULLIF(u.full_name,''),u.username) AS name,a.checked_in_at
                FROM meetings m JOIN meeting_attendance a ON a.meeting_id=m.id
                JOIN users u ON u.id=a.user_id
                WHERE m.tenant_id=? AND m.id=? ORDER BY a.checked_in_at,a.user_id
                """, (rs, row) -> new Attendance(rs.getLong("user_id"), rs.getString("name"), instant(rs, "checked_in_at")), tenant, id);
    }

    @Transactional(readOnly = true)
    public Meeting previewCheckIn(Long actor, Long tenant, Long id, String token) {
        requireMember(actor, tenant);
        var meeting = getMeeting(actor, tenant, id);
        if (meeting.checkedInAt() == null) {
            requireScan(meetingState(tenant, id, false), Instant.now(), token);
        }
        return meeting;
    }

    @Transactional
    public Meeting checkIn(Long actor, Long tenant, Long id, String token) {
        requireMember(actor, tenant);
        var code = meetingState(tenant, id, true);
        var now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        requireScan(code, now, token);

        // Locking reads see the latest attendance after a concurrent scan releases the meeting lock.
        Instant checkedInAt = jdbc.query("SELECT checked_in_at FROM meeting_attendance WHERE meeting_id=? AND user_id=? FOR UPDATE",
                rs -> rs.next() ? instant(rs, "checked_in_at") : null, id, actor);
        if (checkedInAt == null) {
            jdbc.update("INSERT INTO meeting_attendance(meeting_id,user_id,checked_in_at) VALUES(?,?,?)", id, actor, utc(now));
            checkedInAt = now;
        }
        var meeting = getMeeting(actor, tenant, id);
        return new Meeting(id, meeting.title(), meeting.location(), meeting.agenda(), meeting.startsAt(),
                code.until(), checkedInAt, code.recorderId(), meeting.participants());
    }

    private Meeting getMeeting(Long actor, Long tenant, Long id) {
        var meeting = jdbc.query(MEETING_QUERY + " AND m.id=?", rs -> {
            if (!rs.next()) throw new ApiException(404, "Хурал олдсонгүй.");
            return mapMeeting(rs, 0);
        }, actor, tenant, id);
        var participants = jdbc.query("""
                SELECT u.id, COALESCE(NULLIF(u.full_name,''),u.username) AS name
                FROM meeting_participants p JOIN users u ON u.id=p.user_id
                WHERE p.meeting_id=? ORDER BY name,u.id
                """, (rs, row) -> new Participant(rs.getLong("id"), rs.getString("name")), id);
        return new Meeting(id, meeting.title(), meeting.location(), meeting.agenda(), meeting.startsAt(),
                meeting.attendanceUntil(), meeting.checkedInAt(), meeting.minutesRecorderId(), participants);
    }

    private record MeetingState(String token, Instant until, Long recorderId, long revision) {}

    private MeetingState meetingState(Long tenant, Long id, boolean lock) {
        String sql = "SELECT attendance_token,attendance_until,minutes_recorder_id,minutes_revision FROM meetings WHERE tenant_id=? AND id=?";
        return jdbc.query(lock ? sql + " FOR UPDATE" : sql, rs -> {
            if (!rs.next()) throw new ApiException(404, "Хурал олдсонгүй.");
            return new MeetingState(rs.getString("attendance_token"), instant(rs, "attendance_until"),
                    rs.getObject("minutes_recorder_id", Long.class), rs.getLong("minutes_revision"));
        }, tenant, id);
    }

    private static boolean isOpen(MeetingState state, Instant now) {
        return state.token() != null && state.until() != null && state.until().isAfter(now);
    }

    private static void requireOpen(MeetingState state, Instant now) {
        if (!isOpen(state, now)) {
            throw new ApiException(409, "Хурлын ирцийн бүртгэл хаагдсан эсвэл хугацаа дууссан байна.");
        }
    }

    private static void requireScan(MeetingState state, Instant now, String token) {
        requireOpen(state, now);
        if (!state.token().equals(token)) throw new ApiException(400, "Хурлын QR код хүчингүй байна.");
    }

    private static void requireCurrentRevision(long current, long submitted) {
        if (current != submitted) {
            throw new ApiException(409, "Тэмдэглэл эсвэл хөтлөгчийн томилгоо шинэчлэгдсэн байна.");
        }
    }

    String requireMember(Long actor, Long tenant) {
        String role = access.membershipRole(actor, tenant);
        if (role == null || "PLATFORM_ADMIN".equals(role)) {
            throw new ApiException(403, "Хурлын сервисэд тухайн нэгжийн идэвхтэй гишүүн хандана.");
        }
        if (!modules.enabledFeatureCodes(tenant).contains("MEETINGS")) {
            throw new ApiException(403, "Тухайн нэгжид хурлын сервис хаалттай байна.");
        }
        return role;
    }

    void requireManager(Long actor, Long tenant) {
        String role = requireMember(actor, tenant);
        if (!canManage(actor, tenant, role)) {
            throw new ApiException(403, "Хурлыг удирдах эрх хүрэлцэхгүй байна.");
        }
    }

    private boolean canManage(Long actor, Long tenant, String role) {
        return MANAGERS.contains(role) || "DIRECTOR".equals(access.workRole(actor, tenant));
    }

    private static Meeting mapMeeting(ResultSet rs, int row) throws SQLException {
        return new Meeting(rs.getLong("id"), rs.getString("title"), rs.getString("location"), rs.getString("agenda"),
                instant(rs, "starts_at"), instant(rs, "attendance_until"), instant(rs, "checked_in_at"),
                rs.getObject("minutes_recorder_id", Long.class), null);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        LocalDateTime timestamp = rs.getObject(column, LocalDateTime.class);
        return timestamp == null ? null : timestamp.toInstant(ZoneOffset.UTC);
    }

    private static String text(String value) {
        return value == null ? "" : value.strip();
    }

    private static LocalDateTime startTime(Details details) {
        if (details.startsAt().isBefore(EARLIEST_START) || details.startsAt().isAfter(LATEST_START)) {
            throw new ApiException(400, "Хурлын товын огноо зөвшөөрөгдсөн хязгаараас хэтэрсэн байна.");
        }
        return utc(details.startsAt());
    }

    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant.truncatedTo(ChronoUnit.MILLIS), ZoneOffset.UTC);
    }
}
