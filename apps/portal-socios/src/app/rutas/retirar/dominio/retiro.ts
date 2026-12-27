import { aCadenaDelContrato } from '@aportaya/ui/campo-monto/campo-monto'

/**
 * Comparar importes sin punto flotante (regla 91.1.1): «1240.50» → 124050n. Solo acepta la cadena del contrato (dos
 * decimales); cualquier otra cosa es `null`. Nada se suma ni se redondea: solo se compara contra el disponible.
 */
export function aCentavos(monto: string | null | undefined): bigint | null {
  const m = /^(\d+)\.(\d{2})$/.exec(monto ?? '')
  return m ? BigInt(m[1]!) * 100n + BigInt(m[2]!) : null
}

export type ResultadoDeMonto = { contrato: string } | { error: string }

/** Lo escrito → la cadena del contrato, o el motivo por el que no sirve (mayor a cero y hasta el disponible). */
export function validarMonto(escrito: string, disponible: string): ResultadoDeMonto {
  if (!escrito.trim()) return { error: 'Escribí cuánto querés retirar.' }
  const contrato = aCadenaDelContrato(escrito)
  const centavos = aCentavos(contrato)
  if (!contrato || centavos === null) return { error: 'Escribí un monto como 1.240,50.' }
  if (centavos <= 0n) return { error: 'El monto tiene que ser mayor a cero.' }
  const tope = aCentavos(disponible)
  if (tope !== null && centavos > tope) return { error: 'Es más de lo que tenés disponible. Revisá el saldo de arriba.' }
  return { contrato }
}

/** Errores del retiro que vuelven a un campo del formulario (95.3.2). */
export const CAMPO_POR_CODIGO: Partial<Record<string, 'monto' | 'codigo'>> = {
  'AP-CU11-01': 'monto',
  'AP-CU04-04': 'codigo',
}

/** La evidencia ya no sirve (usada, ajena o vencida): hay que pedir un código nuevo. */
export const PIDE_CODIGO_NUEVO = new Set(['AP-CU11-02', 'AP-CU11-07'])

/**
 * El servidor los contesta antes de mirar la clave (interruptor, permiso y cuenta del negocio): si había un retiro en duda,
 * pudo haberse hecho igual y su clave no se suelta.
 */
export const ANTES_DE_LA_CLAVE = new Set(['AP-CU149-01', 'AP-CU149-02', 'AP-CU149-03', 'AP-CU149-06'])

/** 409 AP-CU00-01: la clave está tomada con otro contenido. Casi seguro el retiro ya existe, pero no lo asegura. */
export const YA_REGISTRADO = 'Puede que tu retiro anterior ya haya quedado registrado. Miralo en Billetera antes de repetirlo.'

/** Lo que el servidor cuenta del retiro que ya existe. Lo que no venga o no se entienda queda vacío: la pregunta se hace igual. */
export type RetiroIgual = { pedidoEn: string | null; estado: string | null }

export function retiroIgual(detalle: Record<string, unknown> | undefined): RetiroIgual {
  const texto = (v: unknown): string | null => (typeof v === 'string' ? v : null)
  const pedidoEn = texto(detalle?.['pedidoEn'])
  return { pedidoEn: pedidoEn && !Number.isNaN(Date.parse(pedidoEn)) ? pedidoEn : null, estado: texto(detalle?.['estado']) }
}
