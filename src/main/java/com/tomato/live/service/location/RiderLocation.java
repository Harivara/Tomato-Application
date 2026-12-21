package com.tomato.live.service.location;

import java.time.Instant;

public record RiderLocation(String riderId, double lat, double lng, Instant updatedAt) {}
