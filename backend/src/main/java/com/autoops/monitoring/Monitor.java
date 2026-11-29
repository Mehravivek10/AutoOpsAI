package com.autoops.monitoring;

import io.reactivex.rxjava3.core.Observable;
import com.autoops.entity.ResourceEntity;

public interface Monitor {
    Observable<Metric> monitor(ResourceEntity resource, int intervalSeconds);
}

