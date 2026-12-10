# Instructions

- Following Playwright test failed.
- Explain why, be concise, respect Playwright best practices.
- Provide a snippet of code with the fix, if possible.

# Test info

- Name: f4-limites.aceptacion.e2e.ts >> F4 · límites de la admisión >> un operador sin permiso sobre admisiones no ve la sección ni puede abrirla; el servidor también lo rechaza (403)
- Location: e2e/aceptacion/f4-limites.aceptacion.e2e.ts:11:7

# Error details

```
Error: axe en F4/b-sin-permiso-vuelve-al-tablero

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
    - navigation "Secciones del backoffice" [ref=e18]
    - button "Salir" [ref=e19] [cursor=pointer]
  - banner [ref=e23]:
    - generic [ref=e24]:
      - paragraph [ref=e25]: Tablero
      - button "Sobre esta pantalla" [ref=e27] [cursor=pointer]
    - generic [ref=e32]:
      - combobox "Buscar en el backoffice" [ref=e36]
      - generic [aria-hidden] [ref=e37]: ⌘K
    - button "Cómo funciona esta pantalla" [ref=e40] [cursor=pointer]
    - button "Avisos del sistema" [ref=e46] [cursor=pointer]
    - button "Soporte" [ref=e51] [cursor=pointer]:
      - generic [aria-hidden] [ref=e52]: S
  - main [ref=e57]:
    - generic [ref=e59]:
      - generic [ref=e63]:
        - heading "Tablero" [level=1] [ref=e64]
        - paragraph [ref=e65]: Qué requiere tu acción hoy, según tu rol, y a qué sección podés entrar.
      - region [ref=e66]:
        - heading "Requiere tu acción" [level=2] [ref=e68]
        - paragraph [ref=e72]: Miramos la primera fila de cada bandeja que tu rol puede atender. Decimos si hay algo pendiente; la cantidad la ves en la bandeja.
        - status [ref=e73]: Tu rol no atiende ninguna bandeja con pendientes. Usá los accesos de abajo para entrar a tu sección.
      - region [ref=e74]:
        - heading "Monitoreo" [level=2] [ref=e75]
        - paragraph [ref=e79]: Indicadores de la plataforma. Solo mostramos los que un servicio publica; el resto lo decimos.
        - list [ref=e80]:
          - listitem [ref=e81]:
            - heading "Salud de integraciones" [level=3] [ref=e82]
            - generic [ref=e86]: Indicador no disponible
            - paragraph [ref=e89]: Todavía no se registra el estado de los proveedores externos; cuando se registre, aparece acá.
          - listitem [ref=e90]:
            - heading "Conciliación del día" [level=3] [ref=e91]
            - generic [ref=e95]: Indicador no disponible
            - paragraph [ref=e98]: "No hay proyección de la conciliación diaria: el resultado se ve en la bandeja de operación."
      - region [ref=e99]:
        - heading "Accesos" [level=2] [ref=e100]
        - list [ref=e104]:
          - listitem [ref=e105]:
            - link "Operación Billetera, cobranza, entregas y cierre." [ref=e106] [cursor=pointer]:
              - /url: /operacion
              - generic [ref=e107]: Operación
              - generic [ref=e111]: Billetera, cobranza, entregas y cierre.
          - listitem [ref=e112]:
            - link "Arquitectura y estado Nivel de criticidad y réplicas por servicio." [ref=e113] [cursor=pointer]:
              - /url: /operacion/estado
              - generic [ref=e114]: Arquitectura y estado
              - generic [ref=e118]: Nivel de criticidad y réplicas por servicio.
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
     |                                                                                                   ^ Error: axe en F4/b-sin-permiso-vuelve-al-tablero
  57 |   return todas
  58 | }
  59 | 
```