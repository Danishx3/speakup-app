import {
  AccentCode,
  PronunciationAssessmentResult,
  PronunciationProvider,
  SttProvider,
  WordPronunciationScore
} from "./interfaces.js";

function normalizeToken(token: string): string {
  return token.toLowerCase().replace(/[^a-z']/g, "");
}

function similarityRatio(a: string, b: string): number {
  if (a === b) return 1;
  if (!a || !b) return 0;
  const dp = Array.from({ length: a.length + 1 }, () => new Array<number>(b.length + 1).fill(0));
  for (let i = 0; i <= a.length; i++) dp[i][0] = i;
  for (let j = 0; j <= b.length; j++) dp[0][j] = j;
  for (let i = 1; i <= a.length; i++) {
    for (let j = 1; j <= b.length; j++) {
      const cost = a[i - 1] === b[j - 1] ? 0 : 1;
      dp[i][j] = Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost);
    }
  }
  const maxLen = Math.max(a.length, b.length);
  return Math.max(0, 1 - dp[a.length][b.length] / maxLen);
}

/**
 * Fallback PronunciationProvider used when Azure Speech is not configured.
 * Scores each reference word using STT recognition + Deepgram word confidence.
 */
export class SttBackedPronunciationProvider implements PronunciationProvider {
  readonly name = "stt-pronunciation";

  constructor(private readonly sttProvider: SttProvider) {}

  async assess(
    audioBuffer: Buffer,
    mimeType: string,
    referenceText: string,
    accent: AccentCode = "en-US"
  ): Promise<PronunciationAssessmentResult> {
    const lang = accent === "en-GB" ? "en-GB" : "en";
    const stt = await this.sttProvider.transcribe(audioBuffer, mimeType, lang);

    const refTokens = referenceText.trim().split(/\s+/).filter(Boolean);
    const spokenWords = stt.words.map((w) => ({
      norm: normalizeToken(w.word),
      confidence: w.confidence
    }));

    const words: WordPronunciationScore[] = refTokens.map((rawWord) => {
      const target = normalizeToken(rawWord);
      let bestSim = 0;
      let bestConf = 0.5;

      for (const sw of spokenWords) {
        const sim = similarityRatio(target, sw.norm);
        if (sim > bestSim) {
          bestSim = sim;
          bestConf = sw.confidence;
        }
      }

      // Combine lexical match and acoustic STT confidence into a 0..100 score
      const score = Math.round((bestSim * 0.65 + bestConf * 0.35) * 100);
      return {
        word: rawWord,
        accuracyScore: score,
        needsAttention: score < 60,
        phonemes: []
      };
    });

    const accuracyScore =
      words.length > 0
        ? Math.round(words.reduce((acc, w) => acc + w.accuracyScore, 0) / words.length)
        : 0;

    // Estimate fluency from speaking duration relative to word count
    const spokenCount = Math.max(1, stt.words.length);
    const wpm = stt.durationSeconds > 0 ? (spokenCount / stt.durationSeconds) * 60 : 100;
    const fluencyScore = Math.min(100, Math.max(55, Math.round(70 + Math.min(30, wpm / 5))));
    const overallScore = Math.round(accuracyScore * 0.7 + fluencyScore * 0.3);

    return {
      overallScore,
      accuracyScore,
      fluencyScore,
      words
    };
  }
}
