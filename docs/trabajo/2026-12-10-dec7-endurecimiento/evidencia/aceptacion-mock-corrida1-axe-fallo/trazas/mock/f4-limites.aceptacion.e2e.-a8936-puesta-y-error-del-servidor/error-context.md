# Instructions

- Following Playwright test failed.
- Explain why, be concise, respect Playwright best practices.
- Provide a snippet of code with the fix, if possible.

# Test info

- Name: f4-limites.aceptacion.e2e.ts >> F4 · límites de la admisión >> estados de la pantalla: cargando, vacío (sin propuesta) y error del servidor
- Location: e2e/aceptacion/f4-limites.aceptacion.e2e.ts:145:7

# Error details

```
Error: axe en F4/b-expediente-cargando

expect(received).toEqual(expected) // deep equality

- Expected  - 1
+ Received  + 4

- Array []
+ Array [
+   "button-name",
+   "button-name",
+ ]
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
    - button "Administración de plataforma" [ref=e75] [cursor=pointer]:
      - generic [aria-hidden] [ref=e76]: AD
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
  2  | import { appendFileSync, mkdirSync, readFileSync } from 'node:fs'
  3  | import path from 'node:path'
  4  | import { CAPTURAS, EVIDENCIA, MODO, TEMAS, VIEWPORTS, type Tema, type Viewport } from './entorno'
  5  | 
  6  | /**
  7  |  * Capturas por viewport (móvil/tablet/escritorio) y tema (claro/oscuro) de UN estado, con:
  8  |  *  - desborde horizontal medido (hace fallar la prueba: es un defecto visible);
  9  |  *  - axe-core completo (WCAG 2.0/2.1/2.2 A y AA + mejores prácticas) registrado en `axe-<modo>.jsonl`. Las violaciones NO hacen fallar la
  10 |  *    prueba funcional (son defectos de `src/` que se reportan al agente de frontend); `AXE_ESTRICTO=1` las convierte en fallo.
  11 |  */
  12 | const AXE = readFileSync(require.resolve('axe-core/axe.min.js'), 'utf8')
  13 | mkdirSync(CAPTURAS, { recursive: true })
  14 | const INFORME_AXE = path.join(EVIDENCIA, `axe-${MODO}.jsonl`)
  15 | const INDICE = path.join(EVIDENCIA, `capturas-${MODO}.jsonl`)
  16 | 
  17 | type Nodo = { destino: string; resumen: string; html: string }
  18 | export type Violacion = { regla: string; impacto: string | null; ayuda: string; nodos: Nodo[] }
  19 | 
  20 | export async function auditarAxe(page: Page): Promise<Violacion[]> {
  21 |   await page.evaluate(AXE)
  22 |   return page.evaluate(async () => {
  23 |     // eslint-disable-next-line @typescript-eslint/no-explicit-any
  24 |     const r = await (window as any).axe.run(document, { runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'] } })
  25 |     // eslint-disable-next-line @typescript-eslint/no-explicit-any
  26 |     return r.violations.map((v: any) => ({
  27 |       regla: v.id,
  28 |       impacto: v.impact,
  29 |       ayuda: v.help,
  30 |       // eslint-disable-next-line @typescript-eslint/no-explicit-any
  31 |       nodos: v.nodes.slice(0, 4).map((n: any) => ({ destino: String(n.target), resumen: String(n.failureSummary ?? '').split('\n').slice(0, 3).join(' | '), html: String(n.html).slice(0, 140) })),
  32 |     }))
  33 |   })
  34 | }
  35 | 
  36 | /** Una captura por viewport y tema del estado `nombre` del flujo `flujo`. Devuelve las violaciones de axe halladas. */
  37 | export async function capturarEstado(page: Page, flujo: string, nombre: string, opciones: { viewports?: Viewport[]; temas?: readonly Tema[]; ruta?: string } = {}): Promise<Violacion[]> {
  38 |   const todas: Violacion[] = []
  39 |   for (const vp of opciones.viewports ?? (Object.keys(VIEWPORTS) as Viewport[])) {
  40 |     for (const tema of opciones.temas ?? TEMAS) {
  41 |       await page.setViewportSize(VIEWPORTS[vp])
  42 |       await page.emulateMedia({ colorScheme: tema })
  43 |       await page.evaluate((t) => document.documentElement.setAttribute('data-theme', t), tema)
  44 |       await page.addStyleTag({ content: '*,*::before,*::after{transition:none !important;animation:none !important}' })
  45 |       await page.evaluate(() => document.fonts.ready)
  46 |       const archivo = `${flujo}-${nombre}-${vp}-${tema}.png`
  47 |       await page.screenshot({ path: path.join(CAPTURAS, archivo), fullPage: true })
  48 |       const desborde = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
  49 |       const violaciones = await auditarAxe(page)
  50 |       appendFileSync(INDICE, JSON.stringify({ archivo, url: page.url().replace(/#.*$/, ''), desborde, axe: violaciones.length }) + '\n')
  51 |       if (violaciones.length > 0) appendFileSync(INFORME_AXE, JSON.stringify({ archivo, violaciones }) + '\n')
  52 |       todas.push(...violaciones)
  53 |       expect(desborde, `${flujo}/${nombre} ${vp} ${tema}: la página no desplaza en horizontal`).toBeLessThanOrEqual(0)
  54 |     }
  55 |   }
> 56 |   if (process.env['AXE_ESTRICTO']) expect(todas.map((v) => v.regla), `axe en ${flujo}/${nombre}`).toEqual([])
     |                                                                                                   ^ Error: axe en F4/b-expediente-cargando
  57 |   return todas
  58 | }
  59 | 
```