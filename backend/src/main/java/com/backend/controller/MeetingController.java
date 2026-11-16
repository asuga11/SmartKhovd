package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.MeetingDtos.*;
import com.backend.exception.ApiException;
import com.backend.security.AuthUtils;
import com.backend.service.MeetingService;
import com.backend.service.MeetingPollService;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping({"/api/v1/workspaces/{workspaceId}/meetings", "/api/workspaces/{workspaceId}/meetings"})
public class MeetingController {
    private final MeetingService meetings;
    private final MeetingPollService polls;

    @GetMapping("/{id}/polls")
    public ApiResponse<MeetingPollService.Polls> polls(@PathVariable Long workspaceId, @PathVariable Long id) {
        return ApiResponse.ok(polls.list(AuthUtils.currentUserId(), workspaceId, id));
    }

    @PostMapping("/{id}/polls")
    public ApiResponse<Long> openPoll(@PathVariable Long workspaceId, @PathVariable Long id,
            @Valid @RequestBody MeetingPollService.CreatePoll request) {
        return ApiResponse.ok(polls.open(AuthUtils.currentUserId(), workspaceId, id, request));
    }

    @PostMapping("/{id}/polls/{pollId}/close")
    public ApiResponse<Void> closePoll(@PathVariable Long workspaceId, @PathVariable Long id, @PathVariable Long pollId) {
        polls.close(AuthUtils.currentUserId(), workspaceId, id, pollId);
        return ApiResponse.ok(null);
    }

    @PostMapping("/{id}/polls/{pollId}/vote")
    public ApiResponse<Void> vote(@PathVariable Long workspaceId, @PathVariable Long id, @PathVariable Long pollId,
            @Valid @RequestBody MeetingPollService.Vote request) {
        polls.vote(AuthUtils.currentUserId(), workspaceId, id, pollId, request.optionNumber());
        return ApiResponse.ok(null);
    }

    @GetMapping
    public ApiResponse<List<Meeting>> list(@PathVariable Long workspaceId) {
        return ApiResponse.ok(meetings.list(AuthUtils.currentUserId(), workspaceId));
    }

    @GetMapping("/participant-options")
    public ApiResponse<ParticipantOptions> participantOptions(@PathVariable Long workspaceId) {
        return ApiResponse.ok(meetings.participantOptions(AuthUtils.currentUserId(), workspaceId));
    }

    @GetMapping("/{id}")
    public ApiResponse<Meeting> get(@PathVariable Long workspaceId, @PathVariable Long id) {
        return ApiResponse.ok(meetings.get(AuthUtils.currentUserId(), workspaceId, id));
    }

    @PostMapping
    public ApiResponse<Meeting> create(@PathVariable Long workspaceId, @Valid @RequestBody Details details) {
        return ApiResponse.ok(meetings.create(AuthUtils.currentUserId(), workspaceId, details));
    }

    @PutMapping("/{id}")
    public ApiResponse<Meeting> update(@PathVariable Long workspaceId, @PathVariable Long id, @Valid @RequestBody Details details) {
        return ApiResponse.ok(meetings.update(AuthUtils.currentUserId(), workspaceId, id, details));
    }

    @GetMapping("/{id}/minutes")
    public ApiResponse<Minutes> minutes(@PathVariable Long workspaceId, @PathVariable Long id) {
        return ApiResponse.ok(meetings.minutes(AuthUtils.currentUserId(), workspaceId, id));
    }

    @PutMapping("/{id}/minutes/recorder")
    public ApiResponse<Minutes> assignRecorder(@PathVariable Long workspaceId, @PathVariable Long id,
            @Valid @RequestBody RecorderAssignment assignment) {
        return ApiResponse.ok(meetings.assignRecorder(AuthUtils.currentUserId(), workspaceId, id, assignment));
    }

    @PutMapping("/{id}/minutes")
    public ApiResponse<Minutes> saveMinutes(@PathVariable Long workspaceId, @PathVariable Long id,
            @Valid @RequestBody SaveMinutes request) {
        return ApiResponse.ok(meetings.saveMinutes(AuthUtils.currentUserId(), workspaceId, id, request));
    }

    @PostMapping("/{id}/attendance/open")
    public ApiResponse<Meeting> openAttendance(@PathVariable Long workspaceId, @PathVariable Long id,
            @Valid @RequestBody AttendanceWindow window) {
        return ApiResponse.ok(meetings.openAttendance(AuthUtils.currentUserId(), workspaceId, id, window.minutes()));
    }

    @PostMapping("/{id}/attendance/close")
    public ApiResponse<Meeting> closeAttendance(@PathVariable Long workspaceId, @PathVariable Long id) {
        return ApiResponse.ok(meetings.closeAttendance(AuthUtils.currentUserId(), workspaceId, id));
    }

    @GetMapping("/{id}/attendance")
    public ApiResponse<List<Attendance>> attendance(@PathVariable Long workspaceId, @PathVariable Long id) {
        return ApiResponse.ok(meetings.attendance(AuthUtils.currentUserId(), workspaceId, id));
    }

    @PostMapping("/{id}/attendance/check-in")
    public ApiResponse<Meeting> checkIn(@PathVariable Long workspaceId, @PathVariable Long id, @Valid @RequestBody CheckIn scan) {
        return ApiResponse.ok(meetings.checkIn(AuthUtils.currentUserId(), workspaceId, id, scan.token()));
    }

    @PostMapping("/{id}/attendance/preview")
    public ApiResponse<Meeting> previewCheckIn(@PathVariable Long workspaceId, @PathVariable Long id, @Valid @RequestBody CheckIn scan) {
        return ApiResponse.ok(meetings.previewCheckIn(AuthUtils.currentUserId(), workspaceId, id, scan.token()));
    }

    @GetMapping(value = "/{id}/attendance/qr", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> qr(@PathVariable Long workspaceId, @PathVariable Long id, @RequestParam String origin)
            throws WriterException, IOException {
        String token = meetings.qrToken(AuthUtils.currentUserId(), workspaceId, id);
        String link = appOrigin(origin) + "/app.html#erp/meetings/" + workspaceId + "/" + id + "/" + token;
        var matrix = new QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, 360, 360);
        var image = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(matrix, "PNG", image);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.IMAGE_PNG).body(image.toByteArray());
    }

    private static String appOrigin(String origin) {
        try {
            URI uri = URI.create(origin);
            if (origin.length() <= 300 && ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme()))
                    && uri.getHost() != null && uri.getUserInfo() == null && "".equals(uri.getRawPath())
                    && uri.getRawQuery() == null && uri.getRawFragment() == null) return origin;
        } catch (IllegalArgumentException ignored) {
            // Invalid origin syntax uses the same response as an unsupported origin.
        }
        throw new ApiException(400, "Аппын хаяг буруу байна.");
    }
}
