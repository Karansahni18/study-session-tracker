package com.karan.studysessiontracker.controller;

import com.karan.studysessiontracker.dto.request.UpdateRoleRequest;
import com.karan.studysessiontracker.dto.request.UpdateStatusRequest;
import com.karan.studysessiontracker.dto.response.AdminStatsResponse;
import com.karan.studysessiontracker.dto.response.AdminUserResponse;
import com.karan.studysessiontracker.dto.response.AuditLogResponse;
import com.karan.studysessiontracker.dto.response.PagedResponse;
import com.karan.studysessiontracker.entity.AuditLog;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.security.ClientInfo;
import com.karan.studysessiontracker.security.CurrentUser;
import com.karan.studysessiontracker.service.AdminService;
import com.karan.studysessiontracker.service.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin area. The whole /api/admin path requires the ADMIN role (SecurityConfig); the service adds the finer rules. */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;
    private final AuditService auditService;

    public AdminController(AdminService adminService, AuditService auditService) {
        this.adminService = adminService;
        this.auditService = auditService;
    }

    @GetMapping("/stats")
    public ResponseEntity<AdminStatsResponse> stats() {
        return ResponseEntity.ok(adminService.stats());
    }

    @GetMapping("/users")
    public ResponseEntity<PagedResponse<AdminUserResponse>> users(
            @CurrentUser User admin,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "id"));
        Page<User> users = adminService.listUsers(q, pageable);

        return ResponseEntity.ok(new PagedResponse<>(
                users.getContent().stream().map(user -> AdminUserResponse.from(user, admin)).toList(),
                users.getNumber(), users.getSize(), users.getTotalElements(), users.getTotalPages()));
    }

    @PatchMapping("/users/{id}/status")
    public ResponseEntity<AdminUserResponse> setStatus(@CurrentUser User admin, @PathVariable Long id,
                                                       @Valid @RequestBody UpdateStatusRequest request,
                                                       HttpServletRequest http) {
        User updated = adminService.setStatus(admin, id, request.status(), ClientInfo.from(http));
        return ResponseEntity.ok(AdminUserResponse.from(updated, admin));
    }

    @PatchMapping("/users/{id}/role")
    public ResponseEntity<AdminUserResponse> setRole(@CurrentUser User admin, @PathVariable Long id,
                                                     @Valid @RequestBody UpdateRoleRequest request,
                                                     HttpServletRequest http) {
        User updated = adminService.setRole(admin, id, request.role(), ClientInfo.from(http));
        return ResponseEntity.ok(AdminUserResponse.from(updated, admin));
    }

    @PostMapping("/users/{id}/logout")
    public ResponseEntity<Void> forceLogout(@CurrentUser User admin, @PathVariable Long id, HttpServletRequest http) {
        adminService.forceLogout(admin, id, ClientInfo.from(http));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/users/{id}")
    public ResponseEntity<Void> deleteUser(@CurrentUser User admin, @PathVariable Long id, HttpServletRequest http) {
        adminService.deleteUser(admin, id, ClientInfo.from(http));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/audit")
    public ResponseEntity<PagedResponse<AuditLogResponse>> audit(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {

        Page<AuditLog> entries = auditService.list(PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200)));

        return ResponseEntity.ok(new PagedResponse<>(
                entries.getContent().stream().map(AuditLogResponse::from).toList(),
                entries.getNumber(), entries.getSize(), entries.getTotalElements(), entries.getTotalPages()));
    }
}
