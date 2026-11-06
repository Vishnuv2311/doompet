// Enough words for an AI to draw a scene from. The app's ui/builder/SceneWords.kt holds the same rule, so a job paid
// for here always has something to read. Letters of any script count, with their marks; digits, punctuation and
// emoji don't. It can't tell sense from nonsense.
const MIN_LETTERS = 3;
const MIN_DIFFERENT = 2;

export function enoughWords(text: string): boolean {
  const letters = text.match(/[\p{L}\p{M}]/gu) ?? [];
  return letters.length >= MIN_LETTERS && new Set(letters).size >= MIN_DIFFERENT;
}
