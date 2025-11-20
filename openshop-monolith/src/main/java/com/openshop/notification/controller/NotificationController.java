package com.openshop.notification.controller;


import com.openshop.notification.model.Notification;
import com.openshop.notification.service.NotificationService;
import com.openshop.user.jwt.SecurityUtils;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /**
     * Send notification (POST /api/notifications)
     * Returns 201 Created with Location header
     */
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Notification> send(@RequestBody Map<String, Object> payload) {
        Long userId = Long.valueOf(payload.get("userId").toString());
        String message = payload.get("message").toString();
        String type = payload.getOrDefault("type", "IN_APP").toString();
        Notification notification = notificationService.sendNotification(userId, message, type);
        
        return ResponseEntity.created(
            ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(notification.getId())
                .toUri()
        ).body(notification);
    }

    /**
     * Get user notifications (GET /api/notifications)
     * Returns 200 OK
     */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<Notification>> getUserNotifications() {
        Long userId = SecurityUtils.getCurrentUserId();
        List<Notification> notifications = notificationService.getNotificationsByUser(userId);
        return ResponseEntity.ok(notifications);
    }
}
