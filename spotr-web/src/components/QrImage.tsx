import QRCode from 'qrcode'
import { useEffect, useState } from 'react'

/**
 * A scannable QR for any link (UPI payments, PRD-003; the check-in poster, PRD-005). Always dark modules on a white square (with a quiet zone), whatever the page theme:
 * phone cameras read black-on-white far more reliably than lime-on-ink.
 */
export default function QrImage({ link, label }: { link: string; label: string }) {
  const [svg, setSvg] = useState('')
  useEffect(() => {
    let active = true
    QRCode.toString(link, { type: 'svg', margin: 2, errorCorrectionLevel: 'M', color: { dark: '#000000', light: '#ffffff' } })
      .then((s) => {
        if (active) setSvg(s)
      })
    return () => {
      active = false
    }
  }, [link])
  return (
    <div
      role="img"
      aria-label={label}
      className="size-56 overflow-hidden rounded-md bg-white p-1 [&_svg]:size-full"
      // the SVG string comes from the qrcode library, built from our own link: no user HTML goes in here
      dangerouslySetInnerHTML={{ __html: svg }}
    />
  )
}
