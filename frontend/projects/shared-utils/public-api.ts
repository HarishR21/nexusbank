export const appearances = ['system', 'light', 'dark'] as const;
export type Appearance = (typeof appearances)[number];

export function appearance(value: string | null): Appearance {
  return appearances.find(option => option === value) ?? 'system';
}
