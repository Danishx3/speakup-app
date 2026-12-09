import Busboy from "busboy";
import { Request } from "express";

export interface MultipartAudioPayload {
  audioBuffer: Buffer;
  mimeType: string;
  fields: Record<string, string>;
}

const MAX_AUDIO_BYTES = 15 * 1024 * 1024; // 15 MB

/**
 * Parses multipart/form-data audio uploads entirely in memory so audio is
 * discarded immediately after scoring unless the user explicitly opted in.
 */
export function parseMultipartAudio(req: Request): Promise<MultipartAudioPayload> {
  return new Promise((resolve, reject) => {
    const busboy = Busboy({
      headers: req.headers,
      limits: {
        fileSize: MAX_AUDIO_BYTES,
        files: 1
      }
    });

    const audioChunks: Buffer[] = [];
    let mimeType = "audio/wav";
    const fields: Record<string, string> = {};

    busboy.on("file", (_fieldname, file, info) => {
      if (info.mimeType) {
        mimeType = info.mimeType;
      }
      file.on("data", (chunk: Buffer) => {
        audioChunks.push(chunk);
      });
      file.on("limit", () => {
        reject(new Error("Audio file exceeds maximum allowed size (15 MB)."));
      });
    });

    busboy.on("field", (name, val) => {
      fields[name] = val;
    });

    busboy.on("error", (err) => reject(err));

    busboy.on("finish", () => {
      resolve({
        audioBuffer: Buffer.concat(audioChunks),
        mimeType,
        fields
      });
    });

    const rawBody = (req as Request & { rawBody?: Buffer }).rawBody;
    if (rawBody) {
      busboy.end(rawBody);
    } else {
      req.pipe(busboy);
    }
  });
}
