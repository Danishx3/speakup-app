import { LlmModelId, LlmProvider, LlmRequest } from "./interfaces.js";

interface GeminiCandidatePart {
  text?: string;
}

interface GeminiCandidate {
  content?: {
    parts?: GeminiCandidatePart[];
  };
}

interface GeminiResponse {
  candidates?: GeminiCandidate[];
}

/**
 * Gemini LLM adapter using the Generative Language REST API (`v1beta`),
 * with optional Vertex AI Express Mode (`GEMINI_USE_VERTEX_EXPRESS=true`).
 */
export class GeminiLlmProvider implements LlmProvider {
  readonly name = "gemini";

  constructor(
    private readonly apiKey: string,
    private readonly fastModel: string = process.env.GEMINI_FAST_MODEL || "gemini-3.5-flash-lite",
    private readonly smartModel: string = process.env.GEMINI_SMART_MODEL || "gemini-3.5-flash-lite",
    private readonly useVertexExpress: boolean = process.env.GEMINI_USE_VERTEX_EXPRESS === "true"
  ) {
    if (!apiKey) {
      throw new Error("GEMINI_API_KEY is not configured");
    }
  }

  private resolveModel(logicalModel: LlmModelId): string {
    return logicalModel === "claude-sonnet-5-5" ? this.smartModel : this.fastModel;
  }

  private buildEndpoint(model: string, action: "generateContent" | "streamGenerateContent"): string {
    const base = this.useVertexExpress
      ? `https://aiplatform.googleapis.com/v1/publishers/google/models/${model}:${action}`
      : `https://generativelanguage.googleapis.com/v1beta/models/${model}:${action}`;
    return action === "streamGenerateContent" ? `${base}?alt=sse` : base;
  }

  private buildBody(request: LlmRequest): Record<string, unknown> {
    const contents = request.messages.map((m) => ({
      role: m.role === "assistant" ? "model" : "user",
      parts: [{ text: m.content }]
    }));

    const body: Record<string, unknown> = {
      contents,
      generationConfig: {
        temperature: request.temperature ?? 0.4,
        maxOutputTokens: request.maxTokens ?? 1024
      }
    };

    if (request.systemPrompt) {
      body.systemInstruction = {
        parts: [{ text: request.systemPrompt }]
      };
    }

    return body;
  }

  async complete(request: LlmRequest): Promise<string> {
    const model = this.resolveModel(request.model);
    const url = this.buildEndpoint(model, "generateContent");

    const response = await fetch(url, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-goog-api-key": this.apiKey
      },
      body: JSON.stringify(this.buildBody(request))
    });

    if (!response.ok) {
      const errText = await response.text();
      throw new Error(`Gemini generateContent failed (${response.status}): ${errText}`);
    }

    const data = (await response.json()) as GeminiResponse;
    const text =
      data.candidates?.[0]?.content?.parts
        ?.map((p) => p.text ?? "")
        .join("") ?? "";
    return text.trim();
  }

  async *stream(request: LlmRequest): AsyncIterable<string> {
    const model = this.resolveModel(request.model);
    const url = this.buildEndpoint(model, "streamGenerateContent");

    const response = await fetch(url, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-goog-api-key": this.apiKey
      },
      body: JSON.stringify(this.buildBody(request))
    });

    if (!response.ok || !response.body) {
      const errText = await response.text().catch(() => "");
      throw new Error(`Gemini streamGenerateContent failed (${response.status}): ${errText}`);
    }

    const reader = response.body.getReader();
    const decoder = new TextDecoder("utf-8");
    let buffer = "";

    const processLines = (lines: string[]): string[] => {
      const deltas: string[] = [];
      for (const line of lines) {
        const trimmed = line.trim();
        if (!trimmed.startsWith("data:")) continue;
        const payload = trimmed.slice(5).trim();
        if (!payload || payload === "[DONE]") continue;
        try {
          const parsed = JSON.parse(payload) as GeminiResponse;
          const delta =
            parsed.candidates?.[0]?.content?.parts
              ?.map((p) => p.text ?? "")
              .join("") ?? "";
          if (delta) {
            deltas.push(delta);
          }
        } catch {
          // Ignore partial or heartbeat lines
        }
      }
      return deltas;
    };

    while (true) {
      const { value, done } = await reader.read();
      if (done) {
        buffer += decoder.decode();
        if (buffer.trim()) {
          for (const delta of processLines(buffer.split(/\r?\n/))) {
            yield delta;
          }
        }
        break;
      }
      buffer += decoder.decode(value, { stream: true });

      const lines = buffer.split(/\r?\n/);
      buffer = lines.pop() ?? "";

      for (const delta of processLines(lines)) {
        yield delta;
      }
    }
  }
}
