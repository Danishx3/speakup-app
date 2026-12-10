import { z } from "zod";
import { LlmModelId, LlmProvider } from "../providers/interfaces.js";

/**
 * Strips markdown code fences (```json ... ``` or ``` ... ```) before parsing JSON.
 */
export function stripMarkdownCodeFences(raw: string): string {
  const trimmed = raw.trim();
  const fenceMatch = trimmed.match(/^```(?:json)?\s*([\s\S]*?)\s*```$/i);
  if (fenceMatch && fenceMatch[1]) {
    return fenceMatch[1].trim();
  }
  return trimmed;
}

/**
 * Calls an LLM, strips markdown code fences, parses JSON, validates with a Zod schema,
 * and retries once on invalid JSON or schema mismatch.
 */
export async function completeAndValidateJson<T>(
  llm: LlmProvider,
  model: LlmModelId,
  prompt: string,
  schema: z.ZodType<T>
): Promise<T> {
  let lastError: unknown;
  let lastRaw = "";

  for (let attempt = 0; attempt < 2; attempt++) {
    const messages =
      attempt === 0
        ? [{ role: "user" as const, content: prompt }]
        : [
            { role: "user" as const, content: prompt },
            { role: "assistant" as const, content: lastRaw },
            {
              role: "user" as const,
              content:
                "Your previous response was not valid JSON matching the required schema. Reply ONLY with valid raw JSON, no markdown code fences or extra text."
            }
          ];

    lastRaw = await llm.complete({
      model,
      messages,
      temperature: 0.2
    });

    try {
      const cleaned = stripMarkdownCodeFences(lastRaw);
      const parsed = JSON.parse(cleaned);
      return schema.parse(parsed);
    } catch (err) {
      lastError = err;
    }
  }

  throw new Error(
    `Failed to obtain valid schema-compliant JSON after retry: ${
      lastError instanceof Error ? lastError.message : String(lastError)
    }`
  );
}

export const DrillCheckSchema = z.object({
  isCorrect: z.boolean(),
  usedPattern: z.boolean(),
  correctedSentence: z.string(),
  tip: z.string()
});

export const ErrorTypeSchema = z.enum([
  "tense",
  "article",
  "preposition",
  "agreement",
  "word_choice",
  "word_order",
  "other"
]);

export const FeedbackReportSchema = z.object({
  overallScore: z.number().min(0).max(100),
  scores: z.object({
    grammar: z.number().min(0).max(100),
    vocabulary: z.number().min(0).max(100),
    fluency: z.number().min(0).max(100),
    patternUsage: z.number().min(0).max(100)
  }),
  strengths: z.array(z.string()).min(2),
  topMistakes: z
    .array(
      z.object({
        original: z.string(),
        corrected: z.string(),
        errorType: ErrorTypeSchema,
        explanation: z.string()
      })
    )
    .max(3),
  patternUsed: z.array(
    z.object({
      pattern: z.string(),
      usedCorrectly: z.boolean(),
      example: z.string().nullable()
    })
  ),
  newWordsUsed: z.array(z.string()),
  nextStepAdvice: z.string()
});

export const PlacementResultSchema = z.object({
  level: z.enum(["A1", "A2", "B1", "B2", "C1"]),
  confidence: z.number().min(0).max(1),
  reason: z.string(),
  weakAreas: z.array(z.string())
});

export const GrammarTipSchema = z.object({
  hasMistake: z.boolean(),
  original: z.string(),
  corrected: z.string(),
  tip: z.string(),
  errorType: ErrorTypeSchema
});
