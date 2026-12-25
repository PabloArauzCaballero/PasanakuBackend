/**
 * Regla del cliente de `aportaya.chat.v1` (protocolo/tiempo-real-v1.md, «evento»):
 * aplicar si `version == local + 1`; si `version > local + 1`, pedir el hueco por REST;
 * si `version <= local`, descartar. La clave es (conversación, versión): un evento repetido
 * —por reanudar, por un reintento o por el fan-out— nunca se aplica dos veces.
 */
export type Decision = 'APLICAR' | 'HUECO' | 'DESCARTAR'

export class RegistroDeVersiones {
  private readonly locales = new Map<string, number>()

  /** La versión que ya tiene la vista (la de `Conversacion.ultimaVersion` al cargar, o la última aplicada). */
  conocer(conversacionId: string, version: number): void {
    const actual = this.locales.get(conversacionId) ?? 0
    if (version > actual) this.locales.set(conversacionId, version)
  }

  /** Si la conversación ya tiene una versión registrada (cargada o aplicada). */
  conoce(conversacionId: string): boolean {
    return this.locales.has(conversacionId)
  }

  local(conversacionId: string): number {
    return this.locales.get(conversacionId) ?? 0
  }

  decidir(conversacionId: string, version: number): Decision {
    const local = this.local(conversacionId)
    if (version <= local) return 'DESCARTAR'
    return version === local + 1 ? 'APLICAR' : 'HUECO'
  }

  aplicado(conversacionId: string, version: number): void {
    this.conocer(conversacionId, version)
  }

  /** Lo que va en el marco `autenticar.reanudar`: como mucho 200 conversaciones (AP-CU153-04). */
  paraReanudar(maximo = 200): { conversacionId: string; version: number }[] {
    return [...this.locales.entries()].slice(0, maximo).map(([conversacionId, version]) => ({ conversacionId, version }))
  }
}
