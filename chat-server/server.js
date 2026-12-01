const express = require("express");
const http = require("http");
const WebSocket = require("ws");

const app = express();
app.use(express.json({ limit: "32kb" }));

app.get("/", (_req, res) => {
  res.json({ name: "GTA Chat API", status: "online", websocket: "/ws" });
});
app.get("/health", (_req, res) => res.status(200).send("ok"));

const server = http.createServer(app);
const wss = new WebSocket.Server({ server, path: "/ws" });

wss.on("connection", (socket) => {
  socket.send(JSON.stringify({ type: "system", text: "Connected to GTA Chat server" }));

  socket.on("message", (raw) => {
    if (raw.length > 8192) return;
    let message;
    try {
      message = JSON.parse(raw.toString());
    } catch {
      socket.send(JSON.stringify({ type: "error", text: "Invalid JSON" }));
      return;
    }

    if (message.type !== "chat" || typeof message.text !== "string") return;
    const text = message.text.trim().slice(0, 2000);
    const username = typeof message.username === "string"
      ? message.username.trim().slice(0, 32)
      : "Misafir";
    if (!text) return;

    const outgoing = JSON.stringify({
      type: "chat",
      username: username || "Misafir",
      text,
      sentAt: new Date().toISOString()
    });

    for (const client of wss.clients) {
      if (client.readyState === WebSocket.OPEN) client.send(outgoing);
    }
  });
});

const port = Number(process.env.PORT) || 10000;
server.listen(port, "0.0.0.0", () => {
  console.log(`GTA Chat server listening on ${port}`);
});
