import type { ComponentProps } from 'react'

// Paths are drawn in this order: suggested book, read book, reason.
const shapes = {
  closed: {
    viewBox: '0 0 91.44 83.41',
    next: 'M33.8 63.57A13.5 13.5 0 0 0 57.64 76.25L89.57 16.21Q91.44 12.68 87.91 10.8L71.14 1.88Q67.6 0 65.73 3.53Z',
    you: 'M33.8 76.25A13.5 13.5 0 0 0 57.64 63.57L25.72 3.53Q23.84 0 20.31 1.88L3.53 10.8Q0 12.68 1.88 16.21Z',
    reason: 'M45.72 41.15L57.64 63.57A13.5 13.5 0 1 1 33.8 63.57Z',
  },
  open: {
    viewBox: '0 0 127.67 70.12',
    next: 'M55.16 46.28A13.5 13.5 0 0 0 72.51 66.96L124.6 23.25Q127.67 20.68 125.09 17.62L112.88 3.06Q110.31 0 107.25 2.57Z',
    you: 'M55.16 66.96A13.5 13.5 0 0 0 72.51 46.28L20.42 2.57Q17.36 0 14.78 3.06L2.57 17.62Q0 20.68 3.06 23.25Z',
    reason: 'M63.83 39L72.51 46.28A13.5 13.5 0 1 1 55.16 46.28Z',
  },
  loading1: {
    viewBox: '0 0 130 88',
    next: 'M51.9 71.23A13.5 13.5 0 0 0 78.1 77.77L94.55 11.79Q95.52 7.9 91.64 6.94L73.2 2.34Q69.32 1.37 68.35 5.25Z',
    you: 'M51.9 77.77A13.5 13.5 0 0 0 78.1 71.23L61.65 5.25Q60.68 1.37 56.8 2.34L38.36 6.94Q34.48 7.9 35.45 11.79Z',
    reason: 'M65 18.7L78.1 71.23A13.5 13.5 0 1 1 51.9 71.23Z',
  },
  loading2: {
    viewBox: '0 0 130 88',
    next: 'M53.08 68.16A13.5 13.5 0 0 0 76.92 80.84L108.84 20.8Q110.72 17.27 107.19 15.39L90.41 6.47Q86.88 4.59 85 8.12Z',
    you: 'M53.08 80.84A13.5 13.5 0 0 0 76.92 68.16L45 8.12Q43.12 4.59 39.59 6.47L22.81 15.39Q19.28 17.27 21.16 20.8Z',
    reason: 'M65 45.74L76.92 68.16A13.5 13.5 0 1 1 53.08 68.16Z',
  },
  loading3: {
    viewBox: '0 0 130 88',
    next: 'M56.32 64.16A13.5 13.5 0 0 0 73.68 84.84L125.77 41.13Q128.83 38.56 126.26 35.5L114.05 20.94Q111.48 17.88 108.41 20.45Z',
    you: 'M56.32 84.84A13.5 13.5 0 0 0 73.68 64.16L21.59 20.45Q18.52 17.88 15.95 20.94L3.74 35.5Q1.17 38.56 4.23 41.13Z',
    reason: 'M65 56.88L73.68 64.16A13.5 13.5 0 1 1 56.32 64.16Z',
  },
} as const

export function Mark({ shape = 'closed', onBrand = false, ...props }: Omit<ComponentProps<'svg'>, 'viewBox' | 'children'> & {
  shape?: keyof typeof shapes
  onBrand?: boolean
}) {
  const { viewBox, next, you, reason } = shapes[shape]
  return <svg viewBox={viewBox} {...props} aria-hidden="true" focusable="false">
    <path d={next} className={onBrand ? 'mark-next-on-brand' : 'mark-next'} />
    <path d={you} className={onBrand ? 'mark-you-on-brand' : 'mark-you'} />
    <path d={reason} className="mark-reason" />
  </svg>
}
