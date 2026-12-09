package com.warrantyguard.service;

import com.warrantyguard.entity.Enums.CaseStatus;
import com.warrantyguard.entity.InvestigationCase;
import com.warrantyguard.repository.InvestigationCaseRepository;
import com.warrantyguard.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/** Every morning: warns assignees about cases that are overdue or due within 2 days. */
@Component
@RequiredArgsConstructor
public class DeadlineReminderJob {
    private final InvestigationCaseRepository cases;
    private final NotificationRepository notificationRepo;
    private final NotificationService notifications;

    @Scheduled(cron = "0 0 8 * * *")
    public void remind() {
        LocalDate today = LocalDate.now();
        for (InvestigationCase c : cases.findByStatusNotAndDueDateLessThanEqual(CaseStatus.CLOSED, today.plusDays(2))) {
            if (c.getAssignedTo() == null) continue;
            String msg = "Case " + c.getCaseNumber() + (c.getDueDate().isBefore(today) ? " is OVERDUE (due " : " is due soon (") + c.getDueDate() + ")";
            // the date is part of the text, so the same reminder is not repeated twice on the same day
            if (!notificationRepo.existsByUserIdAndTypeAndMessage(c.getAssignedTo().getId(), "DEADLINE", msg + " [" + today + "]"))
                notifications.notifyUser(c.getAssignedTo(), "DEADLINE", msg + " [" + today + "]", "/cases/" + c.getId());
        }
    }
}
