import { z } from "zod";
import { ApiError } from "@/lib/api/client";

export const webhookUrlHint = "Only public HTTPS endpoints are supported. Local and private network addresses are not allowed.";

export const webhookUrlSchema = z.string().trim().max(2048).refine((value) => {
  try {
    if (!/^https:\/\//i.test(value) || value.includes("#")) return false;
    const url = new URL(value);
    const hostname = url.hostname.toLowerCase().replace(/\.$/, "");
    return url.protocol === "https:" && !!hostname && !url.username && !url.password &&
      (!url.port || url.port === "443") && hostname !== "localhost" &&
      !hostname.endsWith(".localhost") && !hostname.includes(":") &&
      !/^[\d.]+$/.test(hostname) && !/^0x[\da-f]+$/.test(hostname);
  } catch {
    return false;
  }
}, "Enter a valid HTTPS URL with a hostname on port 443, without credentials or a fragment.");

export function webhookUrlServerError(error: unknown, urlOnly = false): string | undefined {
  if (!(error instanceof ApiError)) return undefined;
  if (error.fields.url) return error.fields.url;
  if (error.status === 400 && (urlOnly || error.message.startsWith("URL must use HTTPS"))) return error.message;
  return undefined;
}

export const endpointSchema = z.object({
  name: z.string().trim().min(1, "Enter an endpoint name.").max(120),
  url: webhookUrlSchema,
  description: z.string().max(500).optional(),
  eventTypeIds: z.array(z.string().uuid()).min(1, "Select at least one event type.").max(100),
});
export type EndpointValues = z.infer<typeof endpointSchema>;
