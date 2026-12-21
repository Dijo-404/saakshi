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

- Style: a text-mode manual page. One system monospace stack, 16px on a 24px line, hierarchy by weight and colour only, 1px square boxes, rows of periods between sections. Four colours, one job each: orange for primary actions, blue for links and chosen options, yellow only for the announcement strip, green for verified results and numbers measured on a phone. No web fonts.
- Sections: announcement strip, piped nav, title with a 3D Income Passport card in a framed figure (lazy-loaded three.js chunk; a flat card when WebGL is off; still under `prefers-reduced-motion`), why lenders care (with source links), the six gig-work profiles table, How it works tabs (Worker with an ASCII diagram, Lender, Privacy), the demo, the verifier, Proof tables from `ml/REPORT.md` and the README with their caveats and a Not measured yet list, New in v0.4.0, For lenders (features, business model, honest limits), footer with team, release, APK and video links.
- **Try it in your browser**: a phone-frame walk through the demo flow. The ride timeline is a fixed sample shape, the payout is the sample ₹1,240.50 marked DEMO, and "Generate passport" calls `createDemoPassport()` from `web/src/lib/passport`, which signs with a fresh browser key. The QR and the downloadable `.saakshi` file are demo data.
- **Verify a passport**: paste QR text, scan it with the camera, open a `.saakshi` file or pick a sample from `web/public/vectors/` (copies of `shared/test-vectors/`). It calls `verifyInput()`. The browser does not check the key attestation chain, so its best verdict is yellow (SIGNATURE OK · KEY NOT VERIFIED); green needs the app.

## Limits

- Camera QR scanning uses the browser's BarcodeDetector, so the Camera option shows only where it exists (Chrome on Android, some desktops). Elsewhere, paste the QR text or open the file.
- The four screenshots in `web/public/shots/` are from an emulator test build with DEMO data.
- Nothing is sent anywhere: verification and demo signing run in the page.
