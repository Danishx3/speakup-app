import { AccentCode, TtsProvider, TtsRequest, TtsResult } from "./interfaces.js";

export class DeepgramTtsProvider implements TtsProvider {
  readonly name = "deepgram-tts";

  private static readonly MODEL_MAP: Record<AccentCode, string> = {
    "en-US": "aura-2-thalia-en",
    "en-GB": "aura-2-pandora-en"
  };

  constructor(private readonly apiKey: string) {}

  async synthesize(request: TtsRequest): Promise<TtsResult> {
    if (!this.apiKey) {
      throw new Error("DEEPGRAM_API_KEY is not configured");
    }

    const model = DeepgramTtsProvider.MODEL_MAP[request.accent] ?? "aura-2-thalia-en";
    const response = await fetch(`https://api.deepgram.com/v1/speak?model=${model}`, {
      method: "POST",
      headers: {
        Authorization: `Token ${this.apiKey}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({ text: request.text })
    });

    if (!response.ok) {
      const errBody = await response.text();
      throw new Error(`Deepgram TTS failed (${response.status}): ${errBody}`);
    }

    const arrayBuffer = await response.arrayBuffer();
    return {
      audioBuffer: Buffer.from(arrayBuffer),
      mimeType: "audio/mpeg"
    };
  }
}

export class OpenAiTtsProvider implements TtsProvider {
  readonly name = "openai";

  constructor(private readonly apiKey: string) {}

  async synthesize(request: TtsRequest): Promise<TtsResult> {
    if (!this.apiKey) {
      throw new Error("OPENAI_API_KEY is not configured");
    }

    const voice = request.accent === "en-GB" ? "fable" : "alloy";
    const speed = Math.min(1.5, Math.max(0.5, request.speed || 1.0));

    const response = await fetch("https://api.openai.com/v1/audio/speech", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${this.apiKey}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        model: "gpt-4o-mini-tts",
        voice,
        input: request.text,
        speed,
        response_format: "mp3"
      })
    });

    if (!response.ok) {
      const errBody = await response.text();
      throw new Error(`OpenAI TTS failed (${response.status}): ${errBody}`);
    }

    const arrayBuffer = await response.arrayBuffer();
    return {
      audioBuffer: Buffer.from(arrayBuffer),
      mimeType: "audio/mpeg"
    };
  }
}

export class ElevenLabsTtsProvider implements TtsProvider {
  readonly name = "elevenlabs";

  // Default public voice IDs: Rachel (US) & Alice (UK)
  private static readonly VOICE_MAP: Record<AccentCode, string> = {
    "en-US": "21m00Tcm4TlvDq8ikWAM",
    "en-GB": "Xb7hH8MSUJpSbSDYk0k2"
  };

  constructor(private readonly apiKey: string) {}

  async synthesize(request: TtsRequest): Promise<TtsResult> {
    if (!this.apiKey) {
      throw new Error("ELEVENLABS_API_KEY is not configured");
    }

    const voiceId = ElevenLabsTtsProvider.VOICE_MAP[request.accent] ?? ElevenLabsTtsProvider.VOICE_MAP["en-US"];
    const speed = Math.min(1.2, Math.max(0.7, request.speed || 1.0));

    const response = await fetch(
      `https://api.elevenlabs.io/v1/text-to-speech/${voiceId}?output_format=mp3_44100_128`,
      {
        method: "POST",
        headers: {
          "xi-api-key": this.apiKey,
          "Content-Type": "application/json"
        },
        body: JSON.stringify({
          text: request.text,
          model_id: "eleven_turbo_v2_5",
          voice_settings: {
            stability: 0.5,
            similarity_boost: 0.75,
            speed
          }
        })
      }
    );

    if (!response.ok) {
      const errBody = await response.text();
      throw new Error(`ElevenLabs TTS failed (${response.status}): ${errBody}`);
    }

    const arrayBuffer = await response.arrayBuffer();
    return {
      audioBuffer: Buffer.from(arrayBuffer),
      mimeType: "audio/mpeg"
    };
  }
}
