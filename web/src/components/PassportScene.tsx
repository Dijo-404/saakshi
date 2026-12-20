import { useEffect, useMemo, useRef, useState } from 'react'
import { Canvas, useFrame } from '@react-three/fiber'
import * as THREE from 'three'
import QRCode from 'qrcode'

const W = 1024
const H = 640
const MONO = "ui-monospace, 'SF Mono', Menlo, Consolas, 'JetBrains Mono', monospace"

// The card face is drawn like the page: white, 1px rules, one monospace face, a reversed DEMO run.
async function drawFront(qrText: string): Promise<HTMLCanvasElement> {
  const c = document.createElement('canvas')
  c.width = W
  c.height = H
  const g = c.getContext('2d')!
  g.fillStyle = '#ffffff'
  g.fillRect(0, 0, W, H)
  g.strokeStyle = '#414141'
  g.lineWidth = 3
  g.strokeRect(1.5, 1.5, W - 3, H - 3)
  g.fillStyle = '#f35815'
  g.fillRect(48, 56, 6, 52)
  g.fillStyle = '#000'
  g.font = `700 52px ${MONO}`
  g.fillText('Income Passport', 76, 100)
  g.fillStyle = '#414141'
  g.font = `400 36px ${MONO}`
  const lines = ['Signed on', 'the phone.', '', 'Checked by', 'QR, offline.']
  lines.forEach((l, i) => g.fillText(l, 76, 190 + i * 48))
  g.fillStyle = '#c1c1c1'
  g.fillText('.'.repeat(24), 76, 440)
  g.fillStyle = '#111'
  g.fillRect(76, 470, 132, 52)
  g.fillStyle = '#fff'
  g.font = `600 32px ${MONO}`
  g.fillText('DEMO', 104, 507)
  g.fillStyle = '#737373'
  g.font = `400 30px ${MONO}`
  g.fillText('sample', 228, 507)
  const qr = document.createElement('canvas')
  await QRCode.toCanvas(qr, qrText, { margin: 2, width: 400, errorCorrectionLevel: 'L' })
  g.drawImage(qr, 576, 120, 400, 400)
  g.strokeRect(576, 120, 400, 400)
  return c
}

function Card({ qrText, still, onReady }: { qrText: string; still: boolean; onReady?: () => void }) {
  const ref = useRef<THREE.Group>(null)
  const [tex, setTex] = useState<THREE.Texture | null>(null)
  useEffect(() => {
    let live = true
    drawFront(qrText).then((c) => {
      if (!live) return
      const t = new THREE.CanvasTexture(c)
      t.colorSpace = THREE.SRGBColorSpace
      t.anisotropy = 8
      setTex(t)
      onReady?.()
    })
    return () => {
      live = false
    }
  }, [qrText, onReady])
  useFrame(() => {
    if (!still && ref.current) ref.current.rotation.y = Math.sin(performance.now() / 5000) * 0.35
  })
  const edge = useMemo(() => new THREE.MeshStandardMaterial({ color: '#414141', roughness: 0.8 }), [])
  return (
    <group ref={ref} rotation={[-0.06, still ? -0.25 : 0, 0.02]}>
      <mesh material={edge}>
        <boxGeometry args={[3.2, 2, 0.04]} />
      </mesh>
      {tex && (
        <mesh position={[0, 0, 0.021]}>
          <planeGeometry args={[3.2, 2]} />
          <meshBasicMaterial map={tex} toneMapped={false} />
        </mesh>
      )}
    </group>
  )
}

export default function PassportScene({ qrText, onReady }: { qrText: string; onReady?: () => void }) {
  const still = matchMedia('(prefers-reduced-motion: reduce)').matches
  return (
    <Canvas
      dpr={[1, 2]}
      frameloop={still ? 'demand' : 'always'}
      camera={{ position: [0, 0, 3.9], fov: 40 }}
      gl={{ antialias: true, alpha: true }}
      aria-hidden="true"
    >
      <ambientLight intensity={1} />
      <directionalLight position={[3, 4, 5]} intensity={1.2} />
      <Card qrText={qrText} still={still} onReady={onReady} />
    </Canvas>
  )
}
