package com.backend.service;

import com.backend.dto.FileDtos.*;
import com.backend.entity.JobFile;
import com.backend.enums.FileCategory;
import com.backend.exception.ApiException;
import com.backend.repository.*;
import com.backend.security.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import com.backend.entity.Job;
import com.backend.enums.Role;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class FileService {

    private final JobFileRepository repo;
    private final JobRepository jobRepo;
    private final WorkRequestRepository requestRepo;
    private final UserRepository userRepo;
    private final TenantAccessService access;

    @Value("${app.upload.dir}") private String uploadDir;
    @Value("${app.upload.base-url}") private String baseUrl;

    private static final Set<String> ALLOWED_EXT = Set.of(
            "jpg","jpeg","png","gif","webp","pdf","doc","docx",
            "xls","xlsx","csv","ppt","pptx","txt"
    );

    @Transactional
    public Res upload(Long jobId, MultipartFile file, Long actorId) throws IOException {
        Job job = jobRepo.findByIdAndTenantId(jobId, TenantContextHolder.requireTenantId())
                .orElseThrow(() -> new ApiException(404, "Job not found"));
        if (job.getStatus() == com.backend.enums.JobStatus.CANCELLED)
            throw new ApiException(409, "Цуцалсан ажилд файл хавсаргах боломжгүй.");
        var actor = userRepo.findById(actorId).orElseThrow(() -> new ApiException(403, "FORBIDDEN"));
        String workRole = access.workRole(actorId, TenantContextHolder.requireTenantId());
        boolean manager = actor.getRole() == Role.ADMIN || "DIRECTOR".equals(workRole) || "SUPPORTER".equals(workRole);
        boolean publicMember = Boolean.TRUE.equals(job.getIsPublic()) && workRole != null;
        if (!manager && !publicMember && !Objects.equals(job.getAssignedTo(), actorId))
            throw new ApiException(403, "Only the assigned member can upload files");
        return uploadTo(jobId, null, file, actorId);
    }

    @Transactional
    public Res uploadForRequest(Long requestId, MultipartFile file, Long actorId) throws IOException {
        if (requestRepo.findByIdAndTenantId(requestId, TenantContextHolder.requireTenantId()).isEmpty())
            throw new ApiException(404, "Request not found");
        return uploadTo(null, requestId, file, actorId);
    }

    private Res uploadTo(Long jobId, Long requestId, MultipartFile file, Long actorId) throws IOException {
        if (file == null || file.isEmpty()) throw new ApiException("File is empty");

        String ext = extOf(file.getOriginalFilename());
        if (!ALLOWED_EXT.contains(ext))
            throw new ApiException("File type not allowed: " + ext);

        FileCategory cat = categorize(file.getContentType(), ext);

        Path dir = Paths.get(uploadDir);
        Files.createDirectories(dir);

        String stored = UUID.randomUUID() + "." + ext;
        Path dest = dir.resolve(stored);
        try (var input = file.getInputStream()) {
            Files.copy(input, dest);
        } catch (IOException error) {
            try { Files.deleteIfExists(dest); }
            catch (IOException cleanupError) { error.addSuppressed(cleanupError); }
            throw error;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        try { Files.deleteIfExists(dest); }
                        catch (IOException e) { log.warn("Could not remove rolled-back upload {}", stored); }
                    }
                }
            });
        }

        JobFile jf = JobFile.builder()
                .tenantId(TenantContextHolder.requireTenantId())
                .jobId(jobId).requestId(requestId).fileCategory(cat)
                .originalFileName(file.getOriginalFilename().replace('\\', '/').replaceAll("[\\r\\n]", "_").replaceAll("^.*/", ""))
                .storedFileName(stored)
                .filePath(dest.toString())
                .fileUrl(baseUrl + "/" + stored)
                .fileExtension(ext)
                .mimeType(file.getContentType() == null ? "application/octet-stream" : file.getContentType())
                .fileSize(file.getSize())
                .uploadedBy(actorId)
                .build();
        return toRes(repo.save(jf));
    }

    public List<Res> listByJob(Long jobId) {
        if (jobRepo.findByIdAndTenantId(jobId, TenantContextHolder.requireTenantId()).isEmpty())
            throw new ApiException(404, "Job not found");
        return toResponses(repo.findByJobIdAndTenantId(jobId, TenantContextHolder.requireTenantId()));
    }

    public List<Res> listByRequest(Long requestId) {
        Long tenantId = TenantContextHolder.requireTenantId();
        if (requestRepo.findByIdAndTenantId(requestId, tenantId).isEmpty())
            throw new ApiException(404, "Request not found");
        return toResponses(repo.findByRequestIdAndTenantId(requestId, tenantId));
    }

    public Map<Long, List<Res>> forRequests(List<Long> requestIds) {
        if (requestIds.isEmpty()) return Map.of();
        Long tenantId = TenantContextHolder.requireTenantId();
        Map<Long, List<Res>> grouped = new HashMap<>();
        for (int i=0; i<requestIds.size(); i+=500) {
            var files = repo.findByTenantIdAndRequestIdInOrderByIdAsc(tenantId, requestIds.subList(i, Math.min(i+500, requestIds.size())));
            for (Res file : toResponses(files)) grouped.computeIfAbsent(file.getRequestId(), ignored -> new ArrayList<>()).add(file);
        }
        return grouped;
    }

    private List<Res> toResponses(List<JobFile> files) {
        List<Long> ids = files.stream().map(JobFile::getUploadedBy).filter(Objects::nonNull).distinct().toList();
        Map<Long, com.backend.entity.User> users = new HashMap<>();
        for (int i=0; i<ids.size(); i+=500) userRepo.findAllById(ids.subList(i,Math.min(i+500,ids.size()))).forEach(user -> users.put(user.getId(),user));
        return files.stream().map(file -> toRes(file, users.get(file.getUploadedBy()))).toList();
    }

    public byte[] download(Long id) throws IOException {
        JobFile jf = repo.findByIdAndTenantId(id, TenantContextHolder.requireTenantId())
                .orElseThrow(() -> new ApiException(404, "File not found"));
        Path root = Paths.get(uploadDir).toAbsolutePath().normalize();
        Path path = Paths.get(jf.getFilePath()).toAbsolutePath().normalize();
        if (!path.startsWith(root) || !Files.isRegularFile(path)) throw new ApiException(404, "File not found");
        if (!path.toRealPath().startsWith(root.toRealPath())) throw new ApiException(404, "File not found");
        return Files.readAllBytes(path);
    }

    public JobFile meta(Long id) {
        return repo.findByIdAndTenantId(id, TenantContextHolder.requireTenantId())
                .orElseThrow(() -> new ApiException(404, "File not found"));
    }

    private String extOf(String name) {
        if (name == null) return "";
        int i = name.lastIndexOf('.');
        return i < 0 ? "" : name.substring(i + 1).toLowerCase(Locale.ROOT);
    }

    private FileCategory categorize(String mime, String ext) {
        if (mime != null && mime.startsWith("image/")) return FileCategory.IMAGE;
        if ("pdf".equals(ext)) return FileCategory.PDF;
        if (ext.equals("doc") || ext.equals("docx")) return FileCategory.DOC;
        return FileCategory.OTHER;
    }

    private Res toRes(JobFile f) {
        var u = userRepo.findById(f.getUploadedBy()).orElse(null);
        return toRes(f, u);
    }

    private Res toRes(JobFile f, com.backend.entity.User u) {
        return Res.builder()
                .id(f.getId()).jobId(f.getJobId()).requestId(f.getRequestId())
                .fileCategory(f.getFileCategory().name())
                .originalFileName(f.getOriginalFileName())
                .fileExtension(f.getFileExtension())
                .mimeType(f.getMimeType()).fileSize(f.getFileSize())
                .fileUrl(f.getFileUrl())
                .uploadedByName(u == null ? null : u.getFullName())
                .createdAt(f.getCreatedAt())
                .build();
    }
}
