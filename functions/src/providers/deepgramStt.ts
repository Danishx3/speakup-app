import { SttProvider, SttResult, WordTimestamp } from "./interfaces.js";

interface DeepgramWord {
  word: string;
  start: number;
  end: number;
  confidence?: number;
}

interface DeepgramResponse {
  metadata?: { duration?: number };
  results?: {
    channels?: Array<{
      alternatives?: Array<{
        transcript?: string;
        words?: DeepgramWord[];
      }>;
    }>;
  };
}

/**
 * Deepgram STT adapter. Requests raw transcription without grammar auto-correction
 * (`punctuate=false`, `smart_format=false`) and includes word-level timestamps.
 */
export class DeepgramSttProvider implements SttProvider {
  readonly name = "deepgram";

  constructor(private readonly apiKey: string) {}

  async transcribe(audioBuffer: Buffer, mimeType: string, language = "en"): Promise<SttResult> {
    if (!this.apiKey) {
      throw new Error("DEEPGRAM_API_KEY is not configured");
    }
    if (audioBuffer.length === 0) {
      throw new Error("Empty audio buffer");
    }

    const url = new URL("https://api.deepgram.com/v1/listen");
    url.searchParams.set("model", "nova-2");
    url.searchParams.set("language", language);
    url.searchParams.set("punctuate", "false");
    url.searchParams.set("smart_format", "false");
    url.searchParams.set("filler_words", "true");

    const response = await fetch(url, {
      method: "POST",
      headers: {
        Authorization: `Token ${this.apiKey}`,
        "Content-Type": mimeType || "audio/wav"
      },
      body: new Uint8Array(audioBuffer)
    });

    if (!response.ok) {
      const errBody = await response.text();
      throw new Error(`Deepgram STT failed (${response.status}): ${errBody}`);
    }

    const data = (await response.json()) as DeepgramResponse;
    const alt = data.results?.channels?.[0]?.alternatives?.[0];
    const words: WordTimestamp[] = (alt?.words ?? []).map((w) => ({
      word: w.word,
      start: w.start,
      end: w.end,
      confidence: w.confidence ?? 1.0
    }));

    return {
      transcript: (alt?.transcript ?? "").trim(),
      words,
      durationSeconds: data.metadata?.duration ?? (words.at(-1)?.end ?? 0)
    };
  }
}
