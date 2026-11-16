package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.FileDtos.Res;
import com.backend.entity.JobFile;
import com.backend.security.AuthUtils;
import com.backend.service.FileService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping({"/api/v1", "/api"})
@RequiredArgsConstructor
public class FileController {

    private final FileService service;

    // Ажилд файл хавсаргах (Worker/Supporter)
    @PostMapping("/jobs/{jobId}/files")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Res> upload(@PathVariable Long jobId,
                                   @RequestParam("file") MultipartFile file) throws IOException {
        return ApiResponse.ok(service.upload(jobId, file, AuthUtils.currentUserId()));
    }

    @PostMapping("/requests/{requestId}/files")
    @PreAuthorize("hasRole('ADMIN') or hasRole('WORKER') or hasRole('SUPPORTER') or hasRole('DIRECTOR')")
    public ApiResponse<Res> uploadForRequest(@PathVariable Long requestId,
                                             @RequestParam("file") MultipartFile file) throws IOException {
        return ApiResponse.ok(service.uploadForRequest(requestId, file, AuthUtils.currentUserId()));
    }

    @GetMapping("/jobs/{jobId}/files")
    public ApiResponse<List<Res>> list(@PathVariable Long jobId) {
        return ApiResponse.ok(service.listByJob(jobId));
    }

    @GetMapping("/requests/{requestId}/files")
    public ApiResponse<List<Res>> listByRequest(@PathVariable Long requestId) {
        return ApiResponse.ok(service.listByRequest(requestId));
    }

    @GetMapping("/files/{id}/download")
    public ResponseEntity<ByteArrayResource> download(@PathVariable Long id) throws IOException {
        JobFile f = service.meta(id);
        byte[] data = service.download(id);
        MediaType contentType;
        try { contentType = MediaType.parseMediaType(f.getMimeType() == null ? "application/octet-stream" : f.getMimeType()); }
        catch (InvalidMediaTypeException e) { contentType = MediaType.APPLICATION_OCTET_STREAM; }
        return ResponseEntity.ok()
                .contentType(contentType)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(f.getOriginalFileName().replaceAll("[\\r\\n]", "_"), java.nio.charset.StandardCharsets.UTF_8).build().toString())
                .body(new ByteArrayResource(data));
    }
}
