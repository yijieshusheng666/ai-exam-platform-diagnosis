package com.aiexam.module.exam.scheduler;

import com.aiexam.module.exam.service.SessionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 到时自动交卷（FR-03-04、AC-08）。
 * 倒计时归零自动交卷，未答题按零分计，记录自动交卷标记。
 */
@Component
public class AutoSubmitScheduler {

    private static final Logger log = LoggerFactory.getLogger(AutoSubmitScheduler.class);

    private final SessionService sessionService;

    public AutoSubmitScheduler(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    @Scheduled(fixedDelay = 30_000, initialDelay = 30_000)
    public void run() {
        try {
            int count = sessionService.autoSubmitExpired();
            if (count > 0) {
                log.info("到时自动交卷 {} 个会话", count);
            }
        } catch (Exception e) {
            log.error("自动交卷任务异常", e);
        }
    }
}
