// The real OpenAI behind a frame scene job's Deps

import { createHash } from "node:crypto";
import OpenAI, { toFile } from "openai";
import { imageType } from "./mime";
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
      return res.results.some((r) => r.flagged);
    },
  };
}
