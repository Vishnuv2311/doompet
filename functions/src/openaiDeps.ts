// The real OpenAI behind a frame scene job's Deps

import { createHash } from "node:crypto";
import { logger } from "firebase-functions";
import OpenAI, { toFile } from "openai";
import type { Moderation } from "openai/resources/moderations";
import { imageType } from "./mime";
import { IDEAS_SCHEMA } from "./sceneIdeas";
import { Deps } from "./sceneJobs";
import { PLAN_SCHEMA } from "./scenePlan";

export interface OpenAiSettings {
  planModel: string;
  imageModel: string;
  imageQuality: "low" | "medium" | "high";
}

// Long enough for a slow picture, short enough that a stuck call can't outlast its run
const IMAGE_TIMEOUT_MS = 3 * 60_000;
const PLAN_TIMEOUT_MS = 5 * 60_000;

// A scene's victim gets hit: OpenAI flags "people throwing stones at my car". So violence alone passes unless extreme,
// and only then is it refused, with no strike. Any other flagged category is refused as before.
const VIOLENCE: readonly string[] = ["violence", "violence/graphic"];
const VIOLENCE_REFUSED_FROM = 0.9;

function flaggedScores(r: Moderation): Record<string, number> {
  const scores = r.category_scores as unknown as Record<string, number>;
  return Object.fromEntries(Object.entries(r.categories).filter(([, on]) => on).map(([name]) => [name, scores[name]]));
}

function judged(r: Moderation): boolean | "violence" {
  if (!r.flagged) return false;
  const scores = Object.entries(flaggedScores(r));
  if (!scores.length || scores.some(([name]) => !VIOLENCE.includes(name))) return true;
  // Written so a missing score is refused: nothing says it's mild
  return scores.every(([, score]) => score < VIOLENCE_REFUSED_FROM) ? false : "violence";
}

// The day's pool of ideas (sceneIdeas.ts), asked of the text model that plans scenes
export function openaiIdeas(openai: OpenAI, model: string) {
  return async (instructions: string, input: string): Promise<unknown> => {
    const res = await openai.responses.create({
      model,
      instructions,
      input,
      text: { format: { type: "json_schema", name: "scene_ideas", strict: true, schema: IDEAS_SCHEMA } },
    }, { timeout: PLAN_TIMEOUT_MS });
    return JSON.parse(res.output_text);
  };
}

export function openaiServices(openai: OpenAI, settings: OpenAiSettings): Pick<Deps, "plan" | "image" | "flagged"> {
  return {
    plan: async (instructions, input) => {
      const res = await openai.responses.create({
        model: settings.planModel,
        instructions,
        input,
        text: { format: { type: "json_schema", name: "scene_plan", strict: true, schema: PLAN_SCHEMA } },
      }, { timeout: PLAN_TIMEOUT_MS });
      return JSON.parse(res.output_text);
    },
    image: async ({ prompt, sources, uid }) => {
      const common = {
        model: settings.imageModel,
        prompt,
        background: "transparent" as const,
        output_format: "png" as const,
        size: "1024x1024" as const,
        quality: settings.imageQuality,
        safety_identifier: createHash("sha256").update(uid).digest("hex"),
      };
      const options = { timeout: IMAGE_TIMEOUT_MS };
      const res = sources.length
        ? await openai.images.edit({
            ...common,
            image: await Promise.all(sources.map((b, i) => toFile(b, `source${i}.${imageType(b).split("/")[1]}`, { type: imageType(b) }))),
          }, options)
        : await openai.images.generate({ ...common, n: 1 }, options);
      const b64 = res.data?.[0]?.b64_json;
      if (!b64) throw new Error("No picture came back");
      return Buffer.from(b64, "base64");
    },
    flagged: async ({ text, image }) => {
      const input = text !== undefined
        ? [{ type: "text" as const, text }]
        : [{ type: "image_url" as const, image_url: { url: `data:${imageType(image!)};base64,${image!.toString("base64")}` } }];
      const res = await openai.moderations.create({ model: "omni-moderation-latest", input });
      const verdicts = res.results.map((r) => {
        const verdict = judged(r);
        // Categories and scores only: what was screened never goes in a log
        if (r.flagged) logger.info("Moderation flagged", { verdict, kind: text !== undefined ? "text" : "image", scores: flaggedScores(r) });
        return verdict;
      });
      return verdicts.includes(true) ? true : verdicts.includes("violence") ? "violence" : false;
    },
  };
}
