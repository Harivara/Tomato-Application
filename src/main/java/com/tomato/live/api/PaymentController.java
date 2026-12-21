package com.tomato.live.api;

import com.tomato.live.service.payment.PaymentWebhookService;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

  private final PaymentWebhookService paymentWebhookService;

  public PaymentController(PaymentWebhookService paymentWebhookService) {
    this.paymentWebhookService = paymentWebhookService;
  }

  @PostMapping("/webhook")
  public Map<String, String> webhook(
      @RequestHeader(value = "X-Signature", required = false) String signature,
      @RequestBody byte[] rawBody) {
    paymentWebhookService.handle(signature, rawBody);
    return Map.of("status", "ok");
  }
}
