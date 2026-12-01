# GTA Chat Server (prototype)

A minimal Express + WebSocket server for the GTA Chat Android prototype.

## Deploy on Render

1. Sign in to Render and connect the GitHub repository.
2. Choose **New → Blueprint** (or create a Web Service manually).
3. Select this repository. Render detects `chat-server/render.yaml`.
4. Deploy the `gta-chat-server` service using the Free plan.
5. Copy the assigned `https://...onrender.com` URL.

Health endpoint: `/health`  
WebSocket endpoint: `wss://YOUR-SERVICE.onrender.com/ws`

## Local run (Termux)

```sh
cd chat-server
npm install
npm start
```

## Prototype limitations

This first backend is only a connectivity/broadcast prototype. It has no accounts,
private conversations, durable message history, moderation, or end-to-end encryption.
Messages are broadcast to every connected client and held only in process memory.
Do not use it for private or sensitive conversations. Add authentication, per-room
authorization, persistent storage, rate limits, and abuse controls before public use.

Render Free web services can sleep after 15 minutes without inbound traffic and may
restart; local filesystem data is not durable on the free plan.
