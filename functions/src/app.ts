import cors from "cors";
import express, { Express } from "express";
import { requireFirebaseAuth } from "./middleware/auth.js";
import { UserRateLimiter } from "./middleware/rateLimit.js";
import { ServiceProviders } from "./providers/interfaces.js";
import { createServiceProviders } from "./providers/registry.js";
import { createApiRouter } from "./routes/apiRouter.js";
import {
  FirestoreQuotaAndHistoryStore,
  InMemoryQuotaAndHistoryStore,
  QuotaAndHistoryStore
} from "./services/quotaAndHistoryService.js";

export interface AppDependencies {
  providers?: ServiceProviders;
  store?: QuotaAndHistoryStore;
  rateLimiter?: UserRateLimiter;
}

export function createApp(deps: AppDependencies = {}): Express {
  const app = express();
  const providers = deps.providers ?? createServiceProviders();
  const store =
    deps.store ??
    (process.env.USE_IN_MEMORY_STORE === "true" || process.env.NODE_ENV === "test"
      ? new InMemoryQuotaAndHistoryStore()
      : new FirestoreQuotaAndHistoryStore());
  const rateLimiter = deps.rateLimiter ?? new UserRateLimiter(45, 60_000);

  app.use(cors({ origin: true }));
  app.use(express.json({ limit: "10mb" }));

  app.get("/health", (_req, res) => {
    res.json({
      status: "ok",
      providers: {
        stt: providers.stt.name,
        llm: providers.llm.name,
        tts: providers.tts.name,
        pronunciation: providers.pronunciation.name
      }
    });
  });

  app.use(requireFirebaseAuth);
  app.use(rateLimiter.middleware);
  app.use(createApiRouter(providers, store));

  return app;
}
