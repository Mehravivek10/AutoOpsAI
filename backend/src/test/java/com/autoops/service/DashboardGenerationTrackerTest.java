package com.autoops.service;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

public class DashboardGenerationTrackerTest {

    @Test
    public void setGetRemoveStage() {
        DashboardGenerationTracker tracker = new DashboardGenerationTracker();
        UUID id = UUID.randomUUID();

        tracker.setStage(id, DashboardGenerationTracker.Stage.RESOURCE_ANALYSIS, "starting");
        assertThat(tracker.getStage(id)).isEqualTo(DashboardGenerationTracker.Stage.RESOURCE_ANALYSIS);
        assertThat(tracker.getMessage(id)).isEqualTo("starting");

        tracker.remove(id);
        assertThat(tracker.getStage(id)).isNull();
        assertThat(tracker.getMessage(id)).isNull();
    }
}

