package com.autoops.monitoring;

import com.autoops.constants.ResourceType;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.*;

@Component
public class MonitoringScheduler {
    private static final Logger log = LoggerFactory.getLogger(MonitoringScheduler.class);
    private final CheckQueue queue;
    private final WorkerHealth health;
    private final CheckResults results;
    private final MonitorSecrets secrets;
    private final HttpProbe http;
    private final int workers;
    private final ScheduledExecutorService lanes;
    private final ExecutorService requests;
    private volatile boolean stopping;

    MonitoringScheduler(WorkerHealth health, CheckQueue queue, CheckResults results, MonitorSecrets secrets, HttpProbe http,
                        @Value("${app.engine.workers}") int workers, @Value("${spring.datasource.url}") String url) {
        if (workers < 0 || workers > 32) throw new IllegalArgumentException("Expected 0 to 32 workers");
        this.workers = url.startsWith("jdbc:postgresql:") ? workers : 0;
        this.health = health;
        this.queue = queue;
        this.results = results;
        this.http = http;
        this.secrets = secrets;
        lanes = Executors.newScheduledThreadPool(workers,Thread.ofPlatform().name("check-lane-",0).factory());
        // No unbounded backlog if a resolver hangs beyond the outer deadline.
        requests = new ThreadPoolExecutor(0,Math.max(1,workers),30,TimeUnit.SECONDS,new SynchronousQueue<>(),
                Thread.ofPlatform().daemon().name("check-http-",0).factory());
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        for (int i=0;i<workers;i++) lanes.schedule(() -> tick(0),i*50L,TimeUnit.MILLISECONDS);
    }

    private void tick(int errors) {
        if (stopping) return;
        long delay=0;
        int next=0;
        try {
            long start=System.nanoTime();
            var lease=queue.claim();
            health.claimTime(System.nanoTime()-start);
            if (lease==null) {
                delay=ThreadLocalRandom.current().nextLong(250,600);
            } else {
                health.executing(1);
                try {
                    var result=execute(lease);
                    if (!results.accept(lease,result)) health.count("rejected");
                    else health.count(result.error()!=null || result.statusCode()==0 ? "infra" : result.success() ? "pass" : "fail");
                } finally {
                    health.executing(-1);
                }
            }
        } catch (RuntimeException error) {
            next=Math.min(6,errors+1);
            delay=ThreadLocalRandom.current().nextLong(125L << next,250L << next);
            health.count("errors");
            if (errors==0) log.warn("Check transaction failed ({})",error.getClass().getSimpleName());
        }
        final int retry=next;
        if (!stopping) lanes.schedule(() -> tick(retry),delay,TimeUnit.MILLISECONDS);
    }

    private HttpProbe.ProbeResult execute(CheckQueue.Lease lease) {
        var resource = lease.resource();
        Future<HttpProbe.ProbeResult> future = null;
        try {
            future = requests.submit(() -> http.probe(resource.getResourceUrl(),resource.getResourceType()==ResourceType.API,
                    secrets.open(resource.getId(),resource.getResourceUrl(),lease.credential())));
            return future.get(8,TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException | RejectedExecutionException unavailable) {
            log.warn("Check infrastructure unavailable for {}",resource.getId());
        } finally {
            if (future != null) future.cancel(true);
        }
        return new HttpProbe.ProbeResult(0,0,false,"Worker unavailable", Instant.now(),"");
    }

    @PreDestroy
    public void close() {
        stopping = true;
        lanes.shutdown();
        try {
            if (!lanes.awaitTermination(22,TimeUnit.SECONDS)) lanes.shutdownNow();
        } catch (InterruptedException interrupted) {
            lanes.shutdownNow();
            Thread.currentThread().interrupt();
        } finally {
            requests.shutdownNow();
            health.stop();
        }
    }
}
