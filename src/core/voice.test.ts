import { describe, expect, it } from "vitest";
import { AudioCache, createVoiceClient, isVoiceSessionRoute, loadVoiceConfig, saveVoiceConfig, VoiceConversation, voiceSlideCancels } from "./voice";

const config = {
  baseUrl: "https://provider.example/api/v1/",
  chatModel: "chat",
  sttModel: "listen",
  ttsModel: "speak",
  voice: "voice",
};

it("round-trips provider settings while excluding credentials and conversation data", () => {
  const backing = new Map<string, string>();
  const storage = {
    getItem: (key: string) => backing.get(key) ?? null,
    setItem: (key: string, value: string) => { backing.set(key, value); },
  };
  expect(loadVoiceConfig(storage)).toBeNull();
  const settings = { ...config, token: "fixture-token", messages: ["private history"] };
  expect(saveVoiceConfig(settings, storage)).toBe(true);
  const [[key, value]] = backing;
  expect(JSON.parse(value)).toEqual(config);
  backing.set(key, JSON.stringify(settings));
  expect(loadVoiceConfig(storage)).toEqual(config);
  backing.set(key, JSON.stringify({ ...config, baseUrl: "http://insecure.example" }));
  expect(loadVoiceConfig(storage)).toBeNull();
});

describe("voice provider", () => {
  it.each(["http://provider.example/v1", "https://user:pw@provider.example/v1", "https://provider.example/v1?key=secret", "https://provider.example/v1#secret"])("rejects inappropriate API base %s", (baseUrl) => {
    expect(() => createVoiceClient({ ...config, baseUrl }, "")).toThrow(/HTTPS/);
  });

  it("uses the configured path and blocks redirects, credentials and browser caching", async () => {
    const calls: Request[] = [];
    const client = createVoiceClient(config, "fixture-token", async (url, init) => {
      calls.push(new Request(url, init));
      return Response.json({ choices: [{ message: { content: "Sounds good!" } }], usage: { prompt_tokens_details: { cached_tokens: 7 } } });
    });
    expect(await client.chat(new VoiceConversation().request("Hello"))).toEqual({ text: "Sounds good!", cachedTokens: 7 });
    const [request] = calls;
    expect(request.url).toBe("https://provider.example/api/v1/chat/completions");
    expect(request.headers.get("authorization")).toBe("Bearer fixture-token");
    expect(request.redirect).toBe("error");
    expect(request.credentials).toBe("omit");
    expect(request.cache).toBe("no-store");
    expect(await request.json()).toMatchObject({ model: "chat", messages: [{ role: "system" }, { role: "user", content: "Hello" }] });
  });

  it("checks only the chat endpoint with one fixed message and the configured credentials", async () => {
    const calls: Request[] = [];
    const client = createVoiceClient(config, "fixture-token", async (url, init) => {
      calls.push(new Request(url, init));
      return Response.json({ choices: [{ message: { role: "assistant", content: "OK" } }] });
    });
    await client.verifyChat();
    expect(calls.map((request) => request.url)).toEqual(["https://provider.example/api/v1/chat/completions"]);
    const [request] = calls;
    expect(request.method).toBe("POST");
    expect(request.mode).toBe("cors");
    expect(request.headers.get("authorization")).toBe("Bearer fixture-token");
    expect(await request.json()).toEqual({ model: "chat", messages: [{ role: "user", content: "Reply with OK." }] });
  });

  it("rejects a successful HTTP response that does not contain usable chat text", async () => {
    const client = createVoiceClient(config, "", async () => Response.json({ data: [{ id: "chat" }] }));
    await expect(client.verifyChat()).rejects.toThrow(/未返回有效文本/);
  });

  it.each<[number, RegExp]>([
    [401, /令牌/],
    [403, /权限/],
    [404, /基础地址.*模型/],
    [429, /用量/],
  ])("gives a recovery hint when the provider returns HTTP %s", async (status, hint) => {
    const client = createVoiceClient(config, "fixture-token", async () =>
      Response.json({ error: { message: "untrusted provider details" } }, { status }),
    );
    const failure = client.verifyChat();
    await expect(failure).rejects.toThrow(hint);
    await expect(failure).rejects.not.toThrow(/untrusted provider details/);
  });

  it("uploads actual recording bytes with the right extension and English language to a keyless proxy", async () => {
    const client = createVoiceClient(config, "", async (url, init) => {
      const request = new Request(url, init);
      expect(request.url).toBe("https://provider.example/api/v1/audio/transcriptions");
      expect(request.headers.has("authorization")).toBe(false);
      const form = await request.formData();
      expect(form.get("language")).toBe("en");
      expect(form.get("model")).toBe("listen");
      expect(form.has("prompt")).toBe(false);
      const file = form.get("file") as File;
      expect(file.name).toBe("recording.mp4");
      expect(await file.text()).toBe("audio fixture");
      return Response.json({ text: "Good morning" });
    });
    expect(await client.transcribe(new Blob(["audio fixture"], { type: "audio/mp4;codecs=mp4a.40.2" }))).toBe("Good morning");
  });

  it("sends only the explicit hint, normalized and limited, to the configured model", async () => {
    const client = createVoiceClient(config, "", async (_, init) => {
      const form = init?.body as FormData;
      expect(form.get("prompt")).toBe(`Weekend plans ${"a".repeat(226)}`);
      expect(form.get("language")).toBe("en");
      return Response.json({ text: "Let's go hiking." });
    });
    const recording = new Blob(["audio fixture"], { type: "audio/webm" });
    expect(await client.transcribe(recording, undefined, ` Weekend\nplans ${"a".repeat(250)} `)).toBe("Let's go hiking.");
  });

  it("sends only the selected reply for synthesized audio and rejects nonaudio responses", async () => {
    const client = createVoiceClient(config, "", async (url, init) => {
      const request = new Request(url, init);
      expect(request.url).toBe("https://provider.example/api/v1/audio/speech");
      expect(await request.json()).toEqual({ model: "speak", voice: "voice", input: "Hello!", response_format: "mp3" });
      return Response.json({ error: "not audio" });
    });
    await expect(client.speech("Hello!")).rejects.toThrow(/音频/);
  });

  it("preserves response bytes and labels generic binary speech as MP3", async () => {
    const client = createVoiceClient(config, "", async () =>
      new Response(new Uint8Array([73, 68, 51, 0]), { headers: { "content-type": "application/octet-stream" } }),
    );
    const audio = await client.speech("Hello!");
    expect(audio.type).toBe("audio/mpeg");
    expect(new Uint8Array(await audio.arrayBuffer())).toEqual(new Uint8Array([73, 68, 51, 0]));
  });

  it.each([
    [{ cached_tokens: 0 }, 0],
    [{}, null],
  ])("distinguishes a zero cache count from unavailable usage (%j)", async (usage, count) => {
    const client = createVoiceClient(config, "", async () =>
      Response.json({ choices: [{ message: { content: "Hello!" } }], usage }),
    );
    expect((await client.chat(new VoiceConversation().request("Hi"))).cachedTokens).toBe(count);
  });
});

it("cancels an upward slide at the threshold without treating downward movement as cancellation", () => {
  expect(voiceSlideCancels(200, 137)).toBe(false);
  expect(voiceSlideCancels(200, 136)).toBe(true);
  expect(voiceSlideCancels(200, 280)).toBe(false);
});

it("keeps the voice session in Chat and expires it in other sections", () => {
  for (const hash of ["", "#/", "#/chat", "#/voice"]) expect(isVoiceSessionRoute(hash)).toBe(true);
  for (const hash of ["#/settings", "#/read/story", "#/voice-preview"]) expect(isVoiceSessionRoute(hash)).toBe(false);
});

it("retains the full chronological prefix and requires a reset at the turn limit", () => {
  const conversation = new VoiceConversation(2);
  const first = conversation.request("One");
  conversation.append("One", "First reply");
  const second = conversation.request("Two");
  expect(second.slice(0, first.length)).toEqual(first);
  expect(second.slice(2)).toEqual([{ role: "assistant", content: "First reply" }, { role: "user", content: "Two" }]);
  conversation.append("Two", "Second reply");
  expect([...conversation.turns()]).toEqual([["One", "First reply"], ["Two", "Second reply"]]);
  expect(() => conversation.request("Three")).toThrow();
  conversation.clear();
  expect(conversation.request("Three")).toEqual([first[0], { role: "user", content: "Three" }]);
});

it("coalesces in-flight recordings, reuses successful audio and evicts within the byte limit", async () => {
  const cache = new AudioCache(4, 4);
  const audio = new Blob(["mp3"]);
  let loads = 0;
  const load = async () => { loads++; return audio; };
  const first = cache.get("one", load);
  const duplicate = cache.get("one", load);
  expect(await Promise.all([first, duplicate])).toEqual([audio, audio]);
  expect(await cache.get("one", load)).toBe(audio);
  expect(loads).toBe(1);
  await cache.get("two", load);
  expect(cache.stats).toMatchObject({ hits: 1, misses: 2, coalesced: 1, entries: 1, bytes: 3 });
  await cache.get("one", load);
  expect(loads).toBe(3);
});

it("retries failed audio and prevents an in-flight result from repopulating a cleared cache", async () => {
  const cache = new AudioCache();
  await expect(cache.get("reply", async () => { throw new Error("offline"); })).rejects.toThrow("offline");
  const result = cache.get("reply", async () => new Blob(["audio"]));
  cache.clear();
  await result;
  expect(cache.stats).toMatchObject({ entries: 0, bytes: 0 });
});

it("preserves completed playback while detaching pending audio from a previous view", async () => {
  const cache = new AudioCache();
  const kept = new Blob(["completed"]);
  await cache.get("kept", async () => kept);
  const stale = cache.get("pending", async () => new Blob(["stale"]));
  cache.discardPending();
  const retry = new Blob(["retried"]);
  expect(await cache.get("pending", async () => retry)).toBe(retry);
  await stale;
  const unexpected = async () => { throw new Error("unexpected request"); };
  expect(await cache.get("pending", unexpected)).toBe(retry);
  expect(await cache.get("kept", unexpected)).toBe(kept);
  expect(cache.stats).toMatchObject({ hits: 2, misses: 3, coalesced: 0 });
});
