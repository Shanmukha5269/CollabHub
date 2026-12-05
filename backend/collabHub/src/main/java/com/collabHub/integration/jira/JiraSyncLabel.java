package com.collabHub.integration.jira;

import java.util.UUID;

public final class JiraSyncLabel {

    public static final String PREFIX = "collabhub_sync_";

    private JiraSyncLabel() {
    }

    public static String create() {
        return PREFIX + UUID.randomUUID();
    }
}
