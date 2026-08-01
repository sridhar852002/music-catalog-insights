import { Fragment, type ReactNode } from "react";

/**
 * Renders `*emphasised*` spans from model prose as real italics.
 *
 * <p>The answer prompt asks for plain sentences, and the model complies on structure
 * (no headings, no bullets) but still reaches for asterisks around album titles -
 * which is reasonable of it, since album titles genuinely are italicised in prose.
 * Rendering the raw string therefore leaks literal `*` characters into the UI.
 *
 * <p>Deliberately a hand-written splitter returning React nodes rather than a
 * markdown-to-HTML pass: this text comes from a language model, so it is untrusted
 * input, and building HTML from it - even via a library - would put an injection
 * sink in the one place the app shows model output. Returning elements means the
 * content can only ever be text.
 *
 * <p>Only single-asterisk emphasis is handled. Anything else is left exactly as the
 * model wrote it rather than being silently mangled.
 */
export function renderEmphasis(text: string): ReactNode {
  if (!text.includes("*")) return text;

  // Split on *...* keeping the delimiters' contents; the capture group means the
  // odd-indexed entries are the emphasised runs.
  const parts = text.split(/\*([^*\n]+)\*/g);

  return parts.map((part, index) =>
    index % 2 === 1 ? (
      <em key={index} className="italic">
        {part}
      </em>
    ) : (
      <Fragment key={index}>{part}</Fragment>
    ),
  );
}
