import { useEffect, useRef, useState } from 'react'

// BarcodeDetector exists in Chrome on Android and some desktops; the button is hidden elsewhere.
type Detector = { detect(src: CanvasImageSource): Promise<{ rawValue: string }[]> }
const Ctor = (globalThis as unknown as { BarcodeDetector?: new (o: { formats: string[] }) => Detector }).BarcodeDetector

export const canScan = !!Ctor && !!navigator.mediaDevices?.getUserMedia

export default function Scan({ onText }: { onText: (t: string) => void }) {
  const video = useRef<HTMLVideoElement>(null)
  const [on, setOn] = useState(false)
  const [err, setErr] = useState('')

  useEffect(() => {
    if (!on || !Ctor) return
    let stream: MediaStream | undefined
    let live = true
    const det = new Ctor({ formats: ['qr_code'] })
    ;(async () => {
      try {
        stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } })
        const v = video.current!
        v.srcObject = stream
        await v.play()
        while (live) {
          const [hit] = await det.detect(v).catch(() => [])
          if (hit?.rawValue) {
            onText(hit.rawValue)
            setOn(false)
            return
          }
          await new Promise((r) => setTimeout(r, 250))
        }
      } catch {
        setErr('The camera could not be opened. Paste the QR text instead.')
        setOn(false)
      }
    })()
    return () => {
      live = false
      stream?.getTracks().forEach((t) => t.stop())
    }
  }, [on, onText])

  if (!canScan) return null
  return (
    <div className="scan">
      <button className="ghost" onClick={() => { setErr(''); setOn(!on) }}>{on ? 'Stop camera' : 'Scan a QR with the camera'}</button>
      {on && <video ref={video} muted playsInline aria-label="Camera view for scanning a passport QR" />}
      {err && <p role="alert" className="small">{err}</p>}
    </div>
  )
}
