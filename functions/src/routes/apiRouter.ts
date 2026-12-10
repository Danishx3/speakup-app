import { Request, Response, Router } from "express";
import { z } from "zod";
import { AuthenticatedRequest } from "../middleware/auth.js";
import {
  DRILL_CHECKER_TEMPLATE,
  FEEDBACK_REPORT_TEMPLATE,
  fillTemplate,
  FREE_TALK_COACH_TEMPLATE,
  FREE_TALK_GRAMMAR_TIP_TEMPLATE,
  PLACEMENT_TEST_TEMPLATE,
  ROLE_PLAY_TUTOR_TEMPLATE
} from "../prompts/templates.js";
import { AccentCode, LlmMessage, ServiceProviders } from "../providers/interfaces.js";
import { QuotaAndHistoryStore } from "../services/quotaAndHistoryService.js";
import { checkContentSafety } from "../utils/contentFilter.js";
import { computeFluencyFromTimestamps } from "../utils/fluencyScorer.js";
import {
  completeAndValidateJson,
  DrillCheckSchema,
  FeedbackReportSchema,
  GrammarTipSchema,
  PlacementResultSchema
} from "../utils/jsonSchemaRunner.js";
import { parseMultipartAudio } from "../utils/multipartParser.js";
import { StreamingSentenceSplitter } from "../utils/sentenceSplitter.js";

const ChatRequestSchema = z.object({
  transcript: z.string().min(1),
  history: z
    .array(
      z.object({
        role: z.enum(["user", "assistant"]),
        content: z.string()
      })
    )
    .default([]),
  level: z.string().default("B1"),
  patterns: z.array(z.string()).default([]),
  character: z.string().default("Sam"),
  characterPersonality: z.string().default("Friendly conversation partner"),
  situation: z.string().default("Everyday casual conversation"),
  learnerGoal: z.string().default("Speak naturally using the target patterns"),
  maxTurns: z.number().int().positive().default(8),
  accent: z.enum(["en-US", "en-GB"]).default("en-US"),
  speed: z.number().min(0.5).max(1.5).default(1.0),
  mode: z.enum(["roleplay", "freetalk"]).default("roleplay")
});

const TtsRequestSchema = z.object({
  text: z.string().min(1).max(2000),
  accent: z.enum(["en-US", "en-GB"]).default("en-US"),
  speed: z.number().min(0.5).max(1.5).default(1.0)
});

const DrillCheckRequestSchema = z.object({
  pattern: z.string().min(1),
  drillPrompt: z.string().min(1),
  transcript: z.string().min(1)
});

const FeedbackRequestSchema = z.object({
  sessionId: z.string().optional(),
  level: z.string().default("B1"),
  patterns: z.array(z.string()).default([]),
  vocabulary: z.array(z.string()).default([]),
  transcript: z.string().min(1),
  words: z
    .array(
      z.object({
        word: z.string(),
        start: z.number(),
        end: z.number(),
        confidence: z.number().default(1.0)
      })
    )
    .optional(),
  wpm: z.number().optional(),
  pauseCount: z.number().optional(),
  fillers: z.array(z.string()).optional()
});

const PlacementRequestSchema = z.object({
  questions: z.array(z.string()).min(1),
  answers: z.array(z.string()).min(1),
  fluencyData: z.string().default("Average pace")
});

async function extractAudioAndFields(req: Request): Promise<{
  audioBuffer: Buffer;
  mimeType: string;
  fields: Record<string, string>;
}> {
  const contentType = req.header("content-type") ?? "";
  if (contentType.includes("multipart/form-data")) {
    return parseMultipartAudio(req);
  }
  const body = req.body as {
    audioBase64?: string;
    mimeType?: string;
    language?: string;
    referenceText?: string;
    accent?: string;
  };
  const audioBuffer = body?.audioBase64 ? Buffer.from(body.audioBase64, "base64") : Buffer.alloc(0);
  const fields: Record<string, string> = {};
  if (body?.language) fields.language = body.language;
  if (body?.referenceText) fields.referenceText = body.referenceText;
  if (body?.accent) fields.accent = body.accent;
  return {
    audioBuffer,
    mimeType: body?.mimeType ?? "audio/wav",
    fields
  };
}

export function createApiRouter(
  providers: ServiceProviders,
  store: QuotaAndHistoryStore
): Router {
  const router = Router();

  // 1. POST /stt — Speech-to-text (raw transcript + word timestamps + fluency)
  router.post("/stt", async (req: AuthenticatedRequest, res: Response) => {
    const uid = req.uid ?? "anonymous";
    try {
      const quota = await store.checkVoiceQuota(uid);
      if (!quota.allowed) {
        res.status(429).json({
          error: "Daily free voice practice limit (10 minutes) reached.",
          code: "daily_limit_reached",
          quota
        });
        return;
      }

      const { audioBuffer, mimeType, fields } = await extractAudioAndFields(req);
      if (audioBuffer.length === 0) {
        res.status(400).json({ error: "Empty audio recording received." });
        return;
      }

      const sttResult = await providers.stt.transcribe(
        audioBuffer,
        mimeType,
        fields.language ?? "en"
      );

      if (!sttResult.transcript.trim()) {
        res.status(422).json({
          error: "I couldn't hear that clearly, please try again.",
          code: "empty_or_noisy_audio"
        });
        return;
      }

      const fluency = computeFluencyFromTimestamps(sttResult.words, sttResult.durationSeconds);
      const updatedQuota = await store.consumeVoiceQuota(uid, sttResult.durationSeconds || 3);

      res.json({
        transcript: sttResult.transcript,
        words: sttResult.words,
        durationSeconds: sttResult.durationSeconds,
        fluency,
        quota: updatedQuota
      });
    } catch (err) {
      res.status(500).json({
        error: err instanceof Error ? err.message : "STT processing failed."
      });
    }
  });

  // 2. POST /chat — Streaming Claude Haiku + per-sentence TTS audio chunks
  router.post("/chat", async (req: AuthenticatedRequest, res: Response) => {
    const uid = req.uid ?? "anonymous";
    const parsed = ChatRequestSchema.safeParse(req.body);
    if (!parsed.success) {
      res.status(400).json({ error: "Invalid chat request.", details: parsed.error.flatten() });
      return;
    }

    const quota = await store.checkVoiceQuota(uid);
    if (!quota.allowed) {
      res.status(429).json({
        error: "Daily free voice practice limit (10 minutes) reached.",
        code: "daily_limit_reached",
        quota
      });
      return;
    }

    const input = parsed.data;
    res.setHeader("Content-Type", "application/x-ndjson; charset=utf-8");
    res.setHeader("Cache-Control", "no-cache");
    res.setHeader("Transfer-Encoding", "chunked");
    res.flushHeaders?.();

    const writeEvent = (payload: Record<string, unknown>) => {
      res.write(`${JSON.stringify(payload)}\n`);
    };

    try {
      // Content safety check before sending to LLM
      const safety = checkContentSafety(input.transcript);
      if (!safety.allowed && safety.redirectReply) {
        writeEvent({ type: "text_delta", text: safety.redirectReply });
        const tts = await providers.tts.synthesize({
          text: safety.redirectReply,
          accent: input.accent as AccentCode,
          speed: input.speed
        });
        writeEvent({
          type: "audio_chunk",
          index: 0,
          sentence: safety.redirectReply,
          mimeType: tts.mimeType,
          audioBase64: tts.audioBuffer.toString("base64")
        });
        writeEvent({ type: "done", fullReply: safety.redirectReply, filtered: true });
        res.end();
        return;
      }

      const systemPrompt =
        input.mode === "freetalk"
          ? fillTemplate(FREE_TALK_COACH_TEMPLATE, {
              character: input.character,
              characterPersonality: input.characterPersonality,
              situation: input.situation,
              level: input.level
            })
          : fillTemplate(ROLE_PLAY_TUTOR_TEMPLATE, {
              character: input.character,
              characterPersonality: input.characterPersonality,
              situation: input.situation,
              level: input.level,
              patterns: input.patterns.join(", "),
              learnerGoal: input.learnerGoal,
              maxTurns: input.maxTurns
            });

      const grammarTipPromise =
        input.mode === "freetalk"
          ? completeAndValidateJson(
              providers.llm,
              "claude-haiku-5-5",
              fillTemplate(FREE_TALK_GRAMMAR_TIP_TEMPLATE, {
                level: input.level,
                transcript: input.transcript
              }),
              GrammarTipSchema
            ).catch(() => null)
          : Promise.resolve(null);

      const messages: LlmMessage[] = [
        ...input.history,
        { role: "user", content: input.transcript }
      ];

      const splitter = new StreamingSentenceSplitter();
      let fullReply = "";
      let chunkIndex = 0;

      // Serialize TTS synthesis so chunks arrive strictly in sentence order
      let ttsChain: Promise<void> = Promise.resolve();
      const enqueueSentenceTts = (sentence: string) => {
        const currentIndex = chunkIndex++;
        ttsChain = ttsChain.then(async () => {
          const tts = await providers.tts.synthesize({
            text: sentence,
            accent: input.accent as AccentCode,
            speed: input.speed
          });
          writeEvent({
            type: "audio_chunk",
            index: currentIndex,
            sentence,
            mimeType: tts.mimeType,
            audioBase64: tts.audioBuffer.toString("base64")
          });
        });
      };

      for await (const delta of providers.llm.stream({
        model: "claude-haiku-5-5",
        systemPrompt,
        messages,
        maxTokens: 320,
        temperature: 0.65
      })) {
        fullReply += delta;
        writeEvent({ type: "text_delta", text: delta });

        const completedSentences = splitter.push(delta);
        for (const sentence of completedSentences) {
          enqueueSentenceTts(sentence);
        }
      }

      const remainder = splitter.flush();
      if (remainder) {
        enqueueSentenceTts(remainder);
      }

      await ttsChain;
      const grammarTip = await grammarTipPromise;
      if (grammarTip && grammarTip.hasMistake) {
        writeEvent({
          type: "grammar_tip",
          hasMistake: true,
          original: grammarTip.original,
          corrected: grammarTip.corrected,
          tip: grammarTip.tip,
          errorType: grammarTip.errorType
        });
      }
      writeEvent({ type: "done", fullReply: fullReply.trim(), filtered: false });
      res.end();
    } catch (err) {
      writeEvent({
        type: "error",
        error: err instanceof Error ? err.message : "Chat stream failed."
      });
      res.end();
    }
  });

  // 3. POST /tts — Synthesize speech audio
  router.post("/tts", async (req: Request, res: Response) => {
    const parsed = TtsRequestSchema.safeParse(req.body);
    if (!parsed.success) {
      res.status(400).json({ error: "Invalid TTS request.", details: parsed.error.flatten() });
      return;
    }

    try {
      const result = await providers.tts.synthesize({
        text: parsed.data.text,
        accent: parsed.data.accent,
        speed: parsed.data.speed
      });
      res.setHeader("Content-Type", result.mimeType);
      res.send(result.audioBuffer);
    } catch (err) {
      res.status(500).json({
        error: err instanceof Error ? err.message : "TTS synthesis failed."
      });
    }
  });

  // 4. POST /drill-check — Check one drill answer using Claude Haiku + JSON schema retry
  router.post("/drill-check", async (req: Request, res: Response) => {
    const parsed = DrillCheckRequestSchema.safeParse(req.body);
    if (!parsed.success) {
      res.status(400).json({ error: "Invalid drill-check request.", details: parsed.error.flatten() });
      return;
    }

    try {
      const prompt = fillTemplate(DRILL_CHECKER_TEMPLATE, {
        pattern: parsed.data.pattern,
        drillPrompt: parsed.data.drillPrompt,
        transcript: parsed.data.transcript
      });

      const result = await completeAndValidateJson(
        providers.llm,
        "claude-haiku-5-5",
        prompt,
        DrillCheckSchema
      );
      res.json(result);
    } catch (err) {
      res.status(502).json({
        error: err instanceof Error ? err.message : "Drill check failed."
      });
    }
  });

  // 5. POST /feedback — Full session report using Claude Sonnet + error history tracking
  router.post("/feedback", async (req: AuthenticatedRequest, res: Response) => {
    const uid = req.uid ?? "anonymous";
    const parsed = FeedbackRequestSchema.safeParse(req.body);
    if (!parsed.success) {
      res.status(400).json({ error: "Invalid feedback request.", details: parsed.error.flatten() });
      return;
    }

    try {
      const data = parsed.data;
      const computedFluency = data.words ? computeFluencyFromTimestamps(data.words) : null;
      const wpm = data.wpm ?? computedFluency?.wpm ?? 0;
      const pauseCount = data.pauseCount ?? computedFluency?.pauseCount ?? 0;
      const fillerSummary =
        data.fillers?.join(", ") ||
        (computedFluency
          ? Object.entries(computedFluency.fillers)
              .map(([k, v]) => `${k} (${v})`)
              .join(", ") || "none"
          : "none");

      const prompt = fillTemplate(FEEDBACK_REPORT_TEMPLATE, {
        level: data.level,
        patterns: data.patterns.join(", "),
        vocabulary: data.vocabulary.join(", "),
        transcript: data.transcript,
        wpm,
        pauseCount,
        fillers: fillerSummary
      });

      const report = await completeAndValidateJson(
        providers.llm,
        "claude-sonnet-5-5",
        prompt,
        FeedbackReportSchema
      );

      const sessionId = data.sessionId ?? `session-${Date.now()}`;
      const errorTypes = report.topMistakes.map((m) => m.errorType);
      const extraDrillsTriggered = await store.recordSessionErrors(uid, sessionId, errorTypes);

      res.json({
        ...report,
        sessionId,
        wpm,
        pauseCount,
        extraDrillsTriggered
      });
    } catch (err) {
      res.status(502).json({
        error: err instanceof Error ? err.message : "Feedback report generation failed."
      });
    }
  });

  // 6. POST /pronunciation — Azure Speech Pronunciation Assessment
  router.post("/pronunciation", async (req: AuthenticatedRequest, res: Response) => {
    const uid = req.uid ?? "anonymous";
    try {
      const quota = await store.checkVoiceQuota(uid);
      if (!quota.allowed) {
        res.status(429).json({
          error: "Daily free voice practice limit (10 minutes) reached.",
          code: "daily_limit_reached",
          quota
        });
        return;
      }

      const { audioBuffer, mimeType, fields } = await extractAudioAndFields(req);
      const referenceText = fields.referenceText?.trim() ?? "";
      if (audioBuffer.length === 0 || !referenceText) {
        res.status(400).json({ error: "Both audio and referenceText are required." });
        return;
      }

      const accent: AccentCode = fields.accent === "en-GB" ? "en-GB" : "en-US";
      const result = await providers.pronunciation.assess(
        audioBuffer,
        mimeType,
        referenceText,
        accent
      );
      await store.consumeVoiceQuota(uid, 3);

      res.json(result);
    } catch (err) {
      res.status(500).json({
        error: err instanceof Error ? err.message : "Pronunciation assessment failed."
      });
    }
  });

  // 7. POST /placement — Placement test assessment using Claude Sonnet
  router.post("/placement", async (req: Request, res: Response) => {
    const parsed = PlacementRequestSchema.safeParse(req.body);
    if (!parsed.success) {
      res.status(400).json({ error: "Invalid placement request.", details: parsed.error.flatten() });
      return;
    }

    try {
      const prompt = fillTemplate(PLACEMENT_TEST_TEMPLATE, {
        questions: JSON.stringify(parsed.data.questions),
        answers: JSON.stringify(parsed.data.answers),
        fluencyData: parsed.data.fluencyData
      });

      const result = await completeAndValidateJson(
        providers.llm,
        "claude-sonnet-5-5",
        prompt,
        PlacementResultSchema
      );
      res.json(result);
    } catch (err) {
      res.status(502).json({
        error: err instanceof Error ? err.message : "Placement assessment failed."
      });
    }
  });

  return router;
}
