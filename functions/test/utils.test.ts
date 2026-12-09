import assert from "node:assert/strict";
import test from "node:test";
import { GeminiLlmProvider } from "../src/providers/geminiLlm.js";
import { LlmProvider, LlmRequest, SttProvider } from "../src/providers/interfaces.js";
import { SttBackedPronunciationProvider } from "../src/providers/sttPronunciation.js";
import { checkContentSafety } from "../src/utils/contentFilter.js";
import { computeFluencyFromTimestamps } from "../src/utils/fluencyScorer.js";
import {
  completeAndValidateJson,
  DrillCheckSchema,
  stripMarkdownCodeFences
} from "../src/utils/jsonSchemaRunner.js";
import { StreamingSentenceSplitter } from "../src/utils/sentenceSplitter.js";

test("computeFluencyFromTimestamps calculates WPM, >2s pauses, and filler counts", () => {
  const words = [
    { word: "Um", start: 0.0, end: 0.4, confidence: 0.9 },
    { word: "I", start: 0.5, end: 0.7, confidence: 0.99 },
    { word: "you", start: 3.1, end: 3.3, confidence: 0.95 }, // 2.4s pause!
    { word: "know", start: 3.31, end: 3.6, confidence: 0.95 },
    { word: "like", start: 3.7, end: 4.0, confidence: 0.92 },
    { word: "traveling", start: 4.1, end: 4.8, confidence: 0.97 }
  ];

  const metrics = computeFluencyFromTimestamps(words, 6.0);
  assert.equal(metrics.wpm, 60);
  assert.equal(metrics.pauseCount, 1);
  assert.equal(metrics.fillers["um"], 1);
  assert.equal(metrics.fillers["you know"], 1);
  assert.equal(metrics.fillers["like"], 1);
  assert.equal(metrics.totalFillerCount, 3);
});

test("StreamingSentenceSplitter emits complete sentences on boundaries and flushes tail", () => {
  const splitter = new StreamingSentenceSplitter();
  assert.deepEqual(splitter.push("Hello there"), []);
  assert.deepEqual(splitter.push("! How are "), ["Hello there!"]);
  assert.deepEqual(splitter.push("you doing today? Let's "), ["How are you doing today?"]);
  assert.equal(splitter.flush(), "Let's");
});

test("stripMarkdownCodeFences strips json fences and completeAndValidateJson retries once", async () => {
  const fenced = "```json\n{\"ok\": true}\n```";
  assert.equal(stripMarkdownCodeFences(fenced), "{\"ok\": true}");

  let calls = 0;
  const flakyLlm: LlmProvider = {
    name: "flaky",
    async complete(_req: LlmRequest) {
      calls++;
      if (calls === 1) {
        return "not valid json";
      }
      return "```json\n{\"isCorrect\": true, \"usedPattern\": true, \"correctedSentence\": \"Have you ever been there?\", \"tip\": \"Nice job!\"}\n```";
    },
    async *stream() {
      yield "";
    }
  };

  const result = await completeAndValidateJson(
    flakyLlm,
    "claude-haiku-5-5",
    "prompt",
    DrillCheckSchema
  );

  assert.equal(calls, 2);
  assert.equal(result.isCorrect, true);
  assert.equal(result.usedPattern, true);
});

test("checkContentSafety allows normal practice and redirects abusive input", () => {
  assert.equal(checkContentSafety("I've never been to London before.").allowed, true);
  const blocked = checkContentSafety("fuck you");
  assert.equal(blocked.allowed, false);
  assert.ok(blocked.redirectReply?.includes("English practice"));
});

test("GeminiLlmProvider parses SSE stream on Generative Language API", async () => {
  const originalFetch = globalThis.fetch;
  const calledUrls: string[] = [];

  globalThis.fetch = (async (input: string | URL | Request) => {
    const url = String(input);
    calledUrls.push(url);
    const sseBody = [
      `data: ${JSON.stringify({ candidates: [{ content: { parts: [{ text: "Hi friend! " }] } }] })}`,
      `data: ${JSON.stringify({ candidates: [{ content: { parts: [{ text: "How is your day?" }] } }] })}`
    ].join("\n");
    return new Response(sseBody, { status: 200 });
  }) as typeof fetch;

  try {
    const provider = new GeminiLlmProvider("AQ.testkey", "gemini-3.5-flash-lite", "gemini-3.5-flash-lite");
    let collected = "";
    for await (const delta of provider.stream({
      model: "claude-haiku-5-5",
      messages: [{ role: "user", content: "Hello" }]
    })) {
      collected += delta;
    }
    assert.equal(collected, "Hi friend! How is your day?");
    assert.ok(calledUrls[0].startsWith("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:streamGenerateContent?alt=sse"));
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test("SttBackedPronunciationProvider scores matched vs missed words without Azure", async () => {
  const stt: SttProvider = {
    name: "fake-dg",
    async transcribe() {
      return {
        transcript: "I have never to Kyoto",
        durationSeconds: 2.5,
        words: [
          { word: "I", start: 0.1, end: 0.2, confidence: 0.98 },
          { word: "have", start: 0.2, end: 0.4, confidence: 0.96 },
          { word: "never", start: 0.4, end: 0.7, confidence: 0.95 },
          { word: "to", start: 0.9, end: 1.0, confidence: 0.99 },
          { word: "Kyoto", start: 1.0, end: 1.5, confidence: 0.92 }
        ]
      };
    }
  };

  const provider = new SttBackedPronunciationProvider(stt);
  const result = await provider.assess(Buffer.from("wav"), "audio/wav", "I have never been to Kyoto");
  assert.equal(result.words.length, 6);
  const beenScore = result.words.find((w) => w.word === "been");
  assert.ok(beenScore && beenScore.needsAttention);
  assert.ok(result.words[0].accuracyScore >= 90);
});
