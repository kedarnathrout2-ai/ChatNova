"use strict";

/**
 * The only file that talks to the AI provider.
 *
 * The API key is never written in this file. It comes from the Firebase secret
 * AI_API_KEY (bound in assistant/index.js) or from the AI_API_KEY environment variable.
 * If neither is set, every call stops with a clear "not configured" error.
 *
 * The HTTP shape is OpenAI-compatible (chat completions and image edits).
 * Base URL and model names can be changed with environment variables, see README.md.
 * Provider error text is never passed on to the app or to the logs.
 */

const { HttpsError } = require("firebase-functions/v2/https");

const BASE_URL = (process.env.AI_BASE_URL || "https://api.openai.com/v1").replace(/\/+$/, "");
const CHAT_MODEL = process.env.AI_CHAT_MODEL || "gpt-4o-mini";
const IMAGE_MODEL = process.env.AI_IMAGE_MODEL || "gpt-image-1";
const TIMEOUT_MS = 90 * 1000;

class ProviderError extends Error {
  constructor(code) {
    super(code);
    this.code = code;
  }
}

function readKey(secret) {
  let value = "";
  try {
    value = secret ? secret.value() : "";
  } catch (e) {
    value = "";
  }
  return String(value || process.env.AI_API_KEY || "").trim();
}

/** Returns the key, or throws the "not configured" error. */
function requireKey(secret) {
  const key = readKey(secret);
  if (!key) {
    throw new HttpsError(
      "failed-precondition",
      "AI is not configured: the AI_API_KEY secret is not set on the server."
    );
  }
  return key;
}

async function callProvider(path, key, init) {
  let res;
  try {
    res = await fetch(BASE_URL + path, {
      ...init,
      headers: { Authorization: "Bearer " + key, ...(init.headers || {}) },
      signal: AbortSignal.timeout(TIMEOUT_MS),
    });
  } catch (e) {
    throw new ProviderError("unreachable");
  }
  if (!res.ok) {
    throw new ProviderError(res.status === 429 ? "busy" : "failed");
  }
  try {
    return await res.json();
  } catch (e) {
    throw new ProviderError("failed");
  }
}

/**
 * messages: [{ role: "system" | "user" | "assistant", content: string }]
 * Returns the reply text.
 */
async function chatReply(secret, messages) {
  const key = requireKey(secret);
  const data = await callProvider("/chat/completions", key, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      model: CHAT_MODEL,
      messages,
      max_tokens: 700,
      temperature: 0.4,
    }),
  });
  const text =
    data && data.choices && data.choices[0] && data.choices[0].message
      ? data.choices[0].message.content
      : "";
  if (typeof text !== "string" || !text.trim()) {
    throw new ProviderError("empty");
  }
  return text.trim();
}

/**
 * imageBytes: Buffer of a JPEG. instruction: short text.
 * Returns a Buffer with the edited image (PNG).
 */
async function editImage(secret, imageBytes, instruction) {
  const key = requireKey(secret);
  const form = new FormData();
  form.append("model", IMAGE_MODEL);
  form.append("prompt", instruction);
  form.append("image", new Blob([imageBytes], { type: "image/jpeg" }), "source.jpg");
  const data = await callProvider("/images/edits", key, {
    method: "POST",
    body: form,
  });
  const b64 = data && data.data && data.data[0] ? data.data[0].b64_json : "";
  if (typeof b64 !== "string" || !b64) {
    throw new ProviderError("empty");
  }
  return Buffer.from(b64, "base64");
}

module.exports = { ProviderError, requireKey, chatReply, editImage };
