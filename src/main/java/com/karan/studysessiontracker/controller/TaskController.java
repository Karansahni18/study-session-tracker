package com.karan.studysessiontracker.controller;

import com.karan.studysessiontracker.dto.request.ReorderRequest;
import com.karan.studysessiontracker.dto.request.TaskRequest;
import com.karan.studysessiontracker.dto.response.TaskResponse;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.security.CurrentUser;
import com.karan.studysessiontracker.service.TaskService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @GetMapping
    public ResponseEntity<List<TaskResponse>> list(@CurrentUser User user) {
        return ResponseEntity.ok(taskService.list(user));
    }

    @PostMapping
    public ResponseEntity<TaskResponse> create(@CurrentUser User user, @Valid @RequestBody TaskRequest request) {
        return ResponseEntity.ok(taskService.create(user, request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<TaskResponse> update(@CurrentUser User user, @PathVariable Long id,
                                               @Valid @RequestBody TaskRequest request) {
        return ResponseEntity.ok(taskService.update(user, id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@CurrentUser User user, @PathVariable Long id) {
        taskService.delete(user, id);
        return ResponseEntity.noContent().build();
    }

    /** Tick the task for today. */
    @PostMapping("/{id}/done")
    public ResponseEntity<TaskResponse> markDone(@CurrentUser User user, @PathVariable Long id) {
        return ResponseEntity.ok(taskService.setDone(user, id, true));
    }

    /** Untick the task. */
    @DeleteMapping("/{id}/done")
    public ResponseEntity<TaskResponse> markNotDone(@CurrentUser User user, @PathVariable Long id) {
        return ResponseEntity.ok(taskService.setDone(user, id, false));
    }

    @PutMapping("/order")
    public ResponseEntity<Void> reorder(@CurrentUser User user, @Valid @RequestBody ReorderRequest request) {
        taskService.reorder(user, request.ids());
        return ResponseEntity.noContent().build();
    }
}
