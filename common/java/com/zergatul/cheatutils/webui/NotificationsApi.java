package com.zergatul.cheatutils.webui;

import java.util.List;

/**
 * Notifications panel in the shared web app polls this endpoint.
 * Nothing creates notifications in this branch yet, script failures crash the game instead.
 */
public class NotificationsApi extends ApiBase {

    @Override
    public String getRoute() {
        return "notifications";
    }

    @Override
    public String get() {
        return gson.toJson(new NotificationHistory(0, List.of()));
    }

    public record Notification(long id, long createdAt, String title, String message, String details) {}

    public record NotificationHistory(long latestId, List<Notification> notifications) {}
}