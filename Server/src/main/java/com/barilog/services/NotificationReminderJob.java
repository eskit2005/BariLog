package com.barilog.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Scheduled job for Feature 18 (Smart Notifications & Reminders) and
 * Feature 10 (automatic escalation of overdue critical maintenance complaints).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationReminderJob {

    private final NotificationService notificationService;
    private final MaintenanceTicketService maintenanceTicketService;

    @Scheduled(fixedDelay = 300_000)
    public void runSmartRemindersAndSlaChecks() {
        int escalated = maintenanceTicketService.autoEscalateOverdueCriticalTickets();
        int reminders = notificationService.generateSmartReminders(LocalDate.now());
        if (escalated > 0 || reminders > 0) {
            log.info("SLA escalation & smart reminders run: escalated={}, reminders={}", escalated, reminders);
        }
    }
}
