import { NextFunction, Response } from "express";
import { AuthenticatedRequest } from "./auth.js";

export class UserRateLimiter {
  private readonly windows = new Map<string, number[]>();

  constructor(
    private readonly maxRequests: number = 30,
    private readonly windowMs: number = 60_000
  ) {}

  check(uid: string, nowMs: number = Date.now()): { allowed: boolean; retryAfterSec: number } {
    const cutoff = nowMs - this.windowMs;
    const timestamps = (this.windows.get(uid) ?? []).filter((ts) => ts > cutoff);

    if (timestamps.length >= this.maxRequests) {
      const oldest = timestamps[0] ?? nowMs;
      const retryAfterSec = Math.max(1, Math.ceil((oldest + this.windowMs - nowMs) / 1000));
      this.windows.set(uid, timestamps);
      return { allowed: false, retryAfterSec };
    }

    timestamps.push(nowMs);
    this.windows.set(uid, timestamps);
    return { allowed: true, retryAfterSec: 0 };
  }

  middleware = (req: AuthenticatedRequest, res: Response, next: NextFunction): void => {
    const uid = req.uid ?? req.ip ?? "anonymous";
    const result = this.check(uid);
    if (!result.allowed) {
      res.setHeader("Retry-After", String(result.retryAfterSec));
      res.status(429).json({
        error: "Too many requests. Please slow down and try again shortly.",
        retryAfterSeconds: result.retryAfterSec
      });
      return;
    }
    next();
  };
}
