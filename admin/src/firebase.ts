import { initializeApp } from "firebase/app";
import { connectAuthEmulator, getAuth } from "firebase/auth";
import { connectFunctionsEmulator, getFunctions } from "firebase/functions";
import { firebaseConfig } from "./firebaseConfig";

// The dev build only ever talks to the emulators, under a demo project. No build points a dev server at production.
export const DEV = import.meta.env.DEV;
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
