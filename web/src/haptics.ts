const PATTERNS: Record<string, number[]> = {
  placed: [15],
  selected: [8],
  deleted: [20, 40, 20],
};

export function buzz(edit: string, phone: Pick<Partial<Navigator>, 'vibrate'> = navigator): void {
  const pattern = PATTERNS[edit];
  if (pattern) phone.vibrate?.(pattern);
}
