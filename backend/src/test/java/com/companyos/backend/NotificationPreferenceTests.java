package com.companyos.backend;

import com.companyos.backend.entity.Notification;
import com.companyos.backend.entity.User;
import com.companyos.backend.repository.NotificationRepository;
import com.companyos.backend.repository.UserRepository;
import com.companyos.backend.security.TenantContext;
import com.companyos.backend.service.NotificationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:notif_pref_test;DB_CLOSE_DELAY=-1;MODE=MySQL;NON_KEYWORDS=VALUE",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.show-sql=false",
    "spring.jpa.properties.hibernate.hbm2ddl.halt_on_error=true",
    "spring.mail.host=localhost",
    "spring.mail.username=test",
    "spring.mail.password=test",
    "jwt.secret=notif-pref-test-signing-key-not-for-production-at-least-32-chars"
})
class NotificationPreferenceTests {

    @Autowired
    NotificationService notificationService;

    @Autowired
    NotificationRepository notifications;

    @Autowired
    UserRepository users;

    private User user;

    @BeforeEach
    void setup() {
        notifications.deleteAll();
        users.deleteAll();
        User u = new User();
        u.setUsername("prefs@test.invalid");
        u.setRole("MEMBER");
        u.setOrganizationId(101L);
        u.setVerified(true);
        user = users.saveAndFlush(u);
        TenantContext.setTenantId(101L);
    }

    @AfterEach
    void cleanup() {
        TenantContext.clear();
    }

    private void sendAllTypes() {
        for (String type : List.of(
                "TASK_ASSIGNED",
                "DEADLINE_RISK",
                "PROJECT_UPDATE",
                "MATE_RECOMMENDATION",
                "APPROVAL_REQUIRED",
                "CUSTOM_UNKNOWN"
        )) {
            notificationService.sendNotification(user.getUserId(), type, "Title " + type, "Body", "TASK", 1L);
        }
    }

    private List<String> deliveredTypes() {
        return notifications.findByUserIdOrderByCreatedAtDesc(user.getUserId())
                .stream()
                .map(Notification::getType)
                .toList();
    }

    @Test
    void nullGettersReturnTrueAndDefaultsDeliverAllTypes() {
        User fresh = new User();
        fresh.setNotifyTaskReminders(null);
        fresh.setNotifyProjectUpdates(null);
        fresh.setNotifyMateInsights(null);
        fresh.setNotifyWeeklyDigest(null);
        assertTrue(fresh.getNotifyTaskReminders());
        assertTrue(fresh.getNotifyProjectUpdates());
        assertTrue(fresh.getNotifyMateInsights());
        assertTrue(fresh.getNotifyWeeklyDigest());

        sendAllTypes();
        assertEquals(6, deliveredTypes().size());
    }

    @Test
    void taskRemindersOffBlocksOnlyTaskAssignedAndDeadlineRisk() {
        user.setNotifyTaskReminders(false);
        users.saveAndFlush(user);

        sendAllTypes();
        List<String> types = deliveredTypes();
        assertFalse(types.contains("TASK_ASSIGNED"));
        assertFalse(types.contains("DEADLINE_RISK"));
        assertTrue(types.contains("PROJECT_UPDATE"));
        assertTrue(types.contains("MATE_RECOMMENDATION"));
        assertTrue(types.contains("APPROVAL_REQUIRED"));
        assertTrue(types.contains("CUSTOM_UNKNOWN"));
    }

    @Test
    void projectUpdatesOffBlocksOnlyProjectUpdate() {
        user.setNotifyProjectUpdates(false);
        users.saveAndFlush(user);

        sendAllTypes();
        List<String> types = deliveredTypes();
        assertFalse(types.contains("PROJECT_UPDATE"));
        assertTrue(types.contains("TASK_ASSIGNED"));
        assertTrue(types.contains("DEADLINE_RISK"));
        assertTrue(types.contains("MATE_RECOMMENDATION"));
        assertTrue(types.contains("APPROVAL_REQUIRED"));
    }

    @Test
    void mateInsightsOffBlocksOnlyMateRecommendation() {
        user.setNotifyMateInsights(false);
        users.saveAndFlush(user);

        sendAllTypes();
        List<String> types = deliveredTypes();
        assertFalse(types.contains("MATE_RECOMMENDATION"));
        assertTrue(types.contains("TASK_ASSIGNED"));
        assertTrue(types.contains("PROJECT_UPDATE"));
        assertTrue(types.contains("APPROVAL_REQUIRED"));
    }

    @Test
    void weeklyDigestOffBlocksNothingAndAllOffStillDeliversApprovalRequiredAndUnknown() {
        user.setNotifyTaskReminders(false);
        user.setNotifyProjectUpdates(false);
        user.setNotifyMateInsights(false);
        user.setNotifyWeeklyDigest(false);
        users.saveAndFlush(user);

        sendAllTypes();
        List<String> types = deliveredTypes();
        assertEquals(2, types.size());
        assertTrue(types.contains("APPROVAL_REQUIRED"));
        assertTrue(types.contains("CUSTOM_UNKNOWN"));
    }
}
