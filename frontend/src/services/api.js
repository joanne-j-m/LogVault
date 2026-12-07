const BASE = "http://localhost:8080/api";

async function request(path, options = {}) {
  const res = await fetch(BASE + path, options);
  let body = null;
  try {
    body = await res.json();
  } catch {
    /* empty or non-JSON response */
  }
  if (!res.ok) {
    throw new Error((body && body.error) || `Request failed (${res.status})`);
  }
  return body;
}

const get = (path) => request(path);
const post = (path) => request(path, { method: "POST" });

export const api = {
  health: () => get("/health"),
  stats: () => get("/stats"),
  devices: () => get("/devices"),
  device: (id) => get(`/devices/${encodeURIComponent(id)}`),
  risk: () => get("/risk"),
  alerts: (limit = 50) => get(`/alerts?limit=${limit}`),
  logs: (params = {}) => get("/logs?" + new URLSearchParams(params).toString()),
  timeline: (params = {}) => get("/timeline?" + new URLSearchParams(params).toString()),

  // simulator controls (added to the UI in a later step)
  simDevices: () => get("/simulator/devices"),
  simCreate: (params = {}) => post("/simulator/devices?" + new URLSearchParams(params)),
  simAction: (id, action, params = {}) =>
    post(`/simulator/devices/${encodeURIComponent(id)}/${action}?` + new URLSearchParams(params)),
  simRemove: (id) =>
    request(`/simulator/devices/${encodeURIComponent(id)}`, { method: "DELETE" }),
};