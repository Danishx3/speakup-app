import { getApps, initializeApp } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";

export const FREE_DAILY_VOICE_LIMIT_SECONDS = 600; // 10 minutes per day

export interface QuotaCheckResult {
  allowed: boolean;
  usedSeconds: number;
  limitSeconds: number;
  remainingSeconds: number;
}

export interface QuotaAndHistoryStore {
  checkVoiceQuota(uid: string, dateKey?: string): Promise<QuotaCheckResult>;
  consumeVoiceQuota(uid: string, seconds: number, dateKey?: string): Promise<QuotaCheckResult>;
  recordSessionErrors(uid: string, sessionId: string, errorTypes: string[]): Promise<string[]>;
}

export function todayDateKey(now: Date = new Date()): string {
  return now.toISOString().slice(0, 10);
}

export class InMemoryQuotaAndHistoryStore implements QuotaAndHistoryStore {
  private readonly usage = new Map<string, number>();
  private readonly errorSessions = new Map<string, Set<string>>();

  async checkVoiceQuota(uid: string, dateKey: string = todayDateKey()): Promise<QuotaCheckResult> {
    const key = `${uid}:${dateKey}`;
    const used = this.usage.get(key) ?? 0;
    const remaining = Math.max(0, FREE_DAILY_VOICE_LIMIT_SECONDS - used);
    return {
      allowed: remaining > 0,
      usedSeconds: used,
      limitSeconds: FREE_DAILY_VOICE_LIMIT_SECONDS,
      remainingSeconds: remaining
    };
  }

  async consumeVoiceQuota(
    uid: string,
    seconds: number,
    dateKey: string = todayDateKey()
  ): Promise<QuotaCheckResult> {
    const key = `${uid}:${dateKey}`;
    const current = this.usage.get(key) ?? 0;
    const rounded = Math.max(0, Math.ceil(seconds));
    if (current >= FREE_DAILY_VOICE_LIMIT_SECONDS) {
      return {
        allowed: false,
        usedSeconds: current,
        limitSeconds: FREE_DAILY_VOICE_LIMIT_SECONDS,
        remainingSeconds: 0
      };
    }
    const updated = current + rounded;
    this.usage.set(key, updated);
    return {
      allowed: true,
      usedSeconds: updated,
      limitSeconds: FREE_DAILY_VOICE_LIMIT_SECONDS,
      remainingSeconds: Math.max(0, FREE_DAILY_VOICE_LIMIT_SECONDS - updated)
    };
  }

  async recordSessionErrors(
    uid: string,
    sessionId: string,
    errorTypes: string[]
  ): Promise<string[]> {
    const triggered: string[] = [];
    for (const type of new Set(errorTypes)) {
      const key = `${uid}:${type}`;
      const sessions = this.errorSessions.get(key) ?? new Set<string>();
      sessions.add(sessionId);
      this.errorSessions.set(key, sessions);
      if (sessions.size >= 3) {
        triggered.push(type);
      }
    }
    return triggered;
  }
}

export class FirestoreQuotaAndHistoryStore implements QuotaAndHistoryStore {
  private get db() {
    if (getApps().length === 0) {
      initializeApp();
    }
    return getFirestore();
  }

  async checkVoiceQuota(uid: string, dateKey: string = todayDateKey()): Promise<QuotaCheckResult> {
    const doc = await this.db.collection("users").doc(uid).collection("dailyUsage").doc(dateKey).get();
    const used = Number(doc.data()?.voiceSeconds ?? 0);
    const remaining = Math.max(0, FREE_DAILY_VOICE_LIMIT_SECONDS - used);
    return {
      allowed: remaining > 0,
      usedSeconds: used,
      limitSeconds: FREE_DAILY_VOICE_LIMIT_SECONDS,
      remainingSeconds: remaining
    };
  }

  async consumeVoiceQuota(
    uid: string,
    seconds: number,
    dateKey: string = todayDateKey()
  ): Promise<QuotaCheckResult> {
    const ref = this.db.collection("users").doc(uid).collection("dailyUsage").doc(dateKey);
    const rounded = Math.max(0, Math.ceil(seconds));

    return this.db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      const current = Number(snap.data()?.voiceSeconds ?? 0);
      if (current >= FREE_DAILY_VOICE_LIMIT_SECONDS) {
        return {
          allowed: false,
          usedSeconds: current,
          limitSeconds: FREE_DAILY_VOICE_LIMIT_SECONDS,
          remainingSeconds: 0
        };
      }
      const updated = current + rounded;
      tx.set(ref, { voiceSeconds: updated, updatedAtMs: Date.now() }, { merge: true });
      return {
        allowed: true,
        usedSeconds: updated,
        limitSeconds: FREE_DAILY_VOICE_LIMIT_SECONDS,
        remainingSeconds: Math.max(0, FREE_DAILY_VOICE_LIMIT_SECONDS - updated)
      };
    });
  }

  async recordSessionErrors(
    uid: string,
    sessionId: string,
    errorTypes: string[]
  ): Promise<string[]> {
    const triggered: string[] = [];
    for (const errorType of new Set(errorTypes)) {
      const ref = this.db.collection("users").doc(uid).collection("errorStats").doc(errorType);
      const snap = await ref.get();
      const existing = (snap.data()?.sessionIds as string[] | undefined) ?? [];
      const updatedSessions = Array.from(new Set([...existing, sessionId]));
      const extraDrillRequired = updatedSessions.length >= 3;
      await ref.set(
        {
          errorType,
          sessionIds: updatedSessions,
          sessionCount: updatedSessions.length,
          extraDrillRequired,
          updatedAtMs: Date.now()
        },
        { merge: true }
      );
      if (extraDrillRequired) {
        triggered.push(errorType);
      }
    }
    return triggered;
  }
}
