package com.academic.platform.service;

import jakarta.annotation.PreDestroy;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class GenerationJobWorker {
    private static final int WORKER_LIMIT = 2;
    private final GenerationJobs jobs;
    private final ExecutorService workers = Executors.newFixedThreadPool(WORKER_LIMIT, Thread.ofVirtual().name("content-generator-",0).factory());
    private final Set<String> dispatched = ConcurrentHashMap.newKeySet();

    public GenerationJobWorker(GenerationJobs jobs) { this.jobs = jobs; }

    @Scheduled(fixedDelay=1000)
    void dispatch() {
        int available = WORKER_LIMIT - dispatched.size();
        if (available <= 0) return;
        for (String id : jobs.next(available)) {
            if (!dispatched.add(id)) continue;
            workers.execute(() -> {
                try { jobs.run(id); }
                finally { dispatched.remove(id); }
            });
        }
    }

    @Scheduled(fixedDelay=15000)
    void expire() { jobs.expire(); }

    @Scheduled(fixedDelay=300000, initialDelay=300000)
    void purge() { jobs.purge(); }

    @PreDestroy
    void shutdown() { workers.shutdownNow(); }
}
