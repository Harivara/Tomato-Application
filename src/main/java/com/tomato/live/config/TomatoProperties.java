package com.tomato.live.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "tomato")
public class TomatoProperties {

  private final Jwt jwt = new Jwt();
  private final Eval eval = new Eval();
  private final Payment payment = new Payment();
  private final Dispatch dispatch = new Dispatch();
  private final Redis redis = new Redis();
  private final Eta eta = new Eta();

  public Jwt getJwt() {
    return jwt;
  }

  public Eval getEval() {
    return eval;
  }

  public Payment getPayment() {
    return payment;
  }

  public Dispatch getDispatch() {
    return dispatch;
  }

  public Redis getRedis() {
    return redis;
  }

  public Eta getEta() {
    return eta;
  }

  public static class Jwt {
    private String secret = "tomato-live-dev-secret-change-me-please-32bytes-min";
    private long ttlSeconds = 86400;

    public String getSecret() {
      return secret;
    }

    public void setSecret(String secret) {
      this.secret = secret;
    }

    public long getTtlSeconds() {
      return ttlSeconds;
    }

    public void setTtlSeconds(long ttlSeconds) {
      this.ttlSeconds = ttlSeconds;
    }
  }

  public static class Eval {
    private boolean enabled = true;

    public boolean isEnabled() {
      return enabled;
    }

    public void setEnabled(boolean enabled) {
      this.enabled = enabled;
    }
  }

  public static class Payment {
    private String webhookSecret = "whsec_alopen_r2_test";
    private long maxSkewSeconds = 300;

    public String getWebhookSecret() {
      return webhookSecret;
    }

    public void setWebhookSecret(String webhookSecret) {
      this.webhookSecret = webhookSecret;
    }

    public long getMaxSkewSeconds() {
      return maxSkewSeconds;
    }

    public void setMaxSkewSeconds(long maxSkewSeconds) {
      this.maxSkewSeconds = maxSkewSeconds;
    }
  }

  public static class Dispatch {
    private double searchRadiusKm = 5;
    private int offerTimeoutSeconds = 30;
    private int offlineAfterSeconds = 60;
    private long pollIntervalMs = 500;

    public double getSearchRadiusKm() {
      return searchRadiusKm;
    }

    public void setSearchRadiusKm(double searchRadiusKm) {
      this.searchRadiusKm = searchRadiusKm;
    }

    public int getOfferTimeoutSeconds() {
      return offerTimeoutSeconds;
    }

    public void setOfferTimeoutSeconds(int offerTimeoutSeconds) {
      this.offerTimeoutSeconds = offerTimeoutSeconds;
    }

    public int getOfflineAfterSeconds() {
      return offlineAfterSeconds;
    }

    public void setOfflineAfterSeconds(int offlineAfterSeconds) {
      this.offlineAfterSeconds = offlineAfterSeconds;
    }

    public long getPollIntervalMs() {
      return pollIntervalMs;
    }

    public void setPollIntervalMs(long pollIntervalMs) {
      this.pollIntervalMs = pollIntervalMs;
    }
  }

  public static class Redis {
    private boolean enabled = false;

    public boolean isEnabled() {
      return enabled;
    }

    public void setEnabled(boolean enabled) {
      this.enabled = enabled;
    }
  }

  public static class Eta {
    private double averageSpeedKmh = 20;

    public double getAverageSpeedKmh() {
      return averageSpeedKmh;
    }

    public void setAverageSpeedKmh(double averageSpeedKmh) {
      this.averageSpeedKmh = averageSpeedKmh;
    }
  }
}
