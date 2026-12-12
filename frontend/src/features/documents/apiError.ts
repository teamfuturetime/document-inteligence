export class APIError extends Error {
  constructor(
    public status: number,
    public code: string,
    message: string,
    public requestId?: string,
  ) {
    super(message);
  }
}

export async function readAPIError(response: Response, code: string, message: string) {
  const payload = await response.json().catch(() => null);
  const error = payload?.error;
  return new APIError(
    response.status,
    typeof error?.code === 'string' ? error.code : code,
    typeof error?.message === 'string' ? error.message : message,
    typeof error?.request_id === 'string' ? error.request_id : undefined,
  );
}
