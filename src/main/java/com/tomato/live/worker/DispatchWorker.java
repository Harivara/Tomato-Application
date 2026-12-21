package com.tomato.live.worker;

import com.tomato.live.service.dispatch.DispatchService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class DispatchWorker {

  private final DispatchService dispatchService;

  public DispatchWorker(DispatchService dispatchService) {
    this.dispatchService = dispatchService;
  }

  @Scheduled(fixedDelayString = "${tomato.dispatch.poll-interval-ms:500}")
  public void poll() {
    // Drain a few items per tick so the HTTP path never does dispatch work.
    for (int i = 0; i < 20; i++) {
      dispatchService.processNext();
    }
  }

  @Scheduled(fixedDelay = 2000)
  public void recover() {
    dispatchService.requeueUnassignedReadyOrders();
  }
}
