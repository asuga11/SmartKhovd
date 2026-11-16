package com.backend.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public class OrganizationOverviewDtos {
    public record Member(Long id, String fullName, String role, String position,
                         Long departmentId, String departmentName) {}
    public record Job(Long id, String jobCode, String title, String status, Boolean isConfirmed,
                      Long assignedToId, String assignedToName, LocalDate dueDate, LocalDateTime createdAt,
                      Long orgDepartmentId, String orgDepartmentName) {}
    public record Request(Long id, String requestCode, String title, String description, String status,
                          String requestedByName, LocalDateTime createdAt,
                          Long orgDepartmentId, String orgDepartmentName) {}
    public record Overview(List<OrganizationDepartmentDtos.Response> departments,
                           List<Member> members, List<Job> jobs, List<Request> requests) {}
}
