#!/usr/bin/env python3
"""Load simulator: 200 orders + 100 moving riders against Tomato Live."""

from __future__ import annotations

import hashlib
import hmac
import json
import os
import random
import threading
import time
import uuid
from concurrent.futures import ThreadPoolExecutor, as_completed

import urllib.error
import urllib.request

BASE = os.environ.get("TOMATO_BASE", "http://localhost:8080")
WEBHOOK_SECRET = os.environ.get("PAYMENT_WEBHOOK_SECRET", "whsec_alopen_r2_test")
LAT, LNG = 12.9716, 77.5946


def request(method: str, path: str, body=None, headers=None):
    data = None if body is None else json.dumps(body).encode()
    req = urllib.request.Request(
        BASE + path,
        data=data,
        method=method,
        headers={"Content-Type": "application/json", **(headers or {})},
    )
    with urllib.request.urlopen(req, timeout=30) as resp:
        raw = resp.read().decode()
        return json.loads(raw) if raw else {}


def sign(raw: bytes) -> str:
    t = str(int(time.time()))
    digest = hmac.new(WEBHOOK_SECRET.encode(), f"{t}.".encode() + raw, hashlib.sha256).hexdigest()
    return f"t={t},v1={digest}"


def pay(order_id: str, amount: float):
    payload = {
        "id": f"evt_{uuid.uuid4()}",
        "type": "payment.succeeded",
        "data": {"order_id": order_id, "amount": amount},
    }
    raw = json.dumps(payload, separators=(",", ":")).encode()
    req = urllib.request.Request(
        BASE + "/api/payments/webhook",
        data=raw,
        method="POST",
        headers={"Content-Type": "application/json", "X-Signature": sign(raw)},
    )
    with urllib.request.urlopen(req, timeout=30) as resp:
        resp.read()


def rider_loop(rider, stop: threading.Event):
    lat, lng = LAT + random.uniform(-0.02, 0.02), LNG + random.uniform(-0.02, 0.02)
    while not stop.is_set():
        lat += random.uniform(-0.0005, 0.0005)
        lng += random.uniform(-0.0005, 0.0005)
        try:
            request(
                "POST",
                f"/api/riders/{rider['id']}/location",
                {"lat": lat, "lng": lng},
                {"Authorization": f"Bearer {rider['token']}"},
            )
            offers = request(
                "GET",
                f"/api/riders/{rider['id']}/offers",
                headers={"Authorization": f"Bearer {rider['token']}"},
            ).get("offers", [])
            for offer in offers:
                try:
                    request(
                        "POST",
                        f"/api/riders/{rider['id']}/offers/{offer['offer_id']}/accept",
                        headers={"Authorization": f"Bearer {rider['token']}"},
                    )
                except urllib.error.HTTPError:
                    pass
        except Exception:
            pass
        time.sleep(5)


def main():
    actors = request(
        "POST",
        "/api/eval/actors",
        {
            "riders": 100,
            "restaurants": 10,
            "customers": 50,
            "near": {"lat": LAT, "lng": LNG},
            "rider_capacity": 2,
        },
    )
    stop = threading.Event()
    threads = [threading.Thread(target=rider_loop, args=(r, stop), daemon=True) for r in actors["riders"]]
    for t in threads:
        t.start()

    def one_order(i: int):
        customer = random.choice(actors["customers"])
        restaurant = random.choice(actors["restaurants"])
        order = request(
            "POST",
            "/api/orders",
            {
                "restaurantId": restaurant["id"],
                "total": 150 + i % 50,
                "restaurantLat": LAT,
                "restaurantLng": LNG,
                "deliveryLat": LAT + 0.01,
                "deliveryLng": LNG + 0.01,
            },
            {
                "Authorization": f"Bearer {customer['token']}",
                "Idempotency-Key": str(uuid.uuid4()),
            },
        )
        pay(order["id"], float(order["total"]))
        request(
            "POST",
            f"/api/orders/{order['id']}/status",
            {"status": "ACCEPTED"},
            {"Authorization": f"Bearer {restaurant['token']}"},
        )
        request(
            "POST",
            f"/api/orders/{order['id']}/status",
            {"status": "READY"},
            {"Authorization": f"Bearer {restaurant['token']}"},
        )
        return order["id"]

    with ThreadPoolExecutor(max_workers=20) as pool:
        futures = [pool.submit(one_order, i) for i in range(200)]
        ids = [f.result() for f in as_completed(futures)]

    print(f"created {len(ids)} orders; waiting for dispatch...")
    time.sleep(60)
    stop.set()
    assigned = 0
    for oid in ids:
        customer = actors["customers"][0]
        order = request(
            "GET",
            f"/api/orders/{oid}",
            headers={"Authorization": f"Bearer {customer['token']}"},
        )
        if order.get("riderId"):
            assigned += 1
    print(f"assigned {assigned}/{len(ids)}")


if __name__ == "__main__":
    main()
