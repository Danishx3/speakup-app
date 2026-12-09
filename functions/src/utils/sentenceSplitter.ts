/**
 * Incrementally extracts completed sentences from streamed LLM text tokens
 * so each finished sentence can be dispatched to TTS immediately.
 */
export class StreamingSentenceSplitter {
  private buffer = "";

  push(chunk: string): string[] {
    this.buffer += chunk;
    const completed: string[] = [];

    // Match sentence endings followed by whitespace or end-of-phrase punctuation
    const boundaryRegex = /^([\s\S]*?[.!?]+)(?:\s+|$)/;
    while (true) {
      const match = this.buffer.match(boundaryRegex);
      if (!match) break;

      const sentence = match[1].trim();
      const rest = this.buffer.slice(match[0].length);
      // Avoid flushing right at trailing punctuation if no whitespace followed yet unless buffer ends on newline
      if (match[0] === match[1] && !this.buffer.endsWith("\n")) {
        break;
      }
      if (sentence.length > 0) {
        completed.push(sentence);
      }
      this.buffer = rest;
    }

    return completed;
  }

  flush(): string | null {
    const remaining = this.buffer.trim();
    this.buffer = "";
    return remaining.length > 0 ? remaining : null;
  }
}
