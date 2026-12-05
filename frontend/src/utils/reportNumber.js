export function parseNumber(value) {
  if (typeof value === 'string' && /^https?:\/\//i.test(value.trim())) {
    try {
      const url = new URL(value.trim())
      if (url.pathname !== '/verify' || url.searchParams.getAll('reportNo').length !== 1) return ''
      value = url.searchParams.get('reportNo')
    } catch { return '' }
  }
  const text = typeof value === 'string' ? value.trim().toUpperCase() : ''
  return /^RP\d{14}$/.test(text) ? text : ''
}
