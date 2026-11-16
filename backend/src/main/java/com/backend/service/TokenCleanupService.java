package com.backend.service;

import com.backend.repository.AuthTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class TokenCleanupService {

    private final AuthTokenRepository repo;

    @Scheduled(cron = "0 0 3 * * *")   // өдөр бүр 03:00
    @Transactional
    public void cleanup() {
        int n = repo.cleanup(LocalDateTime.now().minusDays(7));
        log.info("Cleaned tokens: {}", n);
    }
}