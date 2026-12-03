import { describe, expect, it } from "vitest";
import { ApiError } from "@/lib/api/client";
import { endpointSchema, webhookUrlSchema, webhookUrlServerError } from "./schemas";
const eventTypeIds = ["c212fb6d-751a-4893-a559-a7389f68d276"];
describe("endpoint validation", () => {
  it.each([
    "file:///tmp/hook",
    "ftp://example.com/hook",
    "https://user:pass@example.com/hook",
    "https://example.com/hook#fragment",
    "http://example.com/hook",
    "https://example.com:8443/hook",
    "https://localhost/hook",
    "https://api.localhost./hook",
    "https://127.0.0.1/hook",
    "https://8.8.8.8/hook",
    "https://[::1]/hook",
    "https:example.com/hook",
  ])("rejects unsupported URL %s", (url) => {
    expect(
      endpointSchema.safeParse({ name: "Test endpoint", url, eventTypeIds })
        .success,
    ).toBe(false);
  });
  it("requires an event subscription", () => {
    expect(
      endpointSchema.safeParse({
        name: "Test endpoint",
        url: "https://example.com/hook",
        eventTypeIds: [],
      }).success,
    ).toBe(false);
  });
  it("accepts HTTPS with valid event types", () => {
    expect(
      endpointSchema.safeParse({
        name: "Test endpoint",
        url: "https://example.com/hook",
        eventTypeIds,
      }).success,
    ).toBe(true);
  });
  it("accepts explicit HTTPS port 443", () => {
    expect(webhookUrlSchema.safeParse("https://example.com:443/hook").success).toBe(true);
  });
  it("maps URL-specific backend validation errors to the field", () => {
    expect(webhookUrlServerError(new ApiError("Validation failed", 400, { url: "Invalid URL" }))).toBe("Invalid URL");
    expect(webhookUrlServerError(new ApiError("URL must use HTTPS on port 443", 400))).toBe("URL must use HTTPS on port 443");
    expect(webhookUrlServerError(new ApiError("Not authorized", 403))).toBeUndefined();
    expect(webhookUrlServerError(new ApiError("Invalid destination", 400), true)).toBe("Invalid destination");
  });
});
