export async function apiError(response, fallback, payload = undefined) {
  let body = payload
  if (body === undefined) {
    try {
      const contentType = response.headers.get('content-type') || ''
      body = contentType.includes('json')
        ? await response.json()
        : { detail: await response.text() }
    } catch {
      body = null
    }
  }

  const detail = typeof body?.detail === 'string'
    ? body.detail
    : typeof body?.message === 'string'
      ? body.message
      : ''
  const requestId = typeof body?.requestId === 'string' ? body.requestId : ''
  const message = detail || `${fallback} (HTTP ${response.status})`
  return new Error(requestId ? `${message} (Request ID: ${requestId})` : message)
}
