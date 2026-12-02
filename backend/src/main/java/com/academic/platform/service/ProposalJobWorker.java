package com.academic.platform.service;

import jakarta.annotation.PreDestroy;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
public class ProposalJobWorker {
    private static final int WORKER_LIMIT = 2;
    private final ProposalWritingJobs jobs;
    private final ExecutorService workers = Executors.newFixedThreadPool(WORKER_LIMIT, Thread.ofVirtual().name("proposal-writer-", 0).factory());
    private final Set<String> dispatched = ConcurrentHashMap.newKeySet();

    public ProposalJobWorker(ProposalWritingJobs jobs) {
        this.jobs = jobs;
    }

    @Scheduled(fixedDelay = 1000)
    void dispatch() {
        int freeWorkers = WORKER_LIMIT - dispatched.size();
        if (freeWorkers == 0) return;
        for (String id : jobs.nextJobs(freeWorkers)) {
            if (!dispatched.add(id)) continue;
            workers.execute(() -> {
                try {
                    jobs.run(id, false);
                } finally {
                    dispatched.remove(id);
                }
            });
        }
    }

    @Scheduled(fixedDelay = 15000)
    void recoverStalledJobs() {
        jobs.expireLeases();
    }

    @PreDestroy
    void shutdown() {
        workers.shutdownNow();
    }
}
