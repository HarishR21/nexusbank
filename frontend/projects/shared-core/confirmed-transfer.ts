import { Instruction, TransfersService } from '@nb/api';
import { ReplaySubject, share } from 'rxjs';

// Call once after review. A changed instruction needs fresh confirmation.
export function confirmTransfer(client: TransfersService, input: Instruction) {
  const key = crypto.randomUUID();
  const instruction = Object.freeze({ ...input });
  const attempt = () =>
    client.submitTransfer(key, instruction).pipe(
      share({
        connector: () => new ReplaySubject(1),
        resetOnError: false,
        resetOnComplete: false,
        resetOnRefCountZero: false,
      }),
    );
  return { submission: attempt(), retryAfterReconciliation: attempt };
}
