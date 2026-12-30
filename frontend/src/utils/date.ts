export function toLocalDateStr(date: Date): string {
  const y = date.getFullYear()
  const m = String(date.getMonth() + 1).padStart(2, '0')
  const d = String(date.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

export function todayDateStr(): string {
  return toLocalDateStr(new Date())
}

export function addDaysDateStr(offsetDays: number): string {
  const base = new Date()
  base.setHours(0, 0, 0, 0)
  base.setDate(base.getDate() + offsetDays)
  return toLocalDateStr(base)
}

export function formatShortDate(dateStr?: string | null): string {
  if (!dateStr) return ''
  return dateStr.length >= 10 ? dateStr.slice(5, 10) : dateStr
}

export function formatDaysRemaining(daysRemaining: number): string {
  if (daysRemaining < 0) return `过期 ${Math.abs(daysRemaining)} 天`
  if (daysRemaining === 0) return '今天到期'
  return `剩 ${daysRemaining} 天`
}

export function formatDateTime(iso?: string | null): string {
  if (!iso) return ''
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return iso
  const mm = String(d.getMonth() + 1).padStart(2, '0')
  const dd = String(d.getDate()).padStart(2, '0')
  const hh = String(d.getHours()).padStart(2, '0')
  const min = String(d.getMinutes()).padStart(2, '0')
  return `${mm}-${dd} ${hh}:${min}`
}
