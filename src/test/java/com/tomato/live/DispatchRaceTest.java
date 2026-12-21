package com.tomato.live;

import static org.assertj.core.api.Assertions.assertThat;

import com.tomato.live.api.dto.Dtos.CreateOrderRequest;
import com.tomato.live.api.dto.Dtos.EvalActorsRequest;
import com.tomato.live.api.dto.Dtos.EvalActorsResponse;
import com.tomato.live.api.dto.Dtos.Near;
import com.tomato.live.api.dto.Dtos.OfferView;
import com.tomato.live.api.dto.Dtos.OffersResponse;
import com.tomato.live.api.dto.Dtos.OrderResponse;
import com.tomato.live.api.dto.Dtos.StatusUpdateRequest;
import com.tomato.live.domain.OrderStatus;
import com.tomato.live.repository.OrderRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DispatchRaceTest {

  @Autowired TestRestTemplate rest;
  @Autowired OrderRepository orderRepository;

  @Test
  void concurrentAcceptDoesNotDoubleAssign() throws Exception {
    EvalActorsResponse actors =
        rest.postForObject(
            "/api/eval/actors",
            new EvalActorsRequest(3, 1, 1, new Near(12.97, 77.59), 2),
            EvalActorsResponse.class);

    assertThat(actors).isNotNull();
    String customerToken = actors.customers().getFirst().token();
    String restaurantId = actors.restaurants().getFirst().id();
    String restaurantToken = actors.restaurants().getFirst().token();

    OrderResponse order = createPaidOrder(customerToken, restaurantId);

    rest.exchange(
        "/api/orders/" + order.id() + "/status",
        HttpMethod.POST,
        entity(restaurantToken, new StatusUpdateRequest(OrderStatus.ACCEPTED, null)),
        OrderResponse.class);
    rest.exchange(
        "/api/orders/" + order.id() + "/status",
        HttpMethod.POST,
        entity(restaurantToken, new StatusUpdateRequest(OrderStatus.READY, null)),
        OrderResponse.class);

    String riderId = null;
    String riderToken = null;
    OfferView offer = null;
    for (int i = 0; i < 50 && offer == null; i++) {
      Thread.sleep(200);
      for (var rider : actors.riders()) {
        ResponseEntity<OffersResponse> resp =
            rest.exchange(
                "/api/riders/" + rider.id() + "/offers",
                HttpMethod.GET,
                entity(rider.token(), null),
                OffersResponse.class);
        if (resp.getBody() != null && !resp.getBody().offers().isEmpty()) {
          riderId = rider.id();
          riderToken = rider.token();
          offer = resp.getBody().offers().getFirst();
          break;
        }
      }
    }
    assertThat(offer).isNotNull();

    ExecutorService pool = Executors.newFixedThreadPool(8);
    CountDownLatch start = new CountDownLatch(1);
    List<Future<ResponseEntity<String>>> futures = new ArrayList<>();
    String finalRiderId = riderId;
    String finalRiderToken = riderToken;
    String offerId = offer.offer_id();
    for (int i = 0; i < 8; i++) {
      futures.add(
          pool.submit(
              () -> {
                start.await(5, TimeUnit.SECONDS);
                return rest.exchange(
                    "/api/riders/" + finalRiderId + "/offers/" + offerId + "/accept",
                    HttpMethod.POST,
                    entity(finalRiderToken, null),
                    String.class);
              }));
    }
    start.countDown();

    int success = 0;
    for (Future<ResponseEntity<String>> f : futures) {
      ResponseEntity<String> resp = f.get(15, TimeUnit.SECONDS);
      if (resp.getStatusCode().is2xxSuccessful()) {
        success++;
      }
    }
    pool.shutdownNow();

    assertThat(success).isEqualTo(1);
    var saved = orderRepository.findById(order.id()).orElseThrow();
    assertThat(saved.getRiderId()).isEqualTo(riderId);
  }

  @Test
  void forgedWebhookRejected() {
    String body =
        "{\"id\":\"evt_1\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\"x\",\"amount\":10}}";
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    headers.set("X-Signature", "t=" + Instant.now().getEpochSecond() + ",v1=deadbeef");
    ResponseEntity<Map> resp =
        rest.exchange(
            "/api/payments/webhook",
            HttpMethod.POST,
            new HttpEntity<>(body.getBytes(StandardCharsets.UTF_8), headers),
            Map.class);
    assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
  }

  @Test
  void illegalTransitionRejected() {
    EvalActorsResponse actors =
        rest.postForObject(
            "/api/eval/actors",
            new EvalActorsRequest(1, 1, 1, new Near(12.97, 77.59), 2),
            EvalActorsResponse.class);
    OrderResponse order =
        createPaidOrder(actors.customers().getFirst().token(), actors.restaurants().getFirst().id());
    ResponseEntity<Map> resp =
        rest.exchange(
            "/api/orders/" + order.id() + "/status",
            HttpMethod.POST,
            entity(
                actors.restaurants().getFirst().token(),
                new StatusUpdateRequest(OrderStatus.READY, null)),
            Map.class);
    assertThat(resp.getStatusCode().is4xxClientError()).isTrue();
  }

  private OrderResponse createPaidOrder(String customerToken, String restaurantId) {
    HttpHeaders headers = new HttpHeaders();
    headers.setBearerAuth(customerToken);
    headers.setContentType(MediaType.APPLICATION_JSON);
    headers.set("Idempotency-Key", UUID.randomUUID().toString());
    ResponseEntity<OrderResponse> created =
        rest.exchange(
            "/api/orders",
            HttpMethod.POST,
            new HttpEntity<>(
                new CreateOrderRequest(
                    restaurantId, new BigDecimal("199.00"), 12.97, 77.59, 12.98, 77.60),
                headers),
            OrderResponse.class);
    assertThat(created.getStatusCode().is2xxSuccessful()).isTrue();
    OrderResponse order = created.getBody();

    String raw =
        "{\"id\":\""
            + UUID.randomUUID()
            + "\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\""
            + order.id()
            + "\",\"amount\":199.00}}";
    long t = Instant.now().getEpochSecond();
    String sig = "t=" + t + ",v1=" + hmac("whsec_alopen_r2_test", t + "." + raw);
    HttpHeaders payHeaders = new HttpHeaders();
    payHeaders.setContentType(MediaType.APPLICATION_JSON);
    payHeaders.set("X-Signature", sig);
    ResponseEntity<Map> pay =
        rest.exchange(
            "/api/payments/webhook",
            HttpMethod.POST,
            new HttpEntity<>(raw.getBytes(StandardCharsets.UTF_8), payHeaders),
            Map.class);
    assertThat(pay.getStatusCode().is2xxSuccessful()).isTrue();
    return order;
  }

  private static HttpEntity<?> entity(String token, Object body) {
    HttpHeaders headers = new HttpHeaders();
    headers.setBearerAuth(token);
    headers.setContentType(MediaType.APPLICATION_JSON);
    return new HttpEntity<>(body, headers);
  }

  private static String hmac(String secret, String payload) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      byte[] raw = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
      StringBuilder sb = new StringBuilder();
      for (byte b : raw) {
        sb.append(String.format("%02x", b));
      }
      return sb.toString();
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }
}
