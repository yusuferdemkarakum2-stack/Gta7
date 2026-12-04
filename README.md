# GTA 7 Android — fan prototype

Unofficial fan-made prototype using an original character. Not affiliated with or endorsed by Rockstar Games.

## First milestone
A lightweight, offline, pseudo-3D city prototype for low-spec Android devices, with touch movement and simple visual effects. This is not a full GTA-scale game or a full 3D engine yet.

## Download the APK
After a successful GitHub Actions run:
1. Open the **Actions** tab.
2. Select the latest **Android APK Build** run.
3. Download the `gta7-debug-apk` artifact.

The APK is a debug build for testing.


## Yusuf AI (Groq)

The `yusuf-ai` branch adds a separate Android app module (`yusufai`) and a Groq proxy backend (`yusuf-ai-backend`). The existing GTA 7 and GTA Chat modules remain intact.

- Android app: `yusufai`
- Backend: `yusuf-ai-backend`
- Models: `openai/gpt-oss-20b` and `openai/gpt-oss-120b`
- Render Blueprint: `yusuf-ai-backend/render.yaml`

Deploy the backend first and set `GROQ_API_KEY` in Render Environment. Never place the Groq key in the APK. After deployment, add a GitHub Actions repository variable named `YUSUF_AI_API_URL` containing the public backend URL (for example, `https://your-service.onrender.com/`). Open Settings → Secrets and variables → Actions → Variables. Then the APK workflow automatically uses that address. You can also build locally with the Gradle property `YUSUF_AI_API_URL`:

```bash
gradle :yusufai:assembleDebug -PYUSUF_AI_API_URL=https://YOUR-SERVICE.onrender.com/
```

The Actions workflow also builds a Yusuf AI debug APK, but its default backend URL is a placeholder until you supply the deployed Render URL.
