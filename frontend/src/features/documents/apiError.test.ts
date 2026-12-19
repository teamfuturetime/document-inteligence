import { describe, expect, it } from 'vitest';
import { APIError, readAPIError } from './apiError';

describe('API error envelopes', () => {
  it.each([401, 409, 422, 500])('preserves the contract for HTTP %s', async (status) => {
    const response = new Response(
      JSON.stringify({
        error: {
          code: 'EXPORT_FAILED',
          message: 'Không xuất được tệp.',
          request_id: 'request-131',
        },
      }),
      { status },
    );
    const error = await readAPIError(response, 'FALLBACK', 'Thử lại thủ công.');
    expect(error).toBeInstanceOf(APIError);
    expect(error).toMatchObject({
      status,
      code: 'EXPORT_FAILED',
      message: 'Không xuất được tệp.',
      requestId: 'request-131',
    });
  });

  it.each(['<html>proxy failure</html>', 'null', '{}', '{"error":{"code":{},"message":42}}'])(
    'uses safe text fallbacks for non-contract responses (%s)',
    async (body) => {
      expect(
        await readAPIError(new Response(body, { status: 502 }), 'EXPORT_FAILED', 'Thử lại.'),
      ).toMatchObject({
        status: 502,
        code: 'EXPORT_FAILED',
        message: 'Thử lại.',
        requestId: undefined,
      });
    },
  );
});
