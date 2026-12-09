export interface WordTimestamp {
  word: string;
  start: number;
  end: number;
  confidence: number;
}

export interface SttResult {
  transcript: string;
  words: WordTimestamp[];
  durationSeconds: number;
}

export interface SttProvider {
  readonly name: string;
  transcribe(audioBuffer: Buffer, mimeType: string, language?: string): Promise<SttResult>;
}

export type LlmModelId = "claude-haiku-5-5" | "claude-sonnet-5-5";

export interface LlmMessage {
  role: "user" | "assistant";
  content: string;
}

export interface LlmRequest {
  model: LlmModelId;
  systemPrompt?: string;
  messages: LlmMessage[];
  maxTokens?: number;
  temperature?: number;
}

export interface LlmProvider {
  readonly name: string;
  complete(request: LlmRequest): Promise<string>;
  stream(request: LlmRequest): AsyncIterable<string>;
}

export type AccentCode = "en-US" | "en-GB";

export interface TtsRequest {
  text: string;
  accent: AccentCode;
  speed: number; // 0.8 or 1.0
}

export interface TtsResult {
  audioBuffer: Buffer;
  mimeType: string;
}

export interface TtsProvider {
  readonly name: string;
  synthesize(request: TtsRequest): Promise<TtsResult>;
}

export interface PhonemeAccuracy {
  phoneme: string;
  accuracyScore: number;
}

export interface WordPronunciationScore {
  word: string;
  accuracyScore: number;
  needsAttention: boolean;
  phonemes: PhonemeAccuracy[];
}

export interface PronunciationAssessmentResult {
  overallScore: number;
  accuracyScore: number;
  fluencyScore: number;
  words: WordPronunciationScore[];
}

export interface PronunciationProvider {
  readonly name: string;
  assess(
    audioBuffer: Buffer,
    mimeType: string,
    referenceText: string,
    accent?: AccentCode
  ): Promise<PronunciationAssessmentResult>;
}

export interface ServiceProviders {
  stt: SttProvider;
  llm: LlmProvider;
  tts: TtsProvider;
  pronunciation: PronunciationProvider;
}
