package com.example.reviewparser.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

@Configuration
public class ExecutorConfig {

    private static final Logger log = LoggerFactory.getLogger(ExecutorConfig.class);

    @Bean(name = "parsingExecutor", destroyMethod = "shutdown")
    public ThreadPoolExecutor parsingExecutor() {
        int cores = Runtime.getRuntime().availableProcessors();
        int corePool = Math.max(4, cores);
        int maxPool = corePool * 2;

        ThreadFactory factory = new ThreadFactory() {
            private final AtomicInteger counter = new AtomicInteger(1);

            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "review-parser-worker-" + counter.getAndIncrement());
                t.setDaemon(false);
                return t;
            }
        };

        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                corePool, maxPool,
                60L, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(500),
                factory,
                new ThreadPoolExecutor.CallerRunsPolicy());
        executor.allowCoreThreadTimeOut(true);

        log.info("Custom parsing ThreadPoolExecutor created: core={}, max={}", corePool, maxPool);
        return executor;
    }
}
