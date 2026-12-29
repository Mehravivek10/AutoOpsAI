package com.autoops.organization;

import com.autoops.security.AuthUtil;
import com.autoops.security.AuthRateLimiter;
import com.autoops.security.SessionAuthenticator;
import com.autoops.web.ApiResponse;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;
import java.util.concurrent.*;

@RestController
@RequestMapping("/api/v1/organizations/{org}")
public class ReliabilityController {
    private final ReliabilityService service;
    private final OrganizationService organizations;
    private final SessionAuthenticator sessions;
    private final AuthUtil auth;
    private final AuthRateLimiter limiter;
    private final JdbcTemplate db;
    private final ScheduledThreadPoolExecutor streams = new ScheduledThreadPoolExecutor(4,
            Thread.ofPlatform().daemon().name("org-stream-",0).factory());
    private final ConcurrentMap<UUID,Long> clients = new ConcurrentHashMap<>();

    ReliabilityController(ReliabilityService service, OrganizationService organizations, SessionAuthenticator sessions,
                          AuthUtil auth, JdbcTemplate db, AuthRateLimiter limiter) {
        this.limiter=limiter;
        this.service = service;
        this.organizations = organizations;
        this.sessions = sessions;
        this.auth = auth;
        this.db = db;
        streams.setRemoveOnCancelPolicy(true);
    }

    private long actor() {
        long id=auth.getCurrentUser().orElseThrow().getId();
        if (!limiter.acquire("reliability:"+id,120,java.time.Duration.ofMinutes(1)))
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Too many monitoring requests");
        return id;
    }

    @GetMapping("/overview")
    public ApiResponse<?> overview(@PathVariable UUID org, @RequestParam(required=false) UUID project,
                                   @RequestParam(required=false) UUID environment,
                                   @RequestParam(defaultValue="1440") int minutes) {
        return ApiResponse.ok("",service.snapshot(org,actor(),project,environment,minutes));
    }

    @GetMapping("/incidents/{id}/timeline")
    public ApiResponse<?> timeline(@PathVariable UUID org, @PathVariable UUID id) {
        return ApiResponse.ok("",service.timeline(org,actor(),id));
    }

    @PostMapping("/incidents/{id}/{action:acknowledge|resolve}")
    public ApiResponse<?> change(@PathVariable UUID org, @PathVariable UUID id, @PathVariable String action) {
        service.change(org,actor(),id,action.equals("resolve"));
        return ApiResponse.ok("Incident updated",null);
    }

    // Only invalidation signals cross this stream. Data is fetched through the authorized snapshot.
    @GetMapping("/events")
    public SseEmitter stream(@PathVariable UUID org, UsernamePasswordAuthenticationToken principal,
                             HttpServletResponse response) {
        long user = actor();
        organizations.requireAccess(org,user);
        UUID key = UUID.randomUUID();
        synchronized (clients) {
            if (clients.size()>=256 || clients.values().stream().filter(id -> id==user).count()>=4)
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Too many subscriptions");
            clients.put(key,user);
        }
        response.setHeader("X-Accel-Buffering","no");
        response.setHeader("Cache-Control","no-store");
        var emitter = new SseEmitter(120000L);
        var task = streams.scheduleWithFixedDelay(new Runnable() {
            String previous;
            int ticks;
            public void run() {
                try {
                    if (!sessions.isActive(principal)) { emitter.complete(); return; }
                    organizations.requireAccess(org,user);
                    var revision = db.queryForObject("""
                            SELECT concat((SELECT max(changed_at) FROM monitor_jobs WHERE organization_id=?),
                                          (SELECT max(updated_at) FROM monitor_incidents WHERE organization_id=?))
                            """,String.class,org,org);
                    if (!revision.equals(previous) || ++ticks>=10) {
                        emitter.send(SseEmitter.event().name("refresh").data("refresh"));
                        ticks=0;
                        previous=revision;
                    } else emitter.send(SseEmitter.event().comment("alive"));
                } catch (Exception failure) {
                    emitter.complete();
                }
            }
        },100,3000,TimeUnit.MILLISECONDS);
        Runnable close = () -> { task.cancel(false); clients.remove(key); };
        emitter.onCompletion(close);
        emitter.onTimeout(close);
        emitter.onError(error -> close.run());
        return emitter;
    }

    @PreDestroy
    public void stop() { streams.shutdownNow(); }
}
