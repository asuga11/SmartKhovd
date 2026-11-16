package com.backend.security;

import com.backend.dto.WorkspaceDtos.CreateWorkspaceRequest;
import com.backend.entity.User;
import com.backend.enums.Role;
import com.backend.repository.UserRepository;
import com.backend.service.WorkspaceService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.context.WebApplicationContext;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

@SpringBootTest
class MeetingAttendanceTest {
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired WorkspaceService workspaces;
    @Autowired ObjectMapper json;

    @Test
    void qrCheckInRecordsOneArrivalAndRequiresAnActiveMemberAndOpenWindow() throws Exception {
        var mvc = webAppContextSetup(context).apply(springSecurity()).build();
        User owner = user(Role.DIRECTOR, "Organizer");
        User member = user(Role.WORKER, "Meeting member");
        User outsider = user(Role.WORKER, "Other workspace member");
        User admin = user(Role.ADMIN, "Platform admin");
        Long workspace = workspaces.createWithoutLogo(owner.getId(),
                new CreateWorkspaceRequest("Meeting workspace", "ORGANIZATION", null, null, List.of())).id();
        jdbc.update("""
                INSERT INTO iam_memberships(user_id,tenant_id,role,status,work_role)
                VALUES(?,?,'ORG_MEMBER','ACTIVE','WORKER')
                """, member.getId(), workspace);

        String base = "/api/v1/workspaces/" + workspace + "/meetings";
        String settings = "/api/v1/platform/workspaces/" + workspace + "/modules/meetings";
        mvc.perform(get(base).with(auth(owner))).andExpect(status().isForbidden());
        mvc.perform(put(settings).with(auth(owner)).contentType("application/json").content("{\"enabled\":true}"))
                .andExpect(status().isForbidden());
        mvc.perform(put(settings).with(auth(admin)).contentType("application/json").content("{\"enabled\":true}"))
                .andExpect(status().isOk());
        mvc.perform(get(base).with(auth(admin))).andExpect(status().isForbidden());

        String details = """
                {"title":"Weekly meeting","location":"Main room","agenda":"Review","startsAt":"2026-11-13T02:00:00Z"}
                """;
        mvc.perform(post(base).with(auth(member)).contentType("application/json").content(details))
                .andExpect(status().isForbidden());
        var created = mvc.perform(post(base).with(auth(owner)).contentType("application/json").content(details))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.startsAt").value("2026-11-13T02:00:00Z"))
                .andReturn().getResponse().getContentAsString();
        long id = json.readTree(created).path("data").path("id").asLong();
        String meeting = base + "/" + id;
        String attendance = meeting + "/attendance";
        mvc.perform(post(attendance + "/open").with(auth(owner)).contentType("application/json").content("{\"minutes\":15}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.attendanceUntil").exists());
        mvc.perform(get(attendance + "/qr").param("origin", "https://erp.example.org").with(auth(member)))
                .andExpect(status().isForbidden());
        byte[] png = mvc.perform(get(attendance + "/qr").param("origin", "https://erp.example.org").with(auth(owner)))
                .andExpect(status().isOk()).andExpect(content().contentType("image/png"))
                .andExpect(header().string("Cache-Control", "no-store")).andReturn().getResponse().getContentAsByteArray();
        var bitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(
                ImageIO.read(new ByteArrayInputStream(png)))));
        String link = new MultiFormatReader().decode(bitmap).getText();
        String prefix = "https://erp.example.org/app.html#erp/meetings/" + workspace + "/" + id + "/";
        assertTrue(link.startsWith(prefix));
        String scan = json.writeValueAsString(Map.of("token", link.substring(prefix.length())));
        String wrongScan = json.writeValueAsString(Map.of("token", UUID.randomUUID().toString()));

        mvc.perform(post(attendance + "/open").with(auth(owner)).contentType("application/json").content("{\"minutes\":60}"))
                .andExpect(status().isOk());
        mvc.perform(post(attendance + "/preview").with(auth(member)).contentType("application/json").content(wrongScan))
                .andExpect(status().isBadRequest());
        mvc.perform(post(attendance + "/preview").with(auth(member)).contentType("application/json").content(scan))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.checkedInAt").doesNotExist());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM meeting_attendance WHERE meeting_id=?", Integer.class, id));

        mvc.perform(get(meeting)).andExpect(status().isUnauthorized());
        mvc.perform(get(meeting).with(auth(member))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.attendanceToken").doesNotExist());
        mvc.perform(post(attendance + "/check-in").with(auth(outsider)).contentType("application/json").content(scan))
                .andExpect(status().isForbidden());
        mvc.perform(post(attendance + "/check-in").with(auth(member)).contentType("application/json")
                .content(json.writeValueAsString(Map.of("token", UUID.randomUUID().toString()))))
                .andExpect(status().isBadRequest());
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post(attendance + "/check-in").with(auth(member)).contentType("application/json").content(scan))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.checkedInAt").exists());
        }
        mvc.perform(get(attendance).with(auth(member))).andExpect(status().isForbidden());
        mvc.perform(get(attendance).with(auth(owner))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].name").value("Meeting member"));

        jdbc.update("UPDATE meetings SET attendance_until=? WHERE id=?", LocalDateTime.of(2000, 1, 1, 0, 0), id);
        mvc.perform(post(attendance + "/check-in").with(auth(member)).contentType("application/json").content(scan))
                .andExpect(status().isConflict());
        mvc.perform(post(attendance + "/preview").with(auth(member)).contentType("application/json").content(scan))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.checkedInAt").exists());
        User lateMember = user(Role.WORKER, "Late member");
        jdbc.update("""
                INSERT INTO iam_memberships(user_id,tenant_id,role,status,work_role)
                VALUES(?,?,'ORG_MEMBER','ACTIVE','WORKER')
                """, lateMember.getId(), workspace);
        mvc.perform(post(attendance + "/preview").with(auth(lateMember)).contentType("application/json").content(scan))
                .andExpect(status().isConflict());
        mvc.perform(post(attendance + "/open").with(auth(owner)).contentType("application/json").content("{\"minutes\":15}"))
                .andExpect(status().isOk());
        mvc.perform(post(attendance + "/check-in").with(auth(member)).contentType("application/json").content(scan))
                .andExpect(status().isBadRequest());
        mvc.perform(post(attendance + "/close").with(auth(owner))).andExpect(status().isOk());
        mvc.perform(put(settings).with(auth(admin)).contentType("application/json").content("{\"enabled\":false}"))
                .andExpect(status().isOk());
        mvc.perform(get(base).with(auth(owner))).andExpect(status().isForbidden());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM meeting_attendance WHERE meeting_id=?", Integer.class, id));
    }

    private User user(Role role, String name) {
        return users.save(User.builder().username(UUID.randomUUID().toString()).passwordHash("unused")
                .fullName(name).role(role).build());
    }

    @Test
    void managerCanSaveIndividualAndDepartmentParticipantsWithoutDuplicates() throws Exception {
        var mvc = webAppContextSetup(context).apply(springSecurity()).build();
        User manager = user(Role.DIRECTOR, "Organizer");
        User departmentMember = user(Role.WORKER, "Accountant");
        User directMember = user(Role.WORKER, "Engineer");
        User unselected = user(Role.WORKER, "Observer");
        User expired = user(Role.WORKER, "Former accountant");
        User outsider = user(Role.WORKER, "Outsider");
        Long workspace = workspaces.createWithoutLogo(manager.getId(), new CreateWorkspaceRequest(
                "Participant workspace", "ORGANIZATION", null, null, List.of("MEETINGS", "DEPARTMENTS"))).id();
        jdbc.update("INSERT INTO org_departments(tenant_id,code,name,is_active) VALUES(?,'FIN','Finance',TRUE)", workspace);
        Long department = jdbc.queryForObject("SELECT id FROM org_departments WHERE tenant_id=? AND code='FIN'", Long.class, workspace);
        for (User member : List.of(departmentMember, directMember, unselected, expired)) {
            jdbc.update("""
                    INSERT INTO iam_memberships(user_id,tenant_id,role,status,work_role,department_id,expires_at)
                    VALUES(?,?,'ORG_MEMBER','ACTIVE','WORKER',?,?)
                    """, member.getId(), workspace, List.of(departmentMember, expired).contains(member) ? department : null,
                    member.equals(expired) ? java.time.LocalDate.of(2000, 1, 1) : null);
        }

        String base = "/api/v1/workspaces/" + workspace + "/meetings";
        mvc.perform(get(base + "/participant-options").with(auth(unselected))).andExpect(status().isForbidden());
        mvc.perform(get(base + "/participant-options").with(auth(manager))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.departments[0].id").value(department))
                .andExpect(jsonPath("$.data.members.length()").value(4));

        var details = json.createObjectNode().put("title", "Planning").put("startsAt", "2026-11-13T02:00:00Z");
        details.putArray("participantIds").add(departmentMember.getId()).add(directMember.getId());
        details.putArray("participantDepartmentIds").add(department);
        var created = mvc.perform(post(base).with(auth(manager)).contentType("application/json").content(details.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.participants.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        long id = json.readTree(created).path("data").path("id").asLong();
        String meeting = base + "/" + id;
        mvc.perform(get(meeting).with(auth(manager))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.participants[0].id").value(departmentMember.getId()))
                .andExpect(jsonPath("$.data.participants[1].id").value(directMember.getId()));
        assertEquals(List.of(departmentMember.getId(), directMember.getId()), jdbc.queryForList("""
                SELECT user_id FROM app_notifications WHERE tenant_id=? AND event_key=? ORDER BY user_id
                """, Long.class, workspace, "meeting-created:" + id));

        details.remove("participantDepartmentIds");
        details.putArray("participantIds").add(outsider.getId());
        mvc.perform(put(meeting).with(auth(manager)).contentType("application/json").content(details.toString()))
                .andExpect(status().isBadRequest());
        details.remove("participantIds");
        mvc.perform(put(meeting).with(auth(manager)).contentType("application/json").content(details.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.participants.length()").value(2));

        details.putArray("participantIds").add(directMember.getId()).add(unselected.getId());
        mvc.perform(put(meeting).with(auth(manager)).contentType("application/json").content(details.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.participants[0].id").value(directMember.getId()))
                .andExpect(jsonPath("$.data.participants[1].id").value(unselected.getId()));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM app_notifications WHERE tenant_id=? AND event_key=?",
                Integer.class, workspace, "meeting-created:" + id));

        details.putArray("participantIds");
        mvc.perform(put(meeting).with(auth(manager)).contentType("application/json").content(details.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.participants").isEmpty());
    }

    @Test
    void managerAssignsRecorderAndOnlyCurrentRecorderCanSaveMinutes() throws Exception {
        var mvc = webAppContextSetup(context).apply(springSecurity()).build();
        User manager = user(Role.DIRECTOR, "Meeting manager");
        User recorder = user(Role.WORKER, "Recorder");
        User speaker = user(Role.WORKER, "Speaker");
        User outsider = user(Role.WORKER, "Outsider");
        Long workspace = workspaces.createWithoutLogo(manager.getId(),
                new CreateWorkspaceRequest("Minutes workspace", "ORGANIZATION", null, null, List.of("MEETINGS"))).id();
        for (User member : List.of(recorder, speaker)) {
            jdbc.update("""
                    INSERT INTO iam_memberships(user_id,tenant_id,role,status,work_role)
                    VALUES(?,?,'ORG_MEMBER','ACTIVE','WORKER')
                    """, member.getId(), workspace);
        }
        String meetings = "/api/v1/workspaces/" + workspace + "/meetings";
        var created = mvc.perform(post(meetings).with(auth(manager)).contentType("application/json")
                        .content("{\"title\":\"Planning\",\"startsAt\":\"2026-11-13T02:00:00Z\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long id = json.readTree(created).path("data").path("id").asLong();
        String minutes = meetings + "/" + id + "/minutes";
        String assignment = json.writeValueAsString(Map.of("userId", recorder.getId()));
        mvc.perform(put(minutes + "/recorder").with(auth(speaker)).contentType("application/json").content(assignment))
                .andExpect(status().isForbidden());
        mvc.perform(put(minutes + "/recorder").with(auth(manager)).contentType("application/json")
                        .content(json.writeValueAsString(Map.of("userId", outsider.getId()))))
                .andExpect(status().isBadRequest());
        mvc.perform(put(minutes + "/recorder").with(auth(manager)).contentType("application/json").content(assignment))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.recorderName").value("Recorder"))
                .andExpect(jsonPath("$.data.revision").value(1)).andExpect(jsonPath("$.data.canEdit").value(false));
        mvc.perform(get(meetings).with(auth(recorder))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].minutesRecorderId").value(recorder.getId()));
        mvc.perform(get(minutes).with(auth(recorder))).andExpect(status().isOk()).andExpect(jsonPath("$.data.canEdit").value(true));
        mvc.perform(get(minutes).with(auth(speaker))).andExpect(status().isForbidden());

        var discussion = Map.of("topic", "Schedule", "speakerId", speaker.getId(),
                "discussion", "Requested a later deadline", "decision", "Move to Friday",
                "replies", List.of(Map.of("responderId", manager.getId(), "text", "Friday works"),
                        Map.of("responderId", recorder.getId(), "text", "I will update the calendar")));
        var general = Map.of("topic", "Budget", "discussion", "Reviewed current costs", "replies", List.of());
        String draft = json.writeValueAsString(Map.of("revision", 1, "entries", List.of(discussion, general)));
        mvc.perform(put(minutes).with(auth(manager)).contentType("application/json").content(draft))
                .andExpect(status().isForbidden());
        String invalid = json.writeValueAsString(Map.of("revision", 1, "entries",
                List.of(Map.of("topic", "Schedule", "speakerId", outsider.getId(), "discussion", "External"))));
        mvc.perform(put(minutes).with(auth(recorder)).contentType("application/json").content(invalid))
                .andExpect(status().isBadRequest());
        String outsiderReply = json.writeValueAsString(Map.of("revision", 1, "entries",
                List.of(Map.of("topic", "Schedule", "discussion", "External response", "replies",
                        List.of(Map.of("responderId", outsider.getId(), "text", "External"))))));
        mvc.perform(put(minutes).with(auth(recorder)).contentType("application/json").content(outsiderReply))
                .andExpect(status().isBadRequest());
        String blankReply = json.writeValueAsString(Map.of("revision", 1, "entries",
                List.of(Map.of("topic", "Schedule", "discussion", "External response", "replies",
                        List.of(Map.of("responderId", manager.getId(), "text", "   "))))));
        mvc.perform(put(minutes).with(auth(recorder)).contentType("application/json").content(blankReply))
                .andExpect(status().isBadRequest());
        String legacyDraft = json.writeValueAsString(Map.of("revision", 2, "entries",
                List.of(Map.of("topic", "Budget", "discussion", "Older client"))));
        mvc.perform(put(minutes).with(auth(recorder)).contentType("application/json").content(draft))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.revision").value(2));
        mvc.perform(put(minutes).with(auth(recorder)).contentType("application/json").content(draft))
                .andExpect(status().isConflict());
        mvc.perform(get(minutes).with(auth(manager))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.maxRepliesPerEntry").value(50))
                .andExpect(jsonPath("$.data.entries[0].speakerId").value(speaker.getId()))
                .andExpect(jsonPath("$.data.entries[0].decision").value("Move to Friday"))
                .andExpect(jsonPath("$.data.entries[0].replies[0].responderId").value(manager.getId()))
                .andExpect(jsonPath("$.data.entries[0].replies[0].text").value("Friday works"))
                .andExpect(jsonPath("$.data.entries[0].replies[1].responderId").value(recorder.getId()))
                .andExpect(jsonPath("$.data.entries[1].replies.length()").value(0))
                .andExpect(jsonPath("$.data.entries[1].topic").value("Budget"));
        mvc.perform(put(minutes).with(auth(recorder)).contentType("application/json").content(legacyDraft))
                .andExpect(status().isBadRequest());
        mvc.perform(put(minutes).with(auth(recorder)).contentType("application/json")
                        .content("{\"revision\":2,\"entries\":[]}"))
                .andExpect(status().isBadRequest());
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM meeting_minutes_replies WHERE meeting_id=?", Integer.class, id));

        mvc.perform(put(minutes + "/recorder").with(auth(manager)).contentType("application/json")
                        .content(json.writeValueAsString(Map.of("userId", speaker.getId(), "revision", 1))))
                .andExpect(status().isConflict());
        mvc.perform(put(minutes + "/recorder").with(auth(manager)).contentType("application/json")
                        .content(json.writeValueAsString(Map.of("userId", speaker.getId(), "revision", 2))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.revision").value(3))
                .andExpect(jsonPath("$.data.entries.length()").value(2));
        mvc.perform(put(minutes).with(auth(recorder)).contentType("application/json").content(draft))
                .andExpect(status().isForbidden());
        mvc.perform(get(minutes).with(auth(speaker))).andExpect(status().isOk()).andExpect(jsonPath("$.data.canEdit").value(true));
        jdbc.update("UPDATE iam_memberships SET status='INACTIVE' WHERE tenant_id=? AND user_id=?", workspace, recorder.getId());
        String revised = json.writeValueAsString(Map.of("revision", 3, "entries", List.of(general, discussion)));
        mvc.perform(put(minutes).with(auth(speaker)).contentType("application/json").content(revised))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.entries[0].replies.length()").value(0))
                .andExpect(jsonPath("$.data.entries[1].replies[1].responderId").value(recorder.getId()));
        mvc.perform(put(minutes).with(auth(speaker)).contentType("application/json")
                        .content("{\"revision\":4,\"entries\":[],\"clearEntries\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.entries.length()").value(0));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM meeting_minutes_replies WHERE meeting_id=?", Integer.class, id));
    }

    @Test
    void onlyCheckedInMembersCanCastOneVoteAndManagerCanClosePoll() throws Exception {
        var mvc = webAppContextSetup(context).apply(springSecurity()).build();
        User manager = user(Role.DIRECTOR, "Organizer");
        User voter = user(Role.WORKER, "Voter");
        User late = user(Role.WORKER, "Late voter");
        User outsider = user(Role.WORKER, "Outsider");
        long workspace = workspaces.createWithoutLogo(manager.getId(),
                new CreateWorkspaceRequest("Voting workspace", "ORGANIZATION", null, null, List.of("MEETINGS"))).id();
        for (User member : List.of(voter, late)) {
            jdbc.update("""
                    INSERT INTO iam_memberships(user_id,tenant_id,role,status,work_role)
                    VALUES(?,?,'ORG_MEMBER','ACTIVE','WORKER')
                    """, member.getId(), workspace);
        }
        String base = "/api/v1/workspaces/" + workspace + "/meetings";
        String created = mvc.perform(post(base).with(auth(manager)).contentType("application/json")
                        .content("{\"title\":\"Planning\",\"startsAt\":\"2026-11-14T02:00:00Z\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long meeting = json.readTree(created).path("data").path("id").asLong();
        String polls = base + "/" + meeting + "/polls";
        String question = "{\"question\":\"Approve the plan?\",\"options\":[\"Yes\",\"No\"]}";
        mvc.perform(post(polls).with(auth(voter)).contentType("application/json").content(question))
                .andExpect(status().isForbidden());
        String opened = mvc.perform(post(polls).with(auth(manager)).contentType("application/json").content(question))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long poll = json.readTree(opened).path("data").asLong();
        String pollPath = polls + "/" + poll;
        String yes = "{\"optionNumber\":1}";
        mvc.perform(post(pollPath + "/vote").with(auth(voter)).contentType("application/json").content(yes))
                .andExpect(status().isForbidden());
        mvc.perform(get(polls).with(auth(outsider))).andExpect(status().isForbidden());
        for (User member : List.of(voter, late)) {
            jdbc.update("INSERT INTO meeting_attendance(meeting_id,user_id,checked_in_at) VALUES(?,?,CURRENT_TIMESTAMP)",
                    meeting, member.getId());
        }
        mvc.perform(post(pollPath + "/vote").with(auth(voter)).contentType("application/json").content("{\"optionNumber\":99}"))
                .andExpect(status().isBadRequest());
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post(pollPath + "/vote").with(auth(voter)).contentType("application/json").content(yes))
                    .andExpect(status().isOk());
        }
        mvc.perform(post(pollPath + "/vote").with(auth(voter)).contentType("application/json").content("{\"optionNumber\":2}"))
                .andExpect(status().isConflict());
        mvc.perform(post(pollPath + "/close").with(auth(voter))).andExpect(status().isForbidden());
        mvc.perform(post(pollPath + "/close").with(auth(manager))).andExpect(status().isOk());
        mvc.perform(post(pollPath + "/vote").with(auth(late)).contentType("application/json").content(yes))
                .andExpect(status().isConflict());
        mvc.perform(get(polls).with(auth(voter))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.attended").value(true))
                .andExpect(jsonPath("$.data.items[0].closed").value(true))
                .andExpect(jsonPath("$.data.items[0].myOption").value(1))
                .andExpect(jsonPath("$.data.items[0].options[0].votes").value(1))
                .andExpect(jsonPath("$.data.items[0].options[1].votes").value(0));
    }

    private RequestPostProcessor auth(User user) {
        return authentication(new UsernamePasswordAuthenticationToken(user.getId(), null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole()))));
    }
}
