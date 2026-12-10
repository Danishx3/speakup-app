import {
  AccentCode,
  LlmProvider,
  LlmRequest,
  PronunciationAssessmentResult,
  PronunciationProvider,
  SttProvider,
  SttResult,
  TtsProvider,
  TtsRequest,
  TtsResult
} from "./interfaces.js";

export class MockSttProvider implements SttProvider {
  readonly name = "mock-stt";

  async transcribe(_audioBuffer: Buffer, _mimeType: string): Promise<SttResult> {
    return {
      transcript: "I have never went to Kyoto but um I really want to go there",
      durationSeconds: 4.8,
      words: [
        { word: "I", start: 0.1, end: 0.25, confidence: 0.99 },
        { word: "have", start: 0.26, end: 0.45, confidence: 0.98 },
        { word: "never", start: 0.46, end: 0.78, confidence: 0.97 },
        { word: "went", start: 0.8, end: 1.05, confidence: 0.96 },
        { word: "to", start: 1.06, end: 1.2, confidence: 0.98 },
        { word: "Kyoto", start: 1.22, end: 1.7, confidence: 0.94 },
        { word: "but", start: 1.72, end: 1.9, confidence: 0.95 },
        { word: "um", start: 2.0, end: 2.3, confidence: 0.92 },
        { word: "I", start: 2.35, end: 2.45, confidence: 0.99 },
        { word: "really", start: 2.46, end: 2.8, confidence: 0.96 },
        { word: "want", start: 2.81, end: 3.1, confidence: 0.95 },
        { word: "to", start: 3.11, end: 3.25, confidence: 0.98 },
        { word: "go", start: 3.26, end: 3.55, confidence: 0.98 },
        { word: "there", start: 3.56, end: 3.9, confidence: 0.97 }
      ]
    };
  }
}

export class MockLlmProvider implements LlmProvider {
  readonly name = "mock-llm";

  async complete(request: LlmRequest): Promise<string> {
    const userPrompt = request.messages.map((m) => m.content).join("\n");
    if (userPrompt.includes("speaking drill")) {
      return JSON.stringify({
        isCorrect: true,
        usedPattern: true,
        correctedSentence: "I've never been to Kyoto, though I'd love to visit someday.",
        tip: "Great use of 'I've never'! Remember to use 'been' instead of 'went'."
      });
    }
    if (userPrompt.includes("speaking examiner")) {
      return JSON.stringify({
        overallScore: 84,
        scores: { grammar: 80, vocabulary: 86, fluency: 84, patternUsage: 88 },
        strengths: [
          "You kept the conversation flowing naturally.",
          "Good effort using the unit's target grammar patterns."
        ],
        topMistakes: [
          {
            original: "I have never went to Kyoto.",
            corrected: "I have never been to Kyoto.",
            errorType: "tense",
            explanation: "Use the past participle 'been' after 'have never'."
          }
        ],
        patternUsed: [
          {
            pattern: "I've never…",
            usedCorrectly: true,
            example: "I have never went to Kyoto."
          }
        ],
        newWordsUsed: ["memorable"],
        nextStepAdvice: "Practice past participles like 'been', 'gone', and 'eaten' tomorrow."
      });
    }
    if (userPrompt.includes("Analyze one spoken English utterance")) {
      return JSON.stringify({
        hasMistake: true,
        original: "I have never went to Kyoto.",
        corrected: "I have never been to Kyoto.",
        tip: "Use the past participle 'been' instead of 'went' after 'have never'.",
        errorType: "tense"
      });
    }
    if (userPrompt.includes("assess a new learner")) {
      return JSON.stringify({
        level: "B1",
        confidence: 0.85,
        reason: "Clear everyday communication with minor tense slips.",
        weakAreas: ["Present perfect past participles", "Articles"]
      });
    }
    return "Oh, you've never been to Kyoto? What makes you want to visit there?";
  }

  async *stream(_request: LlmRequest): AsyncIterable<string> {
    const tokens = [
      "Oh, you've never been to Kyoto? ",
      "It's an amazing city for food and temples. ",
      "Have you ever traveled anywhere else in Asia?"
    ];
    for (const token of tokens) {
      yield token;
    }
  }
}

export class MockTtsProvider implements TtsProvider {
  readonly name = "mock-tts";

  async synthesize(request: TtsRequest): Promise<TtsResult> {
    // Minimal silent 16kHz PCM WAV header (44 bytes) + 0.1s silence for safe local playback tests
    const sampleRate = 16000;
    const dataSize = sampleRate / 10 * 2;
    const buffer = Buffer.alloc(44 + dataSize);
    buffer.write("RIFF", 0);
    buffer.writeUInt32LE(36 + dataSize, 4);
    buffer.write("WAVE", 8);
    buffer.write("fmt ", 12);
    buffer.writeUInt32LE(16, 16);
    buffer.writeUInt16LE(1, 20);
    buffer.writeUInt16LE(1, 22);
    buffer.writeUInt32LE(sampleRate, 24);
    buffer.writeUInt32LE(sampleRate * 2, 28);
    buffer.writeUInt16LE(2, 32);
    buffer.writeUInt16LE(16, 34);
    buffer.write("data", 36);
    buffer.writeUInt32LE(dataSize, 40);
    void request;
    return { audioBuffer: buffer, mimeType: "audio/wav" };
  }
}

export class MockPronunciationProvider implements PronunciationProvider {
  readonly name = "mock-azure";

  async assess(
    _audioBuffer: Buffer,
    _mimeType: string,
    referenceText: string,
    _accent?: AccentCode
  ): Promise<PronunciationAssessmentResult> {
    const tokens = referenceText.trim().split(/\s+/).filter(Boolean);
    const words = tokens.map((word, idx) => {
      const score = idx === 2 ? 54 : 88;
      return {
        word,
        accuracyScore: score,
        needsAttention: score < 60,
        phonemes: [{ phoneme: word.slice(0, 2).toLowerCase(), accuracyScore: score }]
      };
    });
    return {
      overallScore: 84,
      accuracyScore: 83,
      fluencyScore: 86,
      words
    };
  }
}
