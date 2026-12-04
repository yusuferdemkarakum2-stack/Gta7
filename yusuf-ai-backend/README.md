# Yusuf AI backend

A small Node.js API proxy for the Yusuf AI Android app. The Groq key stays on the server and is never shipped in the APK.

## Deploy free on Render

1. In Render, choose **New → Blueprint** and connect this repository.
2. Select branch **yusuf-ai**. When asked for the Blueprint file, use `yusuf-ai-backend/render.yaml`.
3. Enter your Groq key when Render prompts for `GROQ_API_KEY`. You can also set it later under the service's **Environment** page.
4. Deploy the service. Its public URL will look like `https://<your-service-name>.onrender.com`.
5. Open `https://<your-service-name>.onrender.com/health`; it should return `{"status":"ok"}`.

Render's free web services sleep after 15 minutes without traffic; the first request after sleep may take around a minute. Free service is intended for testing/hobby use.

## API

- `GET /` — service status and model list
- `GET /health` — checks whether the server key is configured
- `GET /api/models` — supported models
- `POST /api/chat` — JSON body: `{"model":"openai/gpt-oss-20b","messages":[{"role":"user","content":"Merhaba"}]}`

Allowed model IDs:
- `openai/gpt-oss-20b`
- `openai/gpt-oss-120b`

## Security

Never commit `GROQ_API_KEY`, put it in Android source, or paste it into a chat. Configure it only in Render Environment. The mobile app calls this API over HTTPS.
