const LEVELS = ['log', 'info', 'warn', 'error'] as const;
const MAX_STACK_LENGTH = 600;

export type LogLevel = (typeof LEVELS)[number];
export type LogSink = (level: LogLevel, text: string) => void;
export type TappableConsole = Record<LogLevel, (...args: unknown[]) => void>;

export function describe(value: unknown): string {
  if (typeof value === 'string') return value;
  if (value instanceof Error) return (value.stack ?? `${value.name}: ${value.message}`).slice(0, MAX_STACK_LENGTH);
  if (typeof Event !== 'undefined' && value instanceof Event) return `event ${value.type}`;
  return String(value);
}

export function tapConsole(target: TappableConsole, sink: LogSink): void {
  let insideSink = false;
  for (const level of LEVELS) {
    const original = target[level].bind(target);
    target[level] = (...args: unknown[]) => {
      original(...args);
      if (insideSink) return;
      insideSink = true;
      try {
        sink(level, args.map(describe).join(' '));
      } catch (error) {
        original('[diagnostics] could not note a log line', error);
      } finally {
        insideSink = false;
      }
    };
  }
}
