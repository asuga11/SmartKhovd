package com.backend.service;

import com.backend.dto.WorkspaceDtos.CreateWorkspaceRequest;
import com.backend.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class WorkspaceLogoSafetyTest {
    @TempDir Path root;

    private WorkspaceService service() {
        var service = new WorkspaceService(mock(JdbcTemplate.class), mock(ModuleCatalogService.class), mock(AuditLogService.class));
        ReflectionTestUtils.setField(service, "workspaceUploadDir", root.toString());
        return service;
    }

    @Test void rolledBackWorkspaceCreationRemovesItsLogo() throws Exception {
        TransactionSynchronizationManager.initSynchronization();
        try {
            service().create(1L, new CreateWorkspaceRequest("Test organization", "ORGANIZATION", "test", null),
                    new MockMultipartFile("logo", "logo.png", "image/png", new byte[]{1, 2, 3}));
            try (var files = Files.list(root)) { assertEquals(1, files.count()); }
            for (var sync : TransactionSynchronizationManager.getSynchronizations()) {
                sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            }
            try (var files = Files.list(root)) { assertEquals(0, files.count()); }
        } finally { TransactionSynchronizationManager.clearSynchronization(); }
    }

    @Test void directoriesWithLogoNamesReturn404() throws Exception {
        String name = "00000000-0000-0000-0000-000000000001.png";
        Files.createDirectory(root.resolve(name));
        assertEquals(404, assertThrows(ApiException.class, () -> service().readLogo(name)).getStatus());
    }
}
