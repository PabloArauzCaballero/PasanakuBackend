import type { EntradaSucursal, ListaDeSucursales, Sucursal as SucursalDelContrato } from 'clientes/angular/publicidad'
import type { Plano } from '../../../nucleo/plano'

export type Sucursal = Plano<SucursalDelContrato>
export type Lista = Plano<ListaDeSucursales>
export type Tramo = Sucursal['horario'][number]
export type CampoDeSucursal = 'nombre' | 'direccion' | 'ciudad' | 'referencia' | 'ubicacion' | 'horario'
export const CAMPOS_DE_SUCURSAL: readonly CampoDeSucursal[] = ['nombre', 'direccion', 'ciudad', 'referencia', 'ubicacion', 'horario']
export type Borrador = { nombre: string; direccion: string; ciudad: string; referencia: string; latitud: string; longitud: string; horario: Tramo[] }

/** ISO 8601: 1 = lunes … 7 = domingo. */
export const DIAS = ['Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado', 'Domingo'] as const
const CORTOS = ['Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb', 'Dom'] as const
/** `24:00` es el fin del día en el contrato; el campo de hora del navegador solo llega a 23:59 y lo muestra como 00:00. */
const FIN_DEL_DIA = '24:00'

export const borradorDe = (s: Sucursal | null): Borrador => ({
  nombre: s?.nombre ?? '', direccion: s?.direccion ?? '', ciudad: s?.ciudad ?? '', referencia: s?.referencia ?? '',
  latitud: s?.latitud ?? '', longitud: s?.longitud ?? '', horario: s?.horario ?? [],
})

const COORDENADA = /^-?\d{1,3}(\.\d+)?$/
/** Seis decimales (unos 10 cm) alcanzan y sobran; más, el contrato los rechaza. Se recorta el texto: no es un cálculo. */
export function coordenada(texto: string, tope: number): string | undefined {
  const t = texto.trim().replace(',', '.')
  if (!COORDENADA.test(t) || Math.abs(Number(t)) > tope) return undefined
  return t.replace(/^(-?\d+\.\d{6})\d+$/, '$1')
}

const minutos = (h: string): number => Number(h.slice(0, 2)) * 60 + Number(h.slice(3, 5))

/** El primer problema del horario, dicho con su día; el servidor valida igual (AP-CU161-02). */
export function faltaDelHorario(tramos: readonly Tramo[]): string | undefined {
  for (const [i, nombre] of DIAS.entries()) {
    const delDia = tramos.filter((t) => t.dia === i + 1).sort((a, b) => a.abre.localeCompare(b.abre))
    if (delDia.some((t) => !t.abre || !t.cierra)) return `Completá las horas del ${nombre.toLowerCase()}.`
    if (delDia.some((t) => minutos(t.abre) >= minutos(t.cierra))) return `El ${nombre.toLowerCase()} cierra antes de abrir.`
    if (delDia.some((t, k) => k > 0 && minutos(t.abre) < minutos(delDia[k - 1]!.cierra))) return `El ${nombre.toLowerCase()} tiene horarios que se pisan.`
  }
  return undefined
}

export function faltasDe(b: Borrador): Partial<Record<CampoDeSucursal, string>> {
  const f: Partial<Record<CampoDeSucursal, string>> = {}
  if (b.nombre.trim().length < 2) f.nombre = 'Escribí un nombre que el cliente reconozca, como «Centro».'
  if (b.direccion.trim().length < 5) f.direccion = 'Escribí la calle, el número y la zona.'
  if (b.ciudad.trim().length < 2) f.ciudad = 'Escribí la ciudad.'
  if (!coordenada(b.latitud, 90) || !coordenada(b.longitud, 180)) f.ubicacion = 'Marcá la ubicación: usá «Usar mi ubicación actual» o escribí la latitud y la longitud.'
  const horario = faltaDelHorario(b.horario)
  if (horario) f.horario = horario
  return f
}

export const entradaDe = (b: Borrador): Plano<EntradaSucursal> => ({
  nombre: b.nombre.trim(), direccion: b.direccion.trim(), ciudad: b.ciudad.trim(), referencia: b.referencia.trim() || null,
  latitud: coordenada(b.latitud, 90) ?? '', longitud: coordenada(b.longitud, 180) ?? '', horario: b.horario,
})

export const paraElCampo = (hora: string): string => (hora === FIN_DEL_DIA ? '00:00' : hora)
export const cierreDelContrato = (hora: string): string => (hora === '00:00' ? FIN_DEL_DIA : hora)

/** «Lun a Vie 08:30–12:30 y 14:30–18:30 · Sáb 09:00–13:00»: los días seguidos con las mismas horas van juntos. */
export function resumenDelHorario(tramos: readonly Tramo[]): string {
  if (tramos.length === 0) return 'Horario a consultar'
  const horas = DIAS.map((_, i) => tramos.filter((t) => t.dia === i + 1).map((t) => `${t.abre}–${t.cierra}`).sort().join(' y '))
  const grupos: { desde: number; hasta: number; texto: string }[] = []
  horas.forEach((texto, i) => {
    const ultimo = grupos.at(-1)
    if (!texto) return
    if (ultimo && ultimo.hasta === i - 1 && ultimo.texto === texto) ultimo.hasta = i
    else grupos.push({ desde: i, hasta: i, texto })
  })
  return grupos.map((g) => `${g.desde === g.hasta ? CORTOS[g.desde] : `${CORTOS[g.desde]} a ${CORTOS[g.hasta]}`} ${g.texto}`).join(' · ')
}

/** El punto en un mapa público, para que la persona compruebe que quedó bien marcado. */
export const enElMapa = (latitud: string, longitud: string): string =>
  `https://www.openstreetmap.org/?mlat=${encodeURIComponent(latitud)}&mlon=${encodeURIComponent(longitud)}#map=18/${encodeURIComponent(latitud)}/${encodeURIComponent(longitud)}`
