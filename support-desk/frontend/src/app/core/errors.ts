import { HttpErrorResponse } from '@angular/common/http';
import { Problem } from './models';

/** Turns the backend's problem+json into a readable one-liner for snackbars. */
export function describeError(err: unknown): string {
  if (err instanceof HttpErrorResponse) {
    const p = err.error as Problem | null;
    if (err.status === 0) return 'Cannot reach the API server';
    const fields = p?.errors?.map((e) => `${e.field}: ${e.message}`).join('; ');
    return `${err.status} ${p?.code ?? ''} – ${p?.detail ?? err.message}${fields ? ` (${fields})` : ''}`;
  }
  return String(err);
}
