# Website (`web/`)

A static landing site for Saakshi with an in-browser demo and a lender check. Vite + React + TypeScript; deploys to Vercel as a static build.

## Run and build

```sh
cd web
npm ci
npm run dev      # local dev server
npm run build    # tsc type check, then vite build into web/dist
```

On Vercel, set the project's root directory to `web`. `web/vercel.json` sets the build command, the `dist` output and long caching for hashed assets.

## What is on the page

- Landing sections: hero with a 3D Income Passport card (lazy-loaded three.js chunk; a flat card when WebGL is off; still under `prefers-reduced-motion`), gig profiles and capture modes, the problem, how it works, privacy, new in v0.4.0, proof tables copied from the README with their caveats, team and links.
- **Try it in your browser**: a phone-frame walk through the demo flow. The ride timeline is a fixed sample shape, the payout is the sample ₹1,240.50 marked DEMO, and "Generate passport" calls `createDemoPassport()` from `web/src/lib/passport`, which signs with a fresh browser key. The QR and the downloadable `.saakshi` file are demo data.
- **For lenders**: paste QR text, scan it with the camera, open a `.saakshi` file or pick a sample from `web/public/vectors/` (copies of `shared/test-vectors/`). It calls `verifyInput()`. The browser does not check the key attestation chain, so its best verdict is yellow (SIGNATURE OK · KEY NOT VERIFIED); green needs the app.

## Limits

- Camera QR scanning uses the browser's BarcodeDetector, so the button shows only where it exists (Chrome on Android, some desktops). Elsewhere, paste the QR text or open the file.
- The four screenshots in `web/public/shots/` are from an emulator test build with DEMO data.
- Nothing is sent anywhere: verification and demo signing run in the page.
