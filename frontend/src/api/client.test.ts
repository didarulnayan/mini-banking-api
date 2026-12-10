import { ApiError, request, setAccessToken, setUnauthorizedHandler } from './client';

function mockFetch(status: number, body: unknown) {
  const fn = vi.fn().mockResolvedValue(new Response(body === null ? null : JSON.stringify(body), { status }));
  vi.stubGlobal('fetch', fn);
  return fn;
}

afterEach(() => {
  vi.unstubAllGlobals();
  setAccessToken(null);
  setUnauthorizedHandler(null);
});

it('sends the bearer token and JSON body', async () => {
  const fetchFn = mockFetch(200, { ok: true });
  setAccessToken('abc');
  await request('/accounts', { method: 'POST', body: { type: 'SAVINGS' } });
  const [url, init] = fetchFn.mock.calls[0]!;
  expect(url).toBe('/api/v1/accounts');
  expect(init.headers.Authorization).toBe('Bearer abc');
  expect(init.body).toBe('{"type":"SAVINGS"}');
});

it('drops empty query values', async () => {
  const fetchFn = mockFetch(200, {});
  await request('/admin/accounts', { query: { status: 'FROZEN', ownerId: undefined, page: 0, q: '' } });
  expect(fetchFn.mock.calls[0]![0]).toBe('/api/v1/admin/accounts?status=FROZEN&page=0');
});

it('turns a ProblemDetail body into an ApiError with code, field errors and details', async () => {
  mockFetch(422, { status: 422, detail: 'Over the limit', code: 'DAILY_LIMIT_EXCEEDED', timestamp: 'x', remainingToday: 50 });
  const error = (await request('/transfers').catch((e) => e)) as ApiError;
  expect(error).toBeInstanceOf(ApiError);
  expect(error.code).toBe('DAILY_LIMIT_EXCEEDED');
  expect(error.message).toBe('Over the limit');
  expect(error.details).toEqual({ remainingToday: 50 });
});

it('signs out on 401 when a token was sent', async () => {
  mockFetch(401, { code: 'UNAUTHORIZED', detail: 'Expired' });
  const onUnauthorized = vi.fn();
  setAccessToken('old');
  setUnauthorizedHandler(onUnauthorized);
  await request('/accounts').catch(() => undefined);
  expect(onUnauthorized).toHaveBeenCalledOnce();
});

it('reports an unreachable server as NETWORK_ERROR', async () => {
  vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')));
  await expect(request('/accounts')).rejects.toMatchObject({ code: 'NETWORK_ERROR', status: 0 });
});
