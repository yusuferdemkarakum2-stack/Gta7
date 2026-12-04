const express = require("express");
const cors = require("cors");
const pdfParse = require("pdf-parse");

const app = express();
app.use(cors());
app.use(express.json({ limit: "12mb" }));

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


function decodeBase64File(value, maxBytes = 8 * 1024 * 1024) {
  if (typeof value !== "string") throw new Error("Dosya verisi eksik.");
  const clean = value.replace(/^data:[^;]+;base64,/, "");
  if (!/^[A-Za-z0-9+/]*={0,2}$/.test(clean)) throw new Error("Geçersiz dosya biçimi.");
  const buffer = Buffer.from(clean, "base64");
  if (!buffer.length || buffer.length > maxBytes) throw new Error("Dosya boş veya 8 MB sınırını aşıyor.");
  return buffer;
}

app.post("/api/vision", async (req, res) => {
  if (!GROQ_API_KEY) return res.status(503).json({ error: "Sunucu Groq API anahtarı ayarlanmamış." });
  try {
    const image = decodeBase64File(req.body?.imageBase64, 8 * 1024 * 1024);
    const mime = String(req.body?.mimeType || "image/jpeg").toLowerCase();
    if (!["image/jpeg", "image/png", "image/webp"].includes(mime)) {
      return res.status(400).json({ error: "JPG, PNG veya WebP görsel yükleyebilirsin." });
    }
    const question = String(req.body?.prompt || "Bu görseli ayrıntılı şekilde açıkla.").slice(0, 4000);
    const dataUrl = `data:${mime};base64,${image.toString("base64")}`;
    const upstream = await fetch("https://api.groq.com/openai/v1/chat/completions", {
      method: "POST",
      headers: { "Authorization": `Bearer ${GROQ_API_KEY}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        model: "qwen/qwen3.8-27b",
        messages: [{ role: "user", content: [
          { type: "text", text: question },
          { type: "image_url", image_url: { url: dataUrl } }
        ] }],
        temperature: 0.4,
        max_completion_tokens: 2048
      }),
      signal: AbortSignal.timeout(90000)
    });
    const data = await upstream.json().catch(() => ({}));
    if (!upstream.ok) {
      console.error("Groq vision failed:", upstream.status, data?.error?.message || "unknown");
      return res.status(502).json({ error: "Görsel analizi başarısız oldu. Biraz sonra tekrar dene." });
    }
    const answer = data?.choices?.[0]?.message?.content;
    if (typeof answer !== "string") return res.status(502).json({ error: "Görsel modeli boş yanıt döndürdü." });
    return res.json({ answer, model: "qwen/qwen3.8-27b" });
  } catch (error) {
    return res.status(400).json({ error: error.message || "Görsel işlenemedi." });
  }
});

app.post("/api/document", async (req, res) => {
  if (!GROQ_API_KEY) return res.status(503).json({ error: "Sunucu Groq API anahtarı ayarlanmamış." });
  try {
    const file = decodeBase64File(req.body?.fileBase64, 8 * 1024 * 1024);
    const name = String(req.body?.fileName || "document.pdf").slice(0, 180);
    if (!name.toLowerCase().endsWith(".pdf") && req.body?.mimeType !== "application/pdf") {
      return res.status(400).json({ error: "Bu uç nokta PDF dosyalarını kabul ediyor." });
    }
    const parsed = await pdfParse(file);
    const extracted = String(parsed.text || "").trim().slice(0, 45000);
    if (!extracted) return res.status(422).json({ error: "PDF içinden okunabilir metin çıkarılamadı. Taranmış PDF için OCR gerekir." });
    return res.json({ fileName: name, text: extracted, pages: parsed.numpages });
  } catch (error) {
    console.error("PDF parse error:", error.message);
    return res.status(400).json({ error: "PDF okunamadı. Dosyanın bozuk veya parola korumalı olmadığını kontrol et." });
  }
});

app.listen(PORT, "0.0.0.0", () => console.log(`Yusuf AI API listening on ${PORT}`));
