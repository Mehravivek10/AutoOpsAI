package com.autoops.strategy;

import com.autoops.constants.ResourceType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class StrategyRegistryTest {

    @Test
    public void findFor_selectsCorrectStrategy() {
        DashboardGenerationStrategy s1 = mock(DashboardGenerationStrategy.class);
        DashboardGenerationStrategy s2 = mock(DashboardGenerationStrategy.class);
        when(s1.supports(ResourceType.WEBSITE)).thenReturn(false);
        when(s2.supports(ResourceType.WEBSITE)).thenReturn(true);

        StrategyRegistry registry = new StrategyRegistry(List.of(s1, s2));
        DashboardGenerationStrategy found = registry.findFor(ResourceType.WEBSITE);
        assertThat(found).isSameAs(s2);
    }

    @Test
    public void findFor_throwsWhenNone() {
        DashboardGenerationStrategy s1 = mock(DashboardGenerationStrategy.class);
        when(s1.supports(ResourceType.WEBSITE)).thenReturn(false);
        StrategyRegistry registry = new StrategyRegistry(List.of(s1));
        assertThrows(IllegalArgumentException.class, () -> registry.findFor(ResourceType.WEBSITE));
    }
}

