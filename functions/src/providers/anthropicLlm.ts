import Anthropic from "@anthropic-ai/sdk";
import { LlmProvider, LlmRequest } from "./interfaces.js";

export class AnthropicLlmProvider implements LlmProvider {
  readonly name = "anthropic";
  private readonly client: Anthropic;

  constructor(apiKey: string) {
    if (!apiKey) {
      throw new Error("ANTHROPIC_API_KEY is not configured");
    }
    this.client = new Anthropic({ apiKey });
  }

  async complete(request: LlmRequest): Promise<string> {
    const response = await this.client.messages.create({
      model: request.model,
      max_tokens: request.maxTokens ?? 1024,
      temperature: request.temperature ?? 0.3,
      system: request.systemPrompt,
      messages: request.messages.map((m) => ({
        role: m.role,
        content: m.content
      }))
    });

    const textParts = response.content
      .filter((block): block is Anthropic.TextBlock => block.type === "text")
      .map((block) => block.text);

    return textParts.join("").trim();
  }

  async *stream(request: LlmRequest): AsyncIterable<string> {
    const stream = this.client.messages.stream({
      model: request.model,
      max_tokens: request.maxTokens ?? 512,
      temperature: request.temperature ?? 0.6,
      system: request.systemPrompt,
      messages: request.messages.map((m) => ({
        role: m.role,
        content: m.content
      }))
    });

    for await (const event of stream) {
      if (
        event.type === "content_block_delta" &&
        event.delta.type === "text_delta" &&
        event.delta.text
      ) {
        yield event.delta.text;
      }
    }
  }
}
