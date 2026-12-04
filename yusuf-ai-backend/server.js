const express = require("express");
const cors = require("cors");

const app = express();
app.use(cors());
app.use(express.json({ limit: "64kb" }));

const PORT = Number(process.env.PORT) || 10000;
const GROQ_API_KEY = process.env.GROQ_API_KEY;
const ALLOWED_MODELS = new Set([
  "openai/gpt-oss-20b",
  "openai/gpt-oss-120b"
]);

app.get("/", (_req, res) => res.json({
  name: "Yusuf AI API",
  status: "online",
  models: [...ALLOWED_MODELS]
}));

app.get("/health", (_req, res) => {
  if (!GROQ_API_KEY) return res.status(503).json({ status: "missing_api_key" });
  return res.json({ status: "ok" });
});

app.get("/api/models", (_req, res) => res.json({
  models: [
    { id: "openai/gpt-oss-20b", name: "GPT-OSS 20B" },
    { id: "openai/gpt-oss-120b", name: "GPT-OSS 120B" }
  ]
}));

app.post("/api/chat", async (req, res) => {
  if (!GROQ_API_KEY) return res.status(503).json({ error: "Sunucu Groq API anahtarı henüz ayarlanmamış." });

  const model = String(req.body?.model || "openai/gpt-oss-20b");
  const messages = req.body?.messages;
  if (!ALLOWED_MODELS.has(model)) {
    return res.status(400).json({ error: "Desteklenmeyen model." });
  }
  if (!Array.isArray(messages) || messages.length < 1 || messages.length > 30) {
    return res.status(400).json({ error: "messages 1-30 arası ileti içermeli." });
  }

  const safeMessages = [];
  for (const item of messages) {
    if (!item || !["system", "user", "assistant"].includes(item.role) || typeof item.content !== "string") {
      return res.status(400).json({ error: "Geçersiz mesaj biçimi." });
    }
    safeMessages.push({ role: item.role, content: item.content.slice(0, 12000) });
  }

  try {
    const upstream = await fetch("https://api.groq.com/openai/v1/chat/completions", {
      method: "POST",
      headers: {
        "Authorization": `Bearer ${GROQ_API_KEY}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        model,
        messages: safeMessages,
        temperature: 0.7,
        max_completion_tokens: 2048
      }),
      signal: AbortSignal.timeout(90000)
    });

    const data = await upstream.json().catch(() => ({}));
    if (!upstream.ok) {
      console.error("Groq request failed:", upstream.status, data?.error?.message || "unknown error");
      return res.status(upstream.status === 429 ? 429 : 502).json({
        error: upstream.status === 429
          ? "Groq kullanım sınırına ulaşıldı. Biraz sonra tekrar dene."
          : "Groq yanıt veremedi. Model veya API ayarlarını kontrol et."
      });
    }

    const answer = data?.choices?.[0]?.message?.content;
    if (typeof answer !== "string") return res.status(502).json({ error: "Model boş yanıt döndürdü." });
    return res.json({ model, answer });
  } catch (error) {
    console.error("Chat request error:", error.message);
    return res.status(504).json({ error: "Yanıt zaman aşımına uğradı. Tekrar dene." });
  }
});

app.listen(PORT, "0.0.0.0", () => console.log(`Yusuf AI API listening on ${PORT}`));
