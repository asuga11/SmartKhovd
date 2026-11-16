package com.backend.service;

import com.backend.exception.ApiException;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class MeetingPollService {
    private final JdbcTemplate jdbc;
    private final MeetingService meetings;

    public record CreatePoll(@NotBlank @Size(max = 300) String question,
                             @NotNull @Size(min = 2, max = 10) List<@NotBlank @Size(max = 150) String> options) {}
    public record Vote(@NotNull @Positive Integer optionNumber) {}
    public record Option(int number, String label, long votes) {}
    public record Poll(long id, String question, boolean closed, Integer myOption, List<Option> options) {}
    public record Polls(boolean attended, List<Poll> items) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Polls list(Long actor, Long workspace, Long meeting) {
        meetings.get(actor, workspace, meeting);
        boolean attended = attended(actor, meeting);
        var rows = jdbc.query("""
                SELECT p.id,p.question,p.closed,own.option_number AS my_option,o.option_number,o.label,COUNT(v.user_id) AS votes
                FROM meeting_polls p
                JOIN meeting_poll_options o ON o.poll_id=p.id
                LEFT JOIN meeting_poll_votes own ON own.poll_id=p.id AND own.user_id=?
                LEFT JOIN meeting_poll_votes v ON v.poll_id=o.poll_id AND v.option_number=o.option_number
                WHERE p.meeting_id=?
                GROUP BY p.id,p.question,p.closed,own.option_number,o.option_number,o.label
                ORDER BY p.id DESC,o.option_number
                """, rs -> {
            List<Poll> polls = new ArrayList<>();
            Poll current = null;
            while (rs.next()) {
                long id = rs.getLong("id");
                if (current == null || current.id() != id) {
                    current = new Poll(id, rs.getString("question"), rs.getBoolean("closed"),
                            rs.getObject("my_option", Integer.class), new ArrayList<>());
                    polls.add(current);
                }
                current.options().add(new Option(rs.getInt("option_number"), rs.getString("label"), rs.getLong("votes")));
            }
            return polls;
        }, actor, meeting);
        return new Polls(attended, rows);
    }

    @Transactional
    public long open(Long actor, Long workspace, Long meeting, CreatePoll request) {
        meetings.requireManager(actor, workspace);
        meetings.get(actor, workspace, meeting);
        var labels = request.options().stream().map(String::strip).toList();
        if (labels.stream().map(label -> label.toLowerCase(Locale.ROOT)).distinct().count() != labels.size()) {
            throw new ApiException(400, "Саналын сонголтууд ялгаатай байна.");
        }
        var key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("INSERT INTO meeting_polls(meeting_id,question) VALUES(?,?)",
                    Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, meeting);
            statement.setString(2, request.question().strip());
            return statement;
        }, key);
        long pollId = key.getKey().longValue();
        List<Object[]> options = new ArrayList<>();
        for (String label : labels) options.add(new Object[]{pollId, options.size() + 1, label});
        jdbc.batchUpdate("INSERT INTO meeting_poll_options(poll_id,option_number,label) VALUES(?,?,?)", options);
        return pollId;
    }

    @Transactional
    public void close(Long actor, Long workspace, Long meeting, Long poll) {
        meetings.requireManager(actor, workspace);
        lockPoll(workspace, meeting, poll);
        jdbc.update("UPDATE meeting_polls SET closed=TRUE WHERE id=?", poll);
    }

    @Transactional
    public void vote(Long actor, Long workspace, Long meeting, Long poll, int optionNumber) {
        meetings.requireMember(actor, workspace);
        boolean closed = lockPoll(workspace, meeting, poll);
        if (!attended(actor, meeting)) throw new ApiException(403, "Санал өгөхийн тулд QR-аар ирцээ бүртгүүлнэ үү.");
        Integer previous = jdbc.query("""
                SELECT option_number FROM meeting_poll_votes WHERE poll_id=? AND user_id=? FOR UPDATE
                """, rs -> rs.next() ? rs.getInt(1) : null, poll, actor);
        if (previous != null) {
            if (previous == optionNumber) return;
            throw new ApiException(409, "Та энэ санал хураалтад саналаа өгсөн байна.");
        }
        if (closed) throw new ApiException(409, "Санал хураалт хаагдсан байна.");
        if (jdbc.queryForObject("SELECT COUNT(*) FROM meeting_poll_options WHERE poll_id=? AND option_number=?",
                Integer.class, poll, optionNumber) == 0) {
            throw new ApiException(400, "Энэ санал хураалтын сонголтыг сонгоно уу.");
        }
        jdbc.update("INSERT INTO meeting_poll_votes(poll_id,user_id,option_number) VALUES(?,?,?)", poll, actor, optionNumber);
    }

    private boolean lockPoll(Long workspace, Long meeting, Long poll) {
        Boolean closed = jdbc.query("""
                SELECT p.closed FROM meeting_polls p JOIN meetings m ON m.id=p.meeting_id
                WHERE m.tenant_id=? AND m.id=? AND p.id=? FOR UPDATE
                """, rs -> rs.next() ? rs.getBoolean(1) : null, workspace, meeting, poll);
        if (closed == null) throw new ApiException(404, "Санал хураалт олдсонгүй.");
        return closed;
    }

    private boolean attended(Long actor, Long meeting) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM meeting_attendance WHERE meeting_id=? AND user_id=?",
                Integer.class, meeting, actor) > 0;
    }
}
