package com.barilog.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Scheduled task that generates preventive maintenance work orders when recurring schedules become due.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PreventiveMaintenanceSchedulerJob {

    private final PreventiveMaintenanceService preventiveMaintenanceService;

    @Scheduled(cron = "0 5 0 * * *")
    public void runDailyWorkOrderGeneration() {
        int created = preventiveMaintenanceService.generateDueWorkOrders(LocalDate.now());
        if (created > 0) {
            log.info("Generated {} preventive maintenance work order(s)", created);
        }
    }
}
