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
} as const

export function Mark({ shape = 'closed', onBrand = false, ...props }: Omit<ComponentProps<'svg'>, 'viewBox' | 'children'> & {
  shape?: keyof typeof shapes
  onBrand?: boolean
}) {
  const { viewBox, next, you, reason } = shapes[shape]
  return <svg viewBox={viewBox} {...props} aria-hidden="true" focusable="false">
    <path d={next} fill={onBrand ? 'var(--next-on-brand)' : 'var(--next)'} />
    <path d={you} fill={onBrand ? 'var(--on-brand)' : 'var(--you)'} />
    <path d={reason} fill="var(--reason)" />
  </svg>
}
