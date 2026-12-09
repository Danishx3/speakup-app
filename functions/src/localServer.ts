import "dotenv/config";
import { createApp } from "./app.js";

process.env.LOCAL_DEV_SERVER = "true";
if (!process.env.USE_IN_MEMORY_STORE) {
  process.env.USE_IN_MEMORY_STORE = "true";
}

const port = Number(process.env.PORT ?? 5001);
const app = createApp();

app.listen(port, () => {
  console.log(`SpeakUp local backend running at http://localhost:${port}`);
});
