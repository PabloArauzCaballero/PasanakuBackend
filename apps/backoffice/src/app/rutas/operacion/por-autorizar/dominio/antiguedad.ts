const HORA = 3_600_000

/** Cuánto lleva esperando un pedido: «hace menos de una hora», «hace 5 horas», «hace 3 días». */
export function haceCuanto(iso: string, ahora = Date.now()): string {
  const horas = Math.floor((ahora - new Date(iso).getTime()) / HORA)
  if (horas < 1) return 'hace menos de una hora'
  if (horas < 24) return `hace ${horas} ${horas === 1 ? 'hora' : 'horas'}`
  const dias = Math.floor(horas / 24)
  return `hace ${dias} ${dias === 1 ? 'día' : 'días'}`
}
