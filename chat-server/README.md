# GTA Chat backend

Node.js + WebSocket API for GTA Chat. Accounts use email/password; passwords are stored as bcrypt hashes (never plaintext). Messages are stored in PostgreSQL and loaded when a user opens a conversation.

## Required environment variables

Configure these on the Render Web Service (**Dashboard → gta-chat-server → Environment**):

- `DATABASE_URL`: PostgreSQL connection string (a Neon PostgreSQL URL works; enable SSL).
- `JWT_SECRET`: a long random secret, at least 32 random bytes.

The service intentionally refuses to start without both variables. Create a PostgreSQL database first (for example, a free Neon project), copy its connection string into `DATABASE_URL`, and generate a unique random value for `JWT_SECRET`. Do not commit either secret to GitHub or share them in chat.

On first start, the API automatically creates the `users` and `messages` tables.

## Render service

- Root directory: `chat-server`
- Build command: `npm install`
- Start command: `npm start`

API: `https://YOUR-SERVICE.onrender.com`  
WebSocket: `wss://YOUR-SERVICE.onrender.com/ws`

## API

- `POST /auth/register` — JSON `{ "email": "...", "password": "..." }`
- `POST /auth/login` — same JSON; returns a signed access token.
- `GET /messages` — group message history (Bearer token required).
- `GET /messages?peer=username` — direct message history (Bearer token required).

Passwords must contain at least 8 characters. They are hashed with bcrypt. The Android app sends the access token over HTTPS/WSS.

## Important limitations

This is an early release, not a full Telegram replacement. Direct messages are saved and can be retrieved after reconnecting, but online status and delivery notifications are basic. There is no end-to-end encryption, email verification, password reset, file/image sharing, or push notifications. Render's free web service can sleep after inactivity; the database is separate and must remain active. Do not use this prototype for highly sensitive conversations.
