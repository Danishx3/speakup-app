import assert from "node:assert/strict";
import { AddressInfo } from "node:net";
import test from "node:test";
import { createApp } from "../src/app.js";
import { UserRateLimiter } from "../src/middleware/rateLimit.js";
import {
  MockLlmProvider,
  MockPronunciationProvider,
  MockSttProvider,
  MockTtsProvider
} from "../src/providers/mockProviders.js";
import { InMemoryQuotaAndHistoryStore } from "../src/services/quotaAndHistoryService.js";

function withServer(
  rateLimiter: UserRateLimiter = new UserRateLimiter(100, 60_000),
  store: InMemoryQuotaAndHistoryStore = new InMemoryQuotaAndHistoryStore()
) {
  process.env.NODE_ENV = "test";
  process.env.ALLOW_DEV_USER = "true";

  const app = createApp({
    providers: {
      stt: new MockSttProvider(),
      llm: new MockLlmProvider(),
      tts: new MockTtsProvider(),
      pronunciation: new MockPronunciationProvider()
    },
    store,
    rateLimiter
  });

  const server = app.listen(0);
  const port = (server.address() as AddressInfo).port;
  return {
    baseUrl: `http://127.0.0.1:${port}`,
    close: () => new Promise<void>((resolve) => server.close(() => resolve()))
  };
}

test("all 7 backend endpoints work end-to-end with mock providers", async () => {
  const store = new InMemoryQuotaAndHistoryStore();
  const { baseUrl, close } = withServer(undefined, store);

  try {
    const headers = {
      "Content-Type": "application/json",
      "X-Dev-User-Id": "user-1"
    };

    // 1. /stt
    const dummyAudio = Buffer.from("RIFF0000WAVEfmt ").toString("base64");
    const sttRes = await fetch(`${baseUrl}/stt`, {
      method: "POST",
      headers,
      body: JSON.stringify({ audioBase64: dummyAudio, mimeType: "audio/wav" })
    });
    assert.equal(sttRes.status, 200);
    const sttJson = (await sttRes.json()) as { transcript: string; words: unknown[]; fluency: { pauseCount: number } };
    assert.ok(sttJson.transcript.includes("never went"));
    assert.ok(sttJson.words.length > 0);

    // 2. /chat (streaming NDJSON with text_delta + audio_chunk + done)
    const chatRes = await fetch(`${baseUrl}/chat`, {
      method: "POST",
      headers,
      body: JSON.stringify({
        transcript: "I have never went to Kyoto.",
        patterns: ["I've never…"],
        character: "Sam"
      })
    });
    assert.equal(chatRes.status, 200);
    const rawNdjson = await chatRes.text();
    const events = rawNdjson
      .trim()
      .split("\n")
      .map((line) => JSON.parse(line) as { type: string; audioBase64?: string });
    assert.ok(events.some((e) => e.type === "text_delta"));
    assert.ok(events.some((e) => e.type === "audio_chunk" && Boolean(e.audioBase64)));
    assert.ok(events.some((e) => e.type === "done"));

    // 2b. /chat in freetalk mode emits grammar_tip correction
    const ftRes = await fetch(`${baseUrl}/chat`, {
      method: "POST",
      headers,
      body: JSON.stringify({
        transcript: "I have never went to Kyoto.",
        mode: "freetalk"
      })
    });
    assert.equal(ftRes.status, 200);
    const ftEvents = (await ftRes.text())
      .trim()
      .split("\n")
      .map((line) => JSON.parse(line) as { type: string; hasMistake?: boolean; corrected?: string });
    assert.ok(ftEvents.some((e) => e.type === "grammar_tip" && e.hasMistake === true && Boolean(e.corrected)));

    // 3. /tts
    const ttsRes = await fetch(`${baseUrl}/tts`, {
      method: "POST",
      headers,
      body: JSON.stringify({ text: "Have you ever tried sushi?", accent: "en-GB", speed: 0.8 })
    });
    assert.equal(ttsRes.status, 200);
    const ttsBytes = Buffer.from(await ttsRes.arrayBuffer());
    assert.ok(ttsBytes.length > 44);

    // 4. /drill-check
    const drillRes = await fetch(`${baseUrl}/drill-check`, {
      method: "POST",
      headers,
      body: JSON.stringify({
        pattern: "I've never…",
        drillPrompt: "Say something you haven't done.",
        transcript: "I have never been to Kyoto."
      })
    });
    assert.equal(drillRes.status, 200);
    const drillJson = (await drillRes.json()) as { isCorrect: boolean; usedPattern: boolean };
    assert.equal(drillJson.isCorrect, true);

    // 5. /feedback across 3 sessions triggers extraDrillsTriggered for "tense"
    for (let s = 1; s <= 3; s++) {
      const fbRes = await fetch(`${baseUrl}/feedback`, {
        method: "POST",
        headers,
        body: JSON.stringify({
          sessionId: `sess-${s}`,
          level: "B1",
          patterns: ["I've never…"],
          vocabulary: ["memorable"],
          transcript: "LEARNER: I have never went to Kyoto."
        })
      });
      assert.equal(fbRes.status, 200);
      const fbJson = (await fbRes.json()) as { overallScore: number; extraDrillsTriggered: string[] };
      assert.equal(fbJson.overallScore, 84);
      if (s === 3) {
        assert.ok(fbJson.extraDrillsTriggered.includes("tense"));
      }
    }

    // 6. /pronunciation
    const pronRes = await fetch(`${baseUrl}/pronunciation`, {
      method: "POST",
      headers,
      body: JSON.stringify({
        audioBase64: dummyAudio,
        mimeType: "audio/wav",
        referenceText: "I have never been to Kyoto"
      })
    });
    assert.equal(pronRes.status, 200);
    const pronJson = (await pronRes.json()) as { words: Array<{ word: string; needsAttention: boolean }> };
    assert.equal(pronJson.words.length, 6);
    assert.equal(pronJson.words[2].needsAttention, true);

    // 7. /placement
    const placeRes = await fetch(`${baseUrl}/placement`, {
      method: "POST",
      headers,
      body: JSON.stringify({
        questions: ["Q1"],
        answers: ["I've never traveled solo."]
      })
    });
    assert.equal(placeRes.status, 200);
    const placeJson = (await placeRes.json()) as { level: string };
    assert.equal(placeJson.level, "B1");
  } finally {
    await close();
  }
});

test("enforces 10-minute daily quota and per-user rate limit", async () => {
  const store = new InMemoryQuotaAndHistoryStore();
  await store.consumeVoiceQuota("quota-user", 600);
  const limiter = new UserRateLimiter(2, 60_000);
  const { baseUrl, close } = withServer(limiter, store);

  try {
    const headers = {
      "Content-Type": "application/json",
      "X-Dev-User-Id": "quota-user"
    };
    const dummyAudio = Buffer.from("RIFF0000").toString("base64");

    const r1 = await fetch(`${baseUrl}/stt`, {
      method: "POST",
      headers,
      body: JSON.stringify({ audioBase64: dummyAudio })
    });
    assert.equal(r1.status, 429);

    const r2 = await fetch(`${baseUrl}/tts`, {
      method: "POST",
      headers,
      body: JSON.stringify({ text: "Hi" })
    });
    assert.equal(r2.status, 200);

    // 3rd request within window hits UserRateLimiter (max 2)
    const r3 = await fetch(`${baseUrl}/tts`, {
      method: "POST",
      headers,
      body: JSON.stringify({ text: "Hi again" })
    });
    assert.equal(r3.status, 429);
  } finally {
    await close();
  }
});
