const HORA = 3_600_000

/** Hace cuánto espera algo, en la unidad que sirve para decidir: horas el primer día, días después. */
export function antiguedad(iso: string, ahora = Date.now()): string {
  const horas = Math.max(0, Math.floor((ahora - new Date(iso).getTime()) / HORA))
  if (horas < 1) return 'Hace menos de una hora'
  if (horas < 24) return `Hace ${horas} ${horas === 1 ? 'hora' : 'horas'}`
  const dias = Math.floor(horas / 24)
  return `Hace ${dias} ${dias === 1 ? 'día' : 'días'}`
}
