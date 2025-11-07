package com.openshop.notificationservice.controller;


import com.openshop.notificationservice.model.Notification;
import com.openshop.notificationservice.service.NotificationService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @PostMapping("/send")
    public Notification send(@RequestBody Map<String, Object> payload) {
        Long userId = Long.valueOf(payload.get("userId").toString());
        String message = payload.get("message").toString();
        String type = payload.getOrDefault("type", "IN_APP").toString();
        return notificationService.sendNotification(userId, message, type);
    }

    @GetMapping
    public List<Notification> getUserNotifications(@RequestHeader("X-User-Id") Long userId) {
        return notificationService.getNotificationsByUser(userId);
    }
}
