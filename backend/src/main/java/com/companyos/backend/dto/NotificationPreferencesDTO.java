package com.companyos.backend.dto;

/**
 * NotificationPreferencesDTO — user notification toggle settings.
 */
public class NotificationPreferencesDTO {

    private Boolean taskReminders;
    private Boolean projectUpdates;
    private Boolean mateInsights;
    private Boolean weeklyDigest;

    public NotificationPreferencesDTO() {}

    public NotificationPreferencesDTO(Boolean taskReminders, Boolean projectUpdates,
                                      Boolean mateInsights, Boolean weeklyDigest) {
        this.taskReminders = taskReminders;
        this.projectUpdates = projectUpdates;
        this.mateInsights = mateInsights;
        this.weeklyDigest = weeklyDigest;
    }

    public Boolean getTaskReminders() { return taskReminders; }
    public void setTaskReminders(Boolean taskReminders) { this.taskReminders = taskReminders; }

    public Boolean getProjectUpdates() { return projectUpdates; }
    public void setProjectUpdates(Boolean projectUpdates) { this.projectUpdates = projectUpdates; }

    public Boolean getMateInsights() { return mateInsights; }
    public void setMateInsights(Boolean mateInsights) { this.mateInsights = mateInsights; }

    public Boolean getWeeklyDigest() { return weeklyDigest; }
    public void setWeeklyDigest(Boolean weeklyDigest) { this.weeklyDigest = weeklyDigest; }
}
