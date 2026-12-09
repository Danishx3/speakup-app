import { defineSecret } from "firebase-functions/params";

export const DEEPGRAM_API_KEY = defineSecret("DEEPGRAM_API_KEY");
export const ANTHROPIC_API_KEY = defineSecret("ANTHROPIC_API_KEY");
export const GEMINI_API_KEY = defineSecret("GEMINI_API_KEY");
export const ELEVENLABS_API_KEY = defineSecret("ELEVENLABS_API_KEY");
export const OPENAI_API_KEY = defineSecret("OPENAI_API_KEY");
export const AZURE_SPEECH_KEY = defineSecret("AZURE_SPEECH_KEY");
export const AZURE_SPEECH_REGION = defineSecret("AZURE_SPEECH_REGION");

export const REQUIRED_BACKEND_SECRETS = [
  DEEPGRAM_API_KEY,
  GEMINI_API_KEY
];

export const ALL_BACKEND_SECRETS = [
  DEEPGRAM_API_KEY,
  ANTHROPIC_API_KEY,
  GEMINI_API_KEY,
  ELEVENLABS_API_KEY,
  OPENAI_API_KEY,
  AZURE_SPEECH_KEY,
  AZURE_SPEECH_REGION
];

export function readSecretOrEnv(secret: { value(): string }, envKey: string): string {
  try {
    const val = secret.value();
    if (val) return val;
  } catch {
    // Fallback to process.env outside deployed Cloud Functions runtime
  }
  return process.env[envKey] ?? "";
}
