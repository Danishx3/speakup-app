import {
  ANTHROPIC_API_KEY,
  AZURE_SPEECH_KEY,
  AZURE_SPEECH_REGION,
  DEEPGRAM_API_KEY,
  ELEVENLABS_API_KEY,
  GEMINI_API_KEY,
  OPENAI_API_KEY,
  readSecretOrEnv
} from "../config/secrets.js";
import { AnthropicLlmProvider } from "./anthropicLlm.js";
import { AzurePronunciationProvider } from "./azurePronunciation.js";
import { DeepgramSttProvider } from "./deepgramStt.js";
import { GeminiLlmProvider } from "./geminiLlm.js";
import { ServiceProviders } from "./interfaces.js";
import {
  MockLlmProvider,
  MockPronunciationProvider,
  MockSttProvider,
  MockTtsProvider
} from "./mockProviders.js";
import { SttBackedPronunciationProvider } from "./sttPronunciation.js";
import { DeepgramTtsProvider, ElevenLabsTtsProvider, OpenAiTtsProvider } from "./ttsProviders.js";

export function createServiceProviders(): ServiceProviders {
  const useMocks = process.env.USE_MOCK_PROVIDERS === "true";

  const sttChoice = process.env.STT_PROVIDER ?? "deepgram";
  const llmChoice = process.env.LLM_PROVIDER ?? "gemini";
  const ttsChoice = process.env.TTS_PROVIDER ?? "openai";
  const pronChoice = process.env.PRONUNCIATION_PROVIDER ?? "azure";

  const deepgramKey = readSecretOrEnv(DEEPGRAM_API_KEY, "DEEPGRAM_API_KEY");
  const anthropicKey = readSecretOrEnv(ANTHROPIC_API_KEY, "ANTHROPIC_API_KEY");
  const geminiKey = readSecretOrEnv(GEMINI_API_KEY, "GEMINI_API_KEY");
  const elevenLabsKey = readSecretOrEnv(ELEVENLABS_API_KEY, "ELEVENLABS_API_KEY");
  const openAiKey = readSecretOrEnv(OPENAI_API_KEY, "OPENAI_API_KEY");
  const azureKey = readSecretOrEnv(AZURE_SPEECH_KEY, "AZURE_SPEECH_KEY");
  const azureRegion = readSecretOrEnv(AZURE_SPEECH_REGION, "AZURE_SPEECH_REGION") || "eastus";

  const stt =
    useMocks || sttChoice === "mock" || !deepgramKey
      ? new MockSttProvider()
      : new DeepgramSttProvider(deepgramKey);

  const llm = (() => {
    if (useMocks || llmChoice === "mock") return new MockLlmProvider();
    if (llmChoice === "gemini" && geminiKey) return new GeminiLlmProvider(geminiKey);
    if (llmChoice === "anthropic" && anthropicKey) return new AnthropicLlmProvider(anthropicKey);
    if (geminiKey) return new GeminiLlmProvider(geminiKey);
    if (anthropicKey) return new AnthropicLlmProvider(anthropicKey);
    return new MockLlmProvider();
  })();

  const tts = (() => {
    if (useMocks || ttsChoice === "mock") return new MockTtsProvider();
    if (ttsChoice === "deepgram" && deepgramKey) return new DeepgramTtsProvider(deepgramKey);
    if (ttsChoice === "elevenlabs" && elevenLabsKey) return new ElevenLabsTtsProvider(elevenLabsKey);
    if (ttsChoice === "openai" && openAiKey) return new OpenAiTtsProvider(openAiKey);
    if (deepgramKey) return new DeepgramTtsProvider(deepgramKey);
    if (openAiKey) return new OpenAiTtsProvider(openAiKey);
    if (elevenLabsKey) return new ElevenLabsTtsProvider(elevenLabsKey);
    return new MockTtsProvider();
  })();

  const pronunciation = (() => {
    if (useMocks || pronChoice === "mock") return new MockPronunciationProvider();
    if (pronChoice === "azure" && azureKey) return new AzurePronunciationProvider(azureKey, azureRegion);
    if (stt.name !== "mock-stt") return new SttBackedPronunciationProvider(stt);
    return new MockPronunciationProvider();
  })();

  return { stt, llm, tts, pronunciation };
}
