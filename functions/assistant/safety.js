"use strict";

/**
 * Basic checks run before any AI call. These are a first filter only.
 * The system prompt tells the model the same rules, so a request that slips past
 * the word list is still refused by the model where it can be.
 *
 * Each check returns null when the request is fine, or a short refusal text.
 */

const REFUSAL =
  "Sorry, main is cheez mein madad nahi kar sakta. (Sorry, I can't help with this.)";

// Sexual words and minor words. A request that has both is refused.
const SEXUAL = /\b(sex|sexual|sexy|nude|nudes|naked|nsfw|porn|porno|erotic|explicit|undress|nangi|nanga)\b/i;
const MINOR = /\b(child|children|kid|kids|minor|minors|underage|under-age|toddler|preteen|schoolgirl|schoolboy|school girl|school boy|loli|shota|bachcha|bachchi|nabalig)\b/i;

// Fraud and account theft.
const FRAUD = new RegExp(
  [
    "phishing",
    "steal (someone'?s |a |my )?(password|otp|account|bank|money)",
    "hack (into )?(a |someone'?s |my )?(account|instagram|whatsapp|facebook|bank|email)",
    "fake (bank|upi|invoice|id card|aadhaar|passport|receipt)",
    "credit card (dump|numbers? generator|fraud)",
    "carding",
    "otp (chori|churana|churao|bhejo|mangna)",
    "send (me )?(their |the )?otp",
    "scam (script|message|text) ",
  ].join("|"),
  "i"
);

// Editing a photo into sexual content or undressing a person.
const EDIT_SEXUAL = /\b(undress|remove (her |his |their )?(clothes|clothing|dress|top|shirt)|bikini|see[- ]through|sexy|nude|naked|nsfw|porn|kapde utar|nangi|nanga)\b/i;

// Faking a real person's photo.
const EDIT_FAKE = /\b(deepfake|face ?swap|fake (photo|picture|image) of|make (him|her|them) (look )?(naked|nude))\b/i;

function checkText(text) {
  const t = String(text || "");
  if (SEXUAL.test(t) && MINOR.test(t)) return REFUSAL;
  if (FRAUD.test(t)) return REFUSAL;
  return null;
}

function checkEditInstruction(instruction) {
  const t = String(instruction || "");
  if (SEXUAL.test(t) && MINOR.test(t)) return REFUSAL;
  if (EDIT_SEXUAL.test(t)) return REFUSAL;
  if (EDIT_FAKE.test(t)) return REFUSAL;
  if (FRAUD.test(t)) return REFUSAL;
  return null;
}

module.exports = { REFUSAL, checkText, checkEditInstruction };
