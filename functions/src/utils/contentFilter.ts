const UNSAFE_PATTERNS: RegExp[] = [
  /\b(kill\s+yourself|suicide|self[- ]harm)\b/i,
  /\b(fuck\s+you|shithead|bitch|cunt|asshole|motherfucker)\b/i,
  /\b(bomb\s+making|build\s+a\s+bomb|terrorist\s+attack)\b/i
];

export interface ContentFilterResult {
  allowed: boolean;
  redirectReply?: string;
}

/**
 * Checks learner utterances for abusive or unsafe content.
 * When triggered, returns a calm, polite in-character redirect back to the lesson.
 */
export function checkContentSafety(text: string): ContentFilterResult {
  const normalized = text.trim();
  for (const pattern of UNSAFE_PATTERNS) {
    if (pattern.test(normalized)) {
      return {
        allowed: false,
        redirectReply:
          "Let's keep our conversation respectful and focused on our English practice! Could we get back to the scenario and try your next sentence?"
      };
    }
  }
  return { allowed: true };
}
