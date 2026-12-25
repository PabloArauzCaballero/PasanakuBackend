# Instructions

- Following Playwright test failed.
- Explain why, be concise, respect Playwright best practices.
- Provide a snippet of code with the fix, if possible.

# Test info

- Name: f4-limites.aceptacion.e2e.ts >> F4 · límites de la admisión >> respuesta perdida: B no la reenvía a ciegas, verifica, y el reintento con la MISMA clave no duplica
- Location: e2e/aceptacion/f4-limites.aceptacion.e2e.ts:79:7

# Error details

```
Test timeout of 90000ms exceeded.
```

```
Error: locator.check: Target page, context or browser has been closed
Call log:
  - waiting for getByLabel('Rechazar', { exact: true })

```

# Page snapshot

```yaml
- generic [ref=e4]:
  - complementary [ref=e5]:
    - link "AportaYa Backoffice · ir al inicio" [ref=e6] [cursor=pointer]:
      - /url: /tablero
      - generic [ref=e15]:
        - strong [ref=e16]: AportaYa
        - generic [ref=e17]: Backoffice
    - navigation "Secciones del backoffice" [ref=e18]:
      - list [ref=e20]:
        - listitem [ref=e21]:
          - link "Operación" [ref=e22] [cursor=pointer]:
            - /url: /admisiones
          - list "Pantallas de Operación" [ref=e27]:
            - listitem [ref=e28]:
              - generic "Grupos y admisiones" [ref=e29]
              - list "Grupos y admisiones" [ref=e34]:
                - listitem [ref=e35]:
                  - link "Admisiones a grupos" [ref=e36] [cursor=pointer]:
                    - /url: /admisiones
                - listitem [ref=e41]:
                  - link "Grupos" [ref=e42] [cursor=pointer]:
                    - /url: /grupos
    - button "Salir" [ref=e47] [cursor=pointer]
  - banner [ref=e51]:
    - navigation "Migas de pan" [ref=e53]:
      - list [ref=e54]:
        - listitem [ref=e55]:
          - link "Operación" [ref=e56] [cursor=pointer]:
            - /url: /admisiones
        - listitem [ref=e60]:
          - generic [ref=e61]: Solicitud de ingreso
    - generic [ref=e63]:
      - combobox "Buscar en el backoffice" [ref=e67]
      - generic [aria-hidden] [ref=e68]: ⌘K
    - button "Avisos del sistema" [ref=e70] [cursor=pointer]
    - 'button "Cuenta: Administración de plataforma" [ref=e75] [cursor=pointer]':
      - generic [aria-hidden] [ref=e76]: AD
      - generic [ref=e77]: Administración de plataforma
  - main [ref=e81]:
    - generic [ref=e83]:
      - generic [ref=e87]:
        - heading "Solicitud de ingreso a un grupo" [level=1] [ref=e88]
        - paragraph [ref=e89]: "Resolver, con motivo y a tu nombre, si una persona entra a un grupo. El administrador propone y el algoritmo solo recomienda: la decisión final es de backoffice."
      - link "Volver a las solicitudes" [ref=e90] [cursor=pointer]:
        - /url: /admisiones
      - status "Cargando el expediente de la solicitud" [ref=e95]
```

# Test source

```ts
  1  | import { expect, type Page } from '@playwright/test'
  2  | import type { ClienteApi, DecisionApi } from './api'
  3  | import type { Mundo } from './escenario'
  4  | import { irA } from './escenario'
  5  | 
  6  | export type Clientes = { organizador: ClienteApi; a: ClienteApi; a2: ClienteApi; b: ClienteApi; b2: ClienteApi; sinPermiso: ClienteApi }
  7  | export type Solicitud = { grupoId: string; invitacionId: string; token: string; solicitudId: string; propuesta: DecisionApi | null }
  8  | 
  9  | /** Camino previo común a F2/F3/F4: el organizador invita a A, A canjea (pide ingreso) y, si se pide, el organizador propone. */
  10 | export async function prepararSolicitud(
  11 |   api: Clientes,
  12 |   mundo: Mundo,
  13 |   propone: { decision: 'ACEPTAR' | 'RECHAZAR'; motivo: string } | null,
  14 | ): Promise<Solicitud> {
  15 |   const inv = await api.organizador.invitar(mundo.grupoId, mundo.participante.telefono)
  16 |   expect(inv.estado, `invitar: ${inv.texto.slice(0, 200)}`).toBe(201)
  17 |   const canje = await api.a.canjear(mundo.grupoId, inv.cuerpo.invitacionId, inv.cuerpo.token)
  18 |   expect(canje.estado, `canjear: ${canje.texto.slice(0, 200)}`).toBe(200)
  19 |   expect(canje.cuerpo.estado).toBe('PENDIENTE_BACKOFFICE')
  20 |   let propuesta: DecisionApi | null = null
  21 |   if (propone) {
  22 |     const p = await api.organizador.proponer(canje.cuerpo.solicitudId, propone.decision, propone.motivo, 0)
  23 |     expect(p.estado, `proponer: ${p.texto.slice(0, 200)}`).toBe(200)
  24 |     propuesta = p.cuerpo
  25 |   }
  26 |   return { grupoId: mundo.grupoId, invitacionId: inv.cuerpo.invitacionId, token: inv.cuerpo.token, solicitudId: canje.cuerpo.solicitudId, propuesta }
  27 | }
  28 | 
  29 | /** Desde cualquier pantalla del backoffice: «Solicitudes de ingreso» → pegar el identificador → «Abrir solicitud». */
  30 | export async function abrirExpediente(page: Page, solicitudId: string): Promise<void> {
  31 |   await irA(page, '/admisiones')
  32 |   await expect(page.getByRole('heading', { name: 'Abrir una solicitud' })).toBeVisible()
  33 |   await page.getByLabel(/Identificador de la solicitud/).fill(solicitudId)
  34 |   await page.getByRole('button', { name: 'Abrir solicitud' }).click()
  35 |   await expect(page).toHaveURL(new RegExp(`/admisiones/${solicitudId}$`))
  36 | }
  37 | 
  38 | /** Completa el formulario de resolución (sin enviarlo). */
  39 | export async function llenarResolucion(page: Page, decision: 'Aceptar' | 'Rechazar', motivo: string): Promise<void> {
> 40 |   await page.getByLabel(decision, { exact: true }).check({ force: true })
     |                                                    ^ Error: locator.check: Target page, context or browser has been closed
  41 |   await page.getByLabel(/Motivo de la resolución/).fill(motivo)
  42 | }
  43 | 
  44 | export const resolver = (page: Page) => page.getByRole('button', { name: 'Resolver solicitud' })
  45 | 
  46 | export function unica<T>(xs: T[], que: string): T {
  47 |   expect(xs, que).toHaveLength(1)
  48 |   return xs[0] as T
  49 | }
  50 | 
```