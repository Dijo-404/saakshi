import { useEffect, useMemo, useRef, useState } from 'react'
import { Canvas, useFrame } from '@react-three/fiber'
import { Float, RoundedBox } from '@react-three/drei'
import * as THREE from 'three'
import QRCode from 'qrcode'

const W = 1024
const H = 640

async function drawFront(qrText: string): Promise<HTMLCanvasElement> {
  const c = document.createElement('canvas')
  c.width = W
  c.height = H
  const g = c.getContext('2d')!
  g.fillStyle = '#14213D'
  g.fillRect(0, 0, W, H)
  // guilloche-style security lines
  g.strokeStyle = 'rgba(207,224,218,0.13)'
  g.lineWidth = 1.5
  for (let k = 0; k < 18; k++) {
    g.beginPath()
    for (let x = 0; x <= W; x += 8) {
      const y = 120 + k * 26 + Math.sin(x / 70 + k * 0.6) * 22
      if (x === 0) g.moveTo(x, y)
      else g.lineTo(x, y)
    }
    g.stroke()
  }
  await document.fonts.ready
  g.fillStyle = '#F3F5F2'
  g.font = '700 64px "Bricolage Grotesque", sans-serif'
  g.fillText('Income Passport', 56, 110)
  g.font = '400 30px "Atkinson Hyperlegible", sans-serif'
  g.fillStyle = '#CFE0DA'
  g.fillText('Signed on the worker’s phone', 56, 160)
  g.fillText('Checked by QR, offline', 56, 200)
  // DEMO stamp
  g.save()
  g.translate(210, 470)
  g.rotate(-0.12)
  g.strokeStyle = '#FED54A'
  g.lineWidth = 6
  g.strokeRect(-150, -55, 300, 110)
  g.fillStyle = '#FED54A'
  g.font = '700 72px "Bricolage Grotesque", sans-serif'
  g.textAlign = 'center'
  g.fillText('DEMO', 0, 26)
  g.restore()
  const qr = document.createElement('canvas')
  await QRCode.toCanvas(qr, qrText, { margin: 2, width: 380, errorCorrectionLevel: 'L' })
  g.fillStyle = '#fff'
  g.fillRect(588, 210, 380, 380)
  g.drawImage(qr, 588, 210, 380, 380)
  return c
}

function Card({ qrText, still }: { qrText: string; still: boolean }) {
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
    })
    return () => {
      live = false
    }
  }, [qrText])
  useFrame((_, dt) => {
    if (!still && ref.current) ref.current.rotation.y = Math.sin(performance.now() / 4000) * 0.45
    void dt
  })
  const edge = useMemo(() => new THREE.MeshStandardMaterial({ color: '#0d1830', roughness: 0.6 }), [])
  return (
    <group ref={ref} rotation={[-0.08, still ? -0.3 : 0, 0.04]}>
      <RoundedBox args={[3.2, 2, 0.06]} radius={0.08} smoothness={4} material={edge} />
      {tex && (
        <mesh position={[0, 0, 0.031]}>
          <planeGeometry args={[3.08, 1.925]} />
          <meshStandardMaterial map={tex} roughness={0.45} metalness={0.05} />
        </mesh>
      )}
    </group>
  )
}

export default function PassportScene({ qrText }: { qrText: string }) {
  const still = matchMedia('(prefers-reduced-motion: reduce)').matches
  return (
    <Canvas
      dpr={[1, 2]}
      frameloop={still ? 'demand' : 'always'}
      camera={{ position: [0, 0, innerWidth < 600 ? 5.2 : 4.2], fov: 40 }}
      gl={{ antialias: true, alpha: true }}
      aria-hidden="true"
    >
      <ambientLight intensity={0.9} />
      <directionalLight position={[3, 4, 5]} intensity={1.6} />
      {still ? (
        <Card qrText={qrText} still />
      ) : (
        <Float speed={1.2} rotationIntensity={0.25} floatIntensity={0.6}>
          <Card qrText={qrText} still={false} />
        </Float>
      )}
    </Canvas>
  )
}
