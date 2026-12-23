const state = {
  token: localStorage.getItem("tomato_token") || "",
  user: null,
  trackSource: null,
};

const $ = (id) => document.getElementById(id);

async function api(path, { method = "GET", body, headers = {}, raw } = {}) {
  const opts = {
    method,
    headers: {
      ...(body && !raw ? { "Content-Type": "application/json" } : {}),
      ...(state.token ? { Authorization: `Bearer ${state.token}` } : {}),
      ...headers,
    },
  };
  if (body !== undefined) opts.body = raw ? body : JSON.stringify(body);
  const res = await fetch(path, opts);
  const text = await res.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch { data = { message: text }; }
  if (!res.ok) {
    const msg = data?.message || data?.code || res.statusText;
    throw new Error(msg);
  }
  return data;
}

function show(id, on) {
  $(id).classList.toggle("hidden", !on);
}

function setSession(login) {
  state.token = login.token;
  state.user = login;
  localStorage.setItem("tomato_token", login.token);
  $("whoami").textContent = `${login.displayName} · ${login.role}`;
  show("login-view", false);
  show("app-view", true);
  document.querySelectorAll("[data-role]").forEach((el) => {
    const roles = el.dataset.role.split(",");
    el.classList.toggle("hidden", !roles.includes(login.role) && login.role !== "ADMIN");
  });
  if (login.role === "ADMIN") {
    document.querySelectorAll("[data-role]").forEach((el) => el.classList.remove("hidden"));
  }
  refreshRoleHome();
}

async function bootstrap() {
  if (!state.token) {
    show("login-view", true);
    show("app-view", false);
    return;
  }
  try {
    const me = await api("/api/auth/me");
    setSession({ token: state.token, ...me });
  } catch {
    localStorage.removeItem("tomato_token");
    state.token = "";
    show("login-view", true);
    show("app-view", false);
  }
}

$("login-form").addEventListener("submit", async (e) => {
  e.preventDefault();
  $("login-error").textContent = "";
  try {
    const login = await api("/api/auth/login", {
      method: "POST",
      body: {
        username: $("username").value.trim(),
        password: $("password").value,
      },
    });
    setSession(login);
  } catch (err) {
    $("login-error").textContent = err.message;
  }
});

$("logout-btn").addEventListener("click", () => {
  if (state.trackSource) state.trackSource.close();
  localStorage.removeItem("tomato_token");
  state.token = "";
  state.user = null;
  location.reload();
});

async function refreshRoleHome() {
  if (!state.user) return;
  if (state.user.role === "CUSTOMER" || state.user.role === "ADMIN") {
    const restaurants = await api("/api/restaurants");
    const sel = $("restaurant-id");
    sel.innerHTML = restaurants.map((r) => `<option value="${r.id}">${r.displayName}</option>`).join("");
  }
  if (state.user.role === "RIDER" || state.user.role === "ADMIN") {
    await refreshOffers();
  }
}

$("create-order-form").addEventListener("submit", async (e) => {
  e.preventDefault();
  $("order-msg").textContent = "";
  try {
    const order = await api("/api/orders", {
      method: "POST",
      headers: { "Idempotency-Key": crypto.randomUUID() },
      body: {
        restaurantId: $("restaurant-id").value,
        total: Number($("order-total").value),
        restaurantLat: Number($("rest-lat").value),
        restaurantLng: Number($("rest-lng").value),
        deliveryLat: Number($("del-lat").value),
        deliveryLng: Number($("del-lng").value),
      },
    });
    $("order-msg").textContent = `Created ${order.id} · ${order.status} · paid=${order.paid}`;
    $("pay-order-id").value = order.id;
    $("track-order-id").value = order.id;
    $("status-order-id").value = order.id;
  } catch (err) {
    $("order-msg").textContent = err.message;
    $("order-msg").className = "err";
  }
});

$("pay-btn").addEventListener("click", async () => {
  $("pay-msg").textContent = "";
  const orderId = $("pay-order-id").value.trim();
  const amount = Number($("pay-amount").value);
  const bodyObj = {
    id: `evt_${crypto.randomUUID()}`,
    type: "payment.succeeded",
    data: { order_id: orderId, amount },
  };
  const raw = JSON.stringify(bodyObj);
  const t = Math.floor(Date.now() / 1000);
  // Demo UI signs with the default secret via a helper endpoint? We can't HMAC in browser with secret.
  // Call a tiny client-side Web Crypto with the known demo secret for local demos only.
  const secret = "whsec_alopen_r2_test";
  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const sigBuf = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(`${t}.${raw}`));
  const v1 = [...new Uint8Array(sigBuf)].map((b) => b.toString(16).padStart(2, "0")).join("");
  try {
    await api("/api/payments/webhook", {
      method: "POST",
      raw: true,
      body: raw,
      headers: {
        "Content-Type": "application/json",
        "X-Signature": `t=${t},v1=${v1}`,
      },
    });
    $("pay-msg").textContent = "Payment recorded";
    $("pay-msg").className = "ok";
  } catch (err) {
    $("pay-msg").textContent = err.message;
    $("pay-msg").className = "err";
  }
});

$("status-form").addEventListener("submit", async (e) => {
  e.preventDefault();
  $("status-msg").textContent = "";
  try {
    const order = await api(`/api/orders/${$("status-order-id").value.trim()}/status`, {
      method: "POST",
      body: { status: $("status-value").value },
    });
    $("status-msg").textContent = `${order.id} → ${order.status}`;
    $("status-msg").className = "ok";
  } catch (err) {
    $("status-msg").textContent = err.message;
    $("status-msg").className = "err";
  }
});

$("track-btn").addEventListener("click", () => {
  if (state.trackSource) state.trackSource.close();
  const id = $("track-order-id").value.trim();
  $("track-box").textContent = "Connecting…";
  // EventSource cannot set Authorization header; use fetch stream fallback via query is not available.
  // Use fetch + readable SSE manually with auth header.
  startAuthorizedSse(id);
});

async function startAuthorizedSse(orderId) {
  const res = await fetch(`/api/orders/${orderId}/track`, {
    headers: { Authorization: `Bearer ${state.token}`, Accept: "text/event-stream" },
  });
  if (!res.ok) {
    $("track-box").textContent = `Track failed: ${res.status}`;
    return;
  }
  const reader = res.body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";
  $("track-box").textContent = "Listening…\n";
  while (true) {
    const { value, done } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    const parts = buffer.split("\n\n");
    buffer = parts.pop();
    for (const chunk of parts) {
      const dataLine = chunk.split("\n").find((l) => l.startsWith("data:"));
      if (!dataLine) continue;
      const payload = dataLine.replace(/^data:\s?/, "");
      $("track-box").textContent += payload + "\n";
    }
  }
}

async function refreshOffers() {
  if (!state.user) return;
  const riderId = state.user.role === "RIDER" ? state.user.id : $("offers-rider-id").value.trim() || state.user.id;
  if (!riderId) return;
  try {
    const data = await api(`/api/riders/${riderId}/offers`);
    const ul = $("offers-list");
    ul.innerHTML = "";
    (data.offers || []).forEach((o) => {
      const li = document.createElement("li");
      li.innerHTML = `<strong>Offer ${o.offer_id}</strong><span class="muted mono">order ${o.order_id}</span>`;
      const btn = document.createElement("button");
      btn.textContent = "Accept";
      btn.onclick = async () => {
        try {
          const order = await api(`/api/riders/${riderId}/offers/${o.offer_id}/accept`, { method: "POST" });
          $("offers-msg").textContent = `Assigned to order ${order.id}`;
          $("offers-msg").className = "ok";
          refreshOffers();
        } catch (err) {
          $("offers-msg").textContent = err.message;
          $("offers-msg").className = "err";
        }
      };
      li.appendChild(btn);
      ul.appendChild(li);
    });
    if (!(data.offers || []).length) {
      ul.innerHTML = `<li class="muted">No pending offers</li>`;
    }
  } catch (err) {
    $("offers-msg").textContent = err.message;
  }
}

$("ping-form").addEventListener("submit", async (e) => {
  e.preventDefault();
  const riderId = state.user.role === "RIDER" ? state.user.id : $("ping-rider-id").value.trim();
  try {
    await api(`/api/riders/${riderId}/location`, {
      method: "POST",
      body: { lat: Number($("ping-lat").value), lng: Number($("ping-lng").value) },
    });
    $("ping-msg").textContent = "Location updated";
    $("ping-msg").className = "ok";
  } catch (err) {
    $("ping-msg").textContent = err.message;
    $("ping-msg").className = "err";
  }
});

$("refresh-offers-btn").addEventListener("click", refreshOffers);

$("support-form").addEventListener("submit", async (e) => {
  e.preventDefault();
  try {
    const res = await api("/api/support/ask", {
      method: "POST",
      body: {
        question: $("support-q").value,
        orderId: $("support-order-id").value.trim(),
      },
    });
    $("support-answer").textContent = `${res.answer}\n\nDelay: ${res.delayReason}`;
  } catch (err) {
    $("support-answer").textContent = err.message;
  }
});

bootstrap();
