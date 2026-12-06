const currencyFormatter = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' })

export function formatCurrency(value: number): string {
  return currencyFormatter.format(value)
}

/**
 * Formats an ISO date ("2026-01-10") as dd/mm/yyyy without converting time zones,
 * which would shift the day when parsed with `new Date()`.
 */
export function formatDate(isoDate: string): string {
  const [year, month, day] = isoDate.split('-')
  return `${day}/${month}/${year}`
}
