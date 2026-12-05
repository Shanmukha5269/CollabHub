package com.collabHub.message.event;

public record MessageChangedEvent(
        Long messageId,
        Long channelId,
        Action action,
        String content) {

    public enum Action {
        CREATE,
        UPDATE,
        DELETE
    }
}
