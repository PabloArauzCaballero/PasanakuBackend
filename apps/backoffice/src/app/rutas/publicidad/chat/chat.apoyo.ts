import { HttpTestingController } from '@angular/common/http/testing'
import { boton, esperar, GW } from '../publicidad.apoyo'
import type { DenunciaParaModerar } from '../dominio/cu158-denuncias-chat'

/** Filas SINTÉTICAS con la forma exacta de `conversaciones.yaml` (`DenunciaParaModerar`), para las pruebas. */
export const mensaje = (n: number, texto: string, extra: Record<string, unknown> = {}) => ({
  mensajeId: `00000000-0000-4000-8000-00000000000${n}`,
  conversacionId: '00000000-0000-4000-8000-0000000000c1',
  secuencia: n,
  version: 1,
  lado: n % 2 ? 'CLIENTE' : 'SOCIO',
  esMio: false,
  tipo: 'TEXTO',
  texto,
  estado: 'EN_REVISION',
  reacciones: [],
  enviadoEn: `2026-12-05T12:0${n}:00Z`,
  ...extra,
})

export const denuncia = (n = 1, p: Partial<DenunciaParaModerar> & { estado?: string; motivo?: string } = {}): DenunciaParaModerar => {
  const { estado, motivo, ...resto } = p
  return {
    denuncia: { denunciaId: `00000000-0000-4000-8000-0000000000d${n}`, mensajeId: mensaje(2, '').mensajeId, motivo: motivo ?? 'SPAM', estado: estado ?? 'ABIERTA', creadaEn: '2026-12-05T13:00:00Z' },
    detalle: 'Me escribe todo el tiempo con la misma oferta',
    mensaje: mensaje(2, 'Comprá ya, oferta sintética única'),
    contexto: [mensaje(1, 'Hola, ¿tienen disponible?', { estado: 'VISIBLE' }), mensaje(3, 'Respondeme por favor', { estado: 'VISIBLE' })],
    ...resto,
  } as unknown as DenunciaParaModerar
}

export const LISTA = `${GW}/conversaciones/denuncias`
export const lote = (http: HttpTestingController, estado: string, cursor?: string) =>
  http.expectOne((r) => r.method === 'GET' && r.url === LISTA && r.params.get('estado') === estado && r.params.get('limite') === '20' && (cursor ? r.params.get('cursor') === cursor : !r.params.has('cursor')))

export const pagina = (elementos: DenunciaParaModerar[], proximoCursor?: string) => ({ elementos, ...(proximoCursor ? { proximoCursor } : {}) })
export const RESOLUCION = (n: number) => `${GW}/conversaciones/denuncias/00000000-0000-4000-8000-0000000000d${n}/resolucion`

export function escribirMotivo(valor: string): void {
  const area = document.querySelector('ap-dialogo-de-resolucion textarea') as HTMLTextAreaElement
  area.value = valor
  area.dispatchEvent(new Event('input'))
}

export async function abrirFicha(f: Parameters<typeof esperar>[0], motivo = 'spam'): Promise<void> {
  boton(f.nativeElement, new RegExp(`Revisar la denuncia por ${motivo}`, 'i'))!.click()
  await esperar(f)
}
export async function decidir(f: Parameters<typeof esperar>[0], accion: string): Promise<void> {
  boton(document.querySelector('ap-ficha-de-denuncia')!, accion)!.click()
  await esperar(f)
}
export async function confirmar(f: Parameters<typeof esperar>[0], accion: string): Promise<void> {
  boton(document.querySelector('ap-dialogo-de-resolucion')!, accion)!.click()
  await esperar(f)
}

