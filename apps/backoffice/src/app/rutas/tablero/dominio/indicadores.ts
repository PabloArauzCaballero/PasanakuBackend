import { httpResource } from '@angular/common/http'
import { inject, type Signal } from '@angular/core'
import type { FormaDeTarjeta, Indicador, SalidaTablero } from 'clientes/angular/auditoria'
import { GATEWAY } from '../../../nucleo/gateway'
import { EMBUDO, type Esperado } from './catalogo-de-tableros'
import { diferencia, variacion } from './con-signo'
import { evolucion, PERIODOS_ANTERIORES, type Evolucion } from './evolucion'

/**
 * Tableros por rol · el contrato de CU-98 (`publicarTablero`, `GET /indicadores`, auditoria.yaml), con los tipos del
 * cliente generado.
 * Los valores llegan como CADENA decimal: pasarlos a `number` los volvería un doble en el navegador y el número del
 * tablero dejaría de ser el de la tabla. El servidor ya filtra las familias por permiso (TABLERO_FINANCIERO_VER,
 * TABLERO_COMERCIAL_VER, TABLERO_SISTEMAS_VER); acá solo se ordena lo que llegó.
 */
/** Del cliente generado desde auditoria.yaml: si el contrato cambia, esto deja de compilar en vez de divergir. */
export type IndicadorPublicado = Indicador
export type { SalidaTablero }

export type Granularidad = 'dia' | 'mes' | 'anio'

export { EMBUDO, ESPERADOS_COMERCIAL, ESPERADOS_FINANCIERO, ESPERADOS_SISTEMAS, type Esperado } from './catalogo-de-tableros'

/**
 * El período que el tablero abre por omisión: el último CERRADO de esa granularidad (ayer, el mes pasado, el año
 * pasado). El día de hoy, el mes y el año en curso todavía no tienen valor guardado (ambigüedad A7 del trabajo).
 */
export function periodoCerrado(hoy: Date, granularidad: Granularidad): string {
  const anio = hoy.getFullYear()
  const mes = hoy.getMonth()
  if (granularidad === 'anio') return String(anio - 1)
  if (granularidad === 'mes') {
    const d = new Date(anio, mes - 1, 1)
    return `${d.getFullYear()}-${dos(d.getMonth() + 1)}`
  }
  const ayer = new Date(anio, mes, hoy.getDate() - 1)
  return `${ayer.getFullYear()}-${dos(ayer.getMonth() + 1)}-${dos(ayer.getDate())}`
}

function dos(n: number): string {
  return String(n).padStart(2, '0')
}

/** Lo que una tarjeta muestra. `estado` decide la rama; nunca hay un número inventado. */
export type Tarjeta = {
  codigo: string
  nombre: string
  grupo: string
  estado: 'valor' | 'suprimido' | 'sinDatos' | 'sinPermiso'
  /** Cómo la eligió quien armó el tablero. Sin elegir, la cifra con su línea. */
  forma?: `${FormaDeTarjeta}`
  valor?: string
  /** Código ISO de la moneda cuando el indicador es dinero (la unidad es la moneda). */
  moneda?: string
  /** El valor ya con su unidad para lo que no es dinero: «23,33 %», «4,5 días», «2,10 veces», «12». */
  texto?: string
  variacion?: string
  casos?: number
  minimoCasos?: number
  /** Por qué se ocultó un valor que sí existe. */
  oculto?: MotivoOculto
  /** Por qué no hay valor, si el servicio dueño lo dijo. */
  motivo?: MotivoSinValor
  evolucion?: Evolucion
  /** El dueño recalculó el período después de publicarlo. */
  corregido?: boolean
  diferencia?: 'falta' | 'sobra' | 'cuadra' | 'negativo'
}

export type MotivoOculto = `${NonNullable<IndicadorPublicado['motivoOculto']>}`
export type MotivoSinValor = NonNullable<SalidaTablero['sinValor']>[number]['motivo']

const MONEDAS = new Set(['BOB', 'USD'])

export function tarjetas(salida: SalidaTablero | undefined, esperados: readonly Esperado[]): Tarjeta[] {
  const motivos = new Map((salida?.sinValor ?? []).map((s) => [s.codigo, s]))
  return esperados.flatMap((e) => {
    // Un importe trae una entrada por moneda: una tarjeta cada una, nunca una suma.
    const suyos = (salida?.indicadores ?? []).filter((i) => i.codigo === e.codigo && (!e.soloSiHay || /[1-9]/.test(i.valor ?? '')))
    if (!suyos.length && e.soloSiHay) return []
    if (!suyos.length) return [{ codigo: e.codigo, nombre: e.nombre, grupo: e.grupo, estado: 'sinDatos' as const, motivo: motivos.get(e.codigo)?.motivo, corregido: motivos.get(e.codigo)?.corregido || undefined }]
    return suyos.map((i) => tarjeta(i, e, salida!.periodo))
  })
}

function tarjeta(i: IndicadorPublicado, e: Esperado, periodo: string): Tarjeta {
  if (i.suprimidoPorPrivacidad || i.valor === undefined) {
    return {
      codigo: e.codigo,
      nombre: e.nombre,
      grupo: e.grupo,
      estado: 'suprimido',
      minimoCasos: i.minimoCasos,
      oculto: i.motivoOculto ?? 'POCAS_PERSONAS',
      moneda: MONEDAS.has(i.unidad) ? i.unidad : undefined,
    }
  }
  const suEvolucion = evolucion(i, periodo)
  const esDinero = MONEDAS.has(i.unidad)
  const exacto = esDinero ? montoExacto(i.valor) : undefined
  return {
    codigo: e.codigo,
    nombre: e.nombre,
    grupo: e.grupo,
    estado: 'valor',
    valor: exacto ?? i.valor,
    // `ap-monto` exige dos decimales; si el valor trae decimales significativos de mas, no se redondea en silencio
    // (regla 91): se muestra como texto con la moneda al lado.
    moneda: exacto ? i.unidad : undefined,
    texto: exacto ? undefined : esDinero ? `${decimal(i.valor)} ${i.unidad}` : conUnidad(i.valor, i.unidad),
    variacion: variacion(i, suEvolucion, periodo),
    casos: i.casos,
    evolucion: suEvolucion,
    corregido: i.corregido || undefined,
    diferencia: diferencia(i),
  }
}

/**
 * `indicador_kpi.valor` es NUMERIC(16,4): un importe llega como «1500.0000». El esquema `Dinero` de `ap-monto` pide
 * exactamente dos decimales. Se recortan SOLO ceros; si sobra un decimal distinto de cero, no hay importe exacto.
 */
export function montoExacto(valor: string): string | undefined {
  const m = /^(-?\d+)(?:\.(\d{0,2})(\d*))?$/.exec(valor)
  if (!m) return undefined
  const [, entero, dos = '', resto = ''] = m
  if (/[1-9]/.test(resto)) return undefined
  return `${entero}.${dos.padEnd(2, '0')}`
}

/** Un valor como se lee fuera de una tarjeta: «Bs 1.500,00», «USD 20,00», «23,33 %». */
export function textoDelValor(valor: string, unidad: string): string {
  if (!MONEDAS.has(unidad)) return conUnidad(valor, unidad)
  const [entero, centavos] = (montoExacto(valor) ?? valor).replace('-', '').split('.')
  return `${valor.startsWith('-') ? '-' : ''}${unidad === 'BOB' ? 'Bs' : unidad} ${decimal(entero!)}${centavos ? `,${centavos}` : ''}`
}

/** Decimal con coma de Bolivia, sin pasar por `number` para no perder exactitud. */
export function decimal(valor: string): string {
  const [entero, fraccion] = valor.split('.')
  const conMiles = entero!.replace(/\B(?=(\d{3})+(?!\d))/g, '.')
  if (!fraccion) return conMiles
  const recortada = fraccion.replace(/0+$/, '')
  return recortada ? `${conMiles},${recortada}` : conMiles
}

export function conUnidad(valor: string, unidad: string): string {
  const n = decimal(valor)
  switch (unidad) {
    case 'PORCENTAJE':
      return `${n} %`
    case 'DIAS':
      return n === '1' ? '1 día' : `${n} días`
    case 'VECES':
      return n === '1' ? '1 vez' : `${n} veces`
    case 'HORAS':
      return n === '1' ? '1 hora' : `${n} horas`
    case 'MILISEGUNDOS':
      return `${n} ms`
    default:
      return n
  }
}

/** «12,5 % más que el período anterior» / «sin comparación»: qué pasó, no una flecha. */
export function variacionEnPalabras(variacion: string | null | undefined): string {
  // El contrato dice «ausente», pero el backend real serializa `null` (Jackson escribe los opcionales vacíos): los dos son «sin comparación».
  if (variacion == null) return 'Sin comparación con el período anterior'
  const negativa = variacion.startsWith('-')
  const absoluta = decimal(negativa ? variacion.slice(1) : variacion)
  if (/^0*(\.0*)?$/.test(negativa ? variacion.slice(1) : variacion)) return 'Igual que el período anterior'
  return `${absoluta} % ${negativa ? 'menos' : 'más'} que el período anterior`
}

/** Los pasos del embudo con su ancho relativo al primero (0-100). El texto del número va siempre al lado. */
export function embudo(salida: SalidaTablero | undefined): { nombre: string; texto: string; ancho: number }[] {
  const porCodigo = new Map((salida?.indicadores ?? []).map((i) => [i.codigo, i]))
  const valores = EMBUDO.map((p) => {
    const i = porCodigo.get(p.codigo)
    return i && !i.suprimidoPorPrivacidad && i.valor !== undefined ? i.valor : undefined
  })
  const base = valores[0] !== undefined ? Number(valores[0]) : 0
  return EMBUDO.map((p, k) => {
    const v = valores[k]
    if (v === undefined) return { nombre: p.nombre, texto: 'Sin datos', ancho: 0 }
    // Para el ANCHO de la barra un conteo entero cabe sin pérdida en `number`; el texto sigue saliendo de la cadena.
    const ancho = base > 0 ? Math.min(100, Math.round((Number(v) / base) * 100)) : 0
    return { nombre: p.nombre, texto: decimal(v), ancho }
  })
}

/** El tablero del período, una consulta; el servidor devuelve solo las familias del permiso de quien pregunta. */
export function recursoTablero(periodo: Signal<string>) {
  const gateway = inject(GATEWAY)
  return httpResource<SalidaTablero>(() => ({
    url: `${gateway}/indicadores`,
    params: { periodo: periodo(), dimension: 'GLOBAL', periodosDeSerie: PERIODOS_ANTERIORES },
  }))
}
