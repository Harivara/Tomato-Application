package com.tomato.live.service.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.api.error.ApiException;
import com.tomato.live.config.TomatoProperties;
import com.tomato.live.domain.FoodOrder;
import com.tomato.live.domain.PaymentEvent;
import com.tomato.live.events.DomainEvent;
import com.tomato.live.events.EventPublisher;
import com.tomato.live.repository.OrderRepository;
import com.tomato.live.repository.PaymentEventRepository;
import com.tomato.live.service.order.OrderService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentWebhookService {

  private final TomatoProperties properties;
  private final PaymentEventRepository paymentEventRepository;
  private final OrderRepository orderRepository;
  private final OrderService orderService;
  private final ObjectMapper objectMapper;
  private final EventPublisher eventPublisher;

  public PaymentWebhookService(
      TomatoProperties properties,
      PaymentEventRepository paymentEventRepository,
      OrderRepository orderRepository,
      OrderService orderService,
      ObjectMapper objectMapper,
      EventPublisher eventPublisher) {
    this.properties = properties;
    this.paymentEventRepository = paymentEventRepository;
    this.orderRepository = orderRepository;
    this.orderService = orderService;
    this.objectMapper = objectMapper;
    this.eventPublisher = eventPublisher;
  }

  @Transactional
  public void handle(String signatureHeader, byte[] rawBody) {
    verifySignature(signatureHeader, rawBody);

    JsonNode root;
    try {
      root = objectMapper.readTree(rawBody);
    } catch (Exception e) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_JSON", "Invalid webhook body");
    }

    String eventId = text(root, "id");
    String type = text(root, "type");
    JsonNode data = root.path("data");
    String orderId = text(data, "order_id");
    BigDecimal amount = data.path("amount").decimalValue();

    if (eventId == null || type == null || orderId == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAYLOAD", "Missing webhook fields");
    }
    if (!"payment.succeeded".equals(type)) {
      return;
    }

    if (paymentEventRepository.existsById(eventId)) {
      return;
    }

    FoodOrder order =
        orderRepository
            .findByIdForUpdate(orderId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Order not found"));

    paymentEventRepository.save(new PaymentEvent(eventId, orderId, amount));
    if (!order.isPaid()) {
      order.markPaid();
      orderRepository.save(order);
      orderService.publishTracking(order);
      eventPublisher.publish(
          properties.getKafka().getTopics().getPaymentEvents(),
          DomainEvent.of(
              "payment.succeeded",
              orderId,
              Map.of("eventId", eventId, "amount", amount, "paid", true)));
    }
  }

  private void verifySignature(String header, byte[] rawBody) {
    if (header == null || header.isBlank()) {
      throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_SIGNATURE", "Missing X-Signature");
    }
    String t = null;
    String v1 = null;
    for (String part : header.split(",")) {
      String[] kv = part.trim().split("=", 2);
      if (kv.length != 2) {
        continue;
      }
      if ("t".equals(kv[0])) {
        t = kv[1];
      } else if ("v1".equals(kv[0])) {
        v1 = kv[1];
      }
    }
    if (t == null || v1 == null) {
      throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_SIGNATURE", "Malformed X-Signature");
    }

    long ts;
    try {
      ts = Long.parseLong(t);
    } catch (NumberFormatException e) {
      throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_SIGNATURE", "Invalid timestamp");
    }
    long now = Instant.now().getEpochSecond();
    if (Math.abs(now - ts) > properties.getPayment().getMaxSkewSeconds()) {
      throw new ApiException(HttpStatus.UNAUTHORIZED, "REPLAY_REJECTED", "Webhook timestamp skew too large");
    }

    String payload = t + "." + new String(rawBody, StandardCharsets.UTF_8);
    String expected = hmacHex(properties.getPayment().getWebhookSecret(), payload);
    if (!constantTimeEquals(expected, v1)) {
      throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_SIGNATURE", "Signature mismatch");
    }
  }

  private static String hmacHex(String secret, String payload) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      byte[] raw = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
      StringBuilder sb = new StringBuilder(raw.length * 2);
      for (byte b : raw) {
        sb.append(String.format("%02x", b));
      }
      return sb.toString();
    } catch (Exception e) {
      throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "HMAC_ERROR", "Cannot compute signature");
    }
  }

  private static boolean constantTimeEquals(String a, String b) {
    if (a == null || b == null || a.length() != b.length()) {
      return false;
    }
    int result = 0;
    for (int i = 0; i < a.length(); i++) {
      result |= a.charAt(i) ^ b.charAt(i);
    }
    return result == 0;
  }

  private static String text(JsonNode node, String field) {
    JsonNode value = node.get(field);
    return value == null || value.isNull() ? null : value.asText();
  }
}
