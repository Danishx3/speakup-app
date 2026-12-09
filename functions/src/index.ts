import { onRequest } from "firebase-functions/v2/https";
import { createApp } from "./app.js";
import { REQUIRED_BACKEND_SECRETS } from "./config/secrets.js";

let cachedApp: ReturnType<typeof createApp> | null = null;

export const api = onRequest(
  {
    region: "us-central1",
    timeoutSeconds: 120,
    memory: "512MiB",
    secrets: REQUIRED_BACKEND_SECRETS
  },
  (req, res) => {
    if (!cachedApp) {
      cachedApp = createApp();
    }
    return cachedApp(req, res);
  }
);
