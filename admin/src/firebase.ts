import { initializeApp } from "firebase/app";
import { connectAuthEmulator, getAuth } from "firebase/auth";
import { connectFunctionsEmulator, getFunctions } from "firebase/functions";
import { firebaseConfig } from "./firebaseConfig";

// The dev server only ever talks to the emulators, under a demo project. __ADMIN_DEV__ comes from vite.config.ts.
export const DEV = __ADMIN_DEV__;

// A page served from this computer must never use the production config, whatever flipped the flag.
if (!DEV && ["localhost", "127.0.0.1"].includes(location.hostname)) {
  throw new Error("Refusing to start: this page is on localhost but would use the production Firebase config.");
}

const config = DEV ? { apiKey: "demo-key", authDomain: "localhost", projectId: "demo-doompet", appId: "demo" } : firebaseConfig;

export const app = initializeApp(config);
export const auth = getAuth(app);
export const functions = getFunctions(app, "us-central1");

if (DEV) {
  connectAuthEmulator(auth, "http://127.0.0.1:9099", { disableWarnings: true });
  connectFunctionsEmulator(functions, "127.0.0.1", 5001);
}

export const fileUrl = DEV
  ? "http://127.0.0.1:5001/demo-doompet/us-central1/adminFile"
  : `https://us-central1-${config.projectId}.cloudfunctions.net/adminFile`;
