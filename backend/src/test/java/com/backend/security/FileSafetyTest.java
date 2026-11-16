package com.backend.security;

import com.backend.entity.*;
import com.backend.enums.*;
import com.backend.exception.ApiException;
import com.backend.repository.*;
import com.backend.service.FileService;
import com.backend.controller.FileController;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import java.nio.file.*;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class FileSafetyTest {
    @TempDir Path temp;
    JobFileRepository files;
    JobRepository jobs;
    UserRepository users;
    FileService service;
    Path root;

    @BeforeEach void setup() throws Exception {
        files = mock(JobFileRepository.class); jobs = mock(JobRepository.class); users = mock(UserRepository.class);
        service = new FileService(files, jobs, mock(WorkRequestRepository.class), users, mock(com.backend.service.TenantAccessService.class));
        root = Files.createDirectories(temp.resolve("uploads"));
        ReflectionTestUtils.setField(service, "uploadDir", root.toString());
        ReflectionTestUtils.setField(service, "baseUrl", "/files");
        TenantContextHolder.setTenantId(1L);
    }
    @AfterEach void clear() { TenantContextHolder.clear(); }

    @Test void assignedMemberCanUploadAndOtherMembersCannot() throws Exception {
        when(jobs.findByIdAndTenantId(10L, 1L)).thenReturn(Optional.of(Job.builder().id(10L).assignedTo(7L).build()));
        when(users.findById(anyLong())).thenAnswer(invocation -> Optional.of(User.builder().id(invocation.getArgument(0)).role(Role.MEMBER).build()));
        when(files.save(any(JobFile.class))).thenAnswer(invocation -> { JobFile file = invocation.getArgument(0); file.setId(20L); return file; });
        var file = new MockMultipartFile("file", "../Монгол тайлан.pdf", "application/pdf", new byte[]{1,2,3});
        assertEquals(403, assertThrows(ApiException.class, () -> service.upload(10L, file, 8L)).getStatus());
        var uploaded = service.upload(10L, file, 7L);
        assertEquals("Монгол тайлан.pdf", uploaded.getOriginalFileName());
        try (var paths = Files.list(root)) { assertEquals(1, paths.count()); }
    }

    @Test void missingFilesAndPathsOutsideUploadRootReturn404() throws Exception {
        Path outside = Files.writeString(temp.resolve("outside.pdf"), "private");
        JobFile file = JobFile.builder().filePath(outside.toString()).build();
        when(files.findByIdAndTenantId(1L, 1L)).thenReturn(Optional.of(file));
        assertEquals(404, assertThrows(ApiException.class, () -> service.download(1L)).getStatus());
        file.setFilePath(root.resolve("missing.pdf").toString());
        assertEquals(404, assertThrows(ApiException.class, () -> service.download(1L)).getStatus());
        assertEquals(404, assertThrows(ApiException.class, () -> service.listByJob(999L)).getStatus());
    }

    @Test void failedUploadClosesItsStreamAndRemovesPartialFile() throws Exception {
        when(jobs.findByIdAndTenantId(10L, 1L)).thenReturn(Optional.of(Job.builder().id(10L).assignedTo(7L).build()));
        when(users.findById(7L)).thenReturn(Optional.of(User.builder().id(7L).role(Role.MEMBER).build()));
        boolean[] closed = {false};
        var stream = new java.io.InputStream() {
            int reads;
            @Override public int read() throws java.io.IOException {
                if (reads++ == 0) return 1;
                throw new java.io.IOException("Interrupted upload");
            }
            @Override public void close() { closed[0] = true; }
        };
        var file = mock(org.springframework.web.multipart.MultipartFile.class);
        when(file.getOriginalFilename()).thenReturn("report.pdf");
        when(file.getContentType()).thenReturn("application/pdf");
        when(file.getInputStream()).thenReturn(stream);
        assertThrows(java.io.IOException.class, () -> service.upload(10L, file, 7L));
        assertTrue(closed[0], "Upload input stream must close on failure");
        try (var paths = Files.list(root)) { assertEquals(0, paths.count(), "Partial upload must be removed"); }
        verify(files, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"xls", "xlsx", "XLSX", "csv", "ppt", "pptx", "txt"})
    void officeAttachmentsCanBeUploadedAndDownloaded(String extension) throws Exception {
        when(jobs.findByIdAndTenantId(10L, 1L)).thenReturn(Optional.of(Job.builder().id(10L).assignedTo(7L).build()));
        when(users.findById(7L)).thenReturn(Optional.of(User.builder().id(7L).role(Role.MEMBER).build()));
        when(files.save(any(JobFile.class))).thenAnswer(invocation -> {
            JobFile saved = invocation.getArgument(0);
            saved.setId(20L);
            when(files.findByIdAndTenantId(20L, 1L)).thenReturn(Optional.of(saved));
            return saved;
        });
        byte[] bytes = new byte[]{1, 2, 3, 4};
        String name = "Монгол тайлан." + extension;
        var uploaded = service.upload(10L, new MockMultipartFile("file", name, "application/octet-stream", bytes), 7L);
        assertEquals(name, uploaded.getOriginalFileName());
        assertEquals(extension.toLowerCase(java.util.Locale.ROOT), uploaded.getFileExtension());
        assertEquals("OTHER", uploaded.getFileCategory());
        assertArrayEquals(bytes, service.download(uploaded.getId()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"program.exe", "script.js", "without-extension"})
    void unsupportedAttachmentsRemainRejected(String name) {
        when(jobs.findByIdAndTenantId(10L, 1L)).thenReturn(Optional.of(Job.builder().id(10L).assignedTo(7L).build()));
        when(users.findById(7L)).thenReturn(Optional.of(User.builder().id(7L).role(Role.MEMBER).build()));
        var file = new MockMultipartFile("file", name, "application/octet-stream", new byte[]{1});
        assertThrows(ApiException.class, () -> service.upload(10L, file, 7L));
        verify(files, never()).save(any());
    }

    @Test void unicodeDownloadFilenameIsEncodedAndInvalidMimeFallsBack() throws Exception {
        FileService service = mock(FileService.class);
        when(service.meta(1L)).thenReturn(JobFile.builder().originalFileName("Монгол \"тайлан\"\r\n.pdf").mimeType("invalid mime").build());
        when(service.download(1L)).thenReturn(new byte[]{1,2,3});
        var response = new FileController(service).download(1L);
        String disposition = response.getHeaders().getFirst("Content-Disposition");
        assertNotNull(disposition); assertTrue(disposition.contains("filename*="));
        assertFalse(disposition.contains("\r")); assertFalse(disposition.contains("\n"));
        assertEquals("application/octet-stream", response.getHeaders().getContentType().toString());
    }
}
