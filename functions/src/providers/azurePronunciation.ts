import {
  AccentCode,
  PronunciationAssessmentResult,
  PronunciationProvider,
  WordPronunciationScore
} from "./interfaces.js";

interface AzureNBestItem {
  AccuracyScore?: number;
  FluencyScore?: number;
  PronScore?: number;
  Words?: Array<{
    Word: string;
    PronunciationAssessment?: { AccuracyScore?: number };
    Phonemes?: Array<{
      Phoneme: string;
      PronunciationAssessment?: { AccuracyScore?: number };
    }>;
  }>;
}

interface AzureSpeechResponse {
  RecognitionStatus?: string;
  NBest?: AzureNBestItem[];
}

export class AzurePronunciationProvider implements PronunciationProvider {
  readonly name = "azure";

  constructor(
    private readonly subscriptionKey: string,
    private readonly region: string = "eastus"
  ) {}

  async assess(
    audioBuffer: Buffer,
    mimeType: string,
    referenceText: string,
    accent: AccentCode = "en-US"
  ): Promise<PronunciationAssessmentResult> {
    if (!this.subscriptionKey) {
      throw new Error("AZURE_SPEECH_KEY is not configured");
    }
    if (audioBuffer.length === 0) {
      throw new Error("Empty audio buffer");
    }

    const assessmentConfig = {
      ReferenceText: referenceText,
      GradingSystem: "HundredMark",
      Granularity: "Phoneme",
      Dimension: "Comprehensive",
      EnableMiscue: true
    };
    const encodedHeader = Buffer.from(JSON.stringify(assessmentConfig), "utf-8").toString("base64");

    const url = `https://${this.region}.stt.speech.microsoft.com/speech/recognition/conversation/cognitiveservices/v1?language=${accent}&format=detailed`;
    const contentType = mimeType.includes("ogg")
      ? "audio/ogg; codecs=opus"
      : "audio/wav; codecs=audio/pcm; samplerate=16000";

    const response = await fetch(url, {
      method: "POST",
      headers: {
        "Ocp-Apim-Subscription-Key": this.subscriptionKey,
        "Pronunciation-Assessment": encodedHeader,
        "Content-Type": contentType,
        Accept: "application/json"
      },
      body: new Uint8Array(audioBuffer)
    });

    if (!response.ok) {
      const errBody = await response.text();
      throw new Error(`Azure Pronunciation Assessment failed (${response.status}): ${errBody}`);
    }

    const data = (await response.json()) as AzureSpeechResponse;
    const best = data.NBest?.[0];
    const words: WordPronunciationScore[] = (best?.Words ?? []).map((w) => {
      const accuracy = Math.round(w.PronunciationAssessment?.AccuracyScore ?? 0);
      return {
        word: w.Word,
        accuracyScore: accuracy,
        needsAttention: accuracy < 60,
        phonemes: (w.Phonemes ?? []).map((p) => ({
          phoneme: p.Phoneme,
          accuracyScore: Math.round(p.PronunciationAssessment?.AccuracyScore ?? 0)
        }))
      };
    });

    return {
      overallScore: Math.round(best?.PronScore ?? 0),
      accuracyScore: Math.round(best?.AccuracyScore ?? 0),
      fluencyScore: Math.round(best?.FluencyScore ?? 0),
      words
    };
  }
}
