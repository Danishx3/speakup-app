import { NextFunction, Request, Response } from "express";
import { getApps, initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";

export interface AuthenticatedRequest extends Request {
  uid?: string;
}

function ensureFirebaseAdminInitialized(): void {
  if (getApps().length === 0) {
    initializeApp();
  }
}

export async function requireFirebaseAuth(
  req: AuthenticatedRequest,
  res: Response,
  next: NextFunction
): Promise<void> {
  const authHeader = req.header("Authorization");
  if (authHeader && authHeader.startsWith("Bearer ")) {
    const idToken = authHeader.slice("Bearer ".length).trim();
    try {
      ensureFirebaseAdminInitialized();
      const decoded = await getAuth().verifyIdToken(idToken);
      req.uid = decoded.uid;
      next();
      return;
    } catch {
      res.status(401).json({ error: "Invalid or expired authentication token." });
      return;
    }
  }

  const isLocalEmulatorOrTest =
    process.env.FUNCTIONS_EMULATOR === "true" ||
    process.env.NODE_ENV === "test" ||
    process.env.LOCAL_DEV_SERVER === "true";

  if (isLocalEmulatorOrTest && process.env.ALLOW_DEV_USER === "true") {
    req.uid = req.header("X-Dev-User-Id")?.trim() || "dev-user";
    next();
    return;
  }

  res.status(401).json({ error: "Missing Authorization Bearer token." });
}
