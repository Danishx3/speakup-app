import { WordTimestamp } from "../providers/interfaces.js";

export interface FluencyMetrics {
  wpm: number;
  pauseCount: number;
  fillers: Record<string, number>;
  totalFillerCount: number;
  speakingSeconds: number;
}

const SINGLE_FILLERS = new Set(["um", "uh", "like"]);

/**
 * Computes speaking fluency metrics from word-level timestamps:
 * - Words per minute (WPM)
 * - Count of pauses > 2.0 seconds between consecutive words
 * - Filler words ("um", "uh", "like", "you know")
 */
export function computeFluencyFromTimestamps(
  words: WordTimestamp[],
  durationSeconds?: number
): FluencyMetrics {
  if (words.length === 0) {
    return {
      wpm: 0,
      pauseCount: 0,
      fillers: {},
      totalFillerCount: 0,
      speakingSeconds: durationSeconds ?? 0
    };
  }

  let pauseCount = 0;
  for (let i = 1; i < words.length; i++) {
    const gap = words[i].start - words[i - 1].end;
    if (gap > 2.0) {
      pauseCount++;
    }
  }

  const normalized = words.map((w) => w.word.toLowerCase().replace(/^[^a-z']+|[^a-z']+$/g, ""));
  const fillers: Record<string, number> = {};
  let totalFillerCount = 0;

  for (let i = 0; i < normalized.length; i++) {
    const token = normalized[i];
    if (token === "you" && normalized[i + 1] === "know") {
      fillers["you know"] = (fillers["you know"] ?? 0) + 1;
      totalFillerCount++;
      i++; // skip "know"
      continue;
    }
    if (SINGLE_FILLERS.has(token)) {
      fillers[token] = (fillers[token] ?? 0) + 1;
      totalFillerCount++;
    }
  }

  const firstStart = words[0].start;
  const lastEnd = words[words.length - 1].end;
  const effectiveDuration = Math.max(
    1,
    durationSeconds && durationSeconds > 0 ? durationSeconds : lastEnd - firstStart
  );
  const wpm = Math.round((words.length / effectiveDuration) * 60);

  return {
    wpm,
    pauseCount,
    fillers,
    totalFillerCount,
    speakingSeconds: Number(effectiveDuration.toFixed(2))
  };
}
