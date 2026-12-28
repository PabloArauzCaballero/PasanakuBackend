import { RenderMode, ServerRoute } from '@angular/ssr'

/**
 * **Estático por omisión** (ADR-041). Solo las rutas que dependen de un servicio en
 * vivo van en servidor, y `rutas-de-servidor.spec.ts` enumera cuáles.
 *
 * `docs/planes/14` F9.3 pide seis rutas `Server`: `verificar/:codigo`,
 * `publico/grupos/:codigo`, `publico/sorteos/:id`, `tarifas`,
 * `contrato-de-adhesion` y `legal/estado-regulatorio`. **Acá van cinco**, y la
 * diferencia está documentada (también en `docs/planes/informes/carril-W.md`):
 *
 * - `contrato-de-adhesion` y `legal/estado-regulatorio` NO tienen hoy un contrato
 *   público de lectura en `servicios/cumplimiento` (se buscó en
 *   `openapi/cumplimiento.yaml`: no existe un `GET` de `documento_publicado` ni de
 *   `licencia_regulatoria` sin sesión). Publicarlas como `Server` contra un
 *   endpoint que no existe habría significado inventar la respuesta — se prefirió
 *   `Prerender` con contenido versionado y la nota del hueco dentro de cada página.
 * - En cambio se agrega `plazos` (CU-59), que **ya** estaba servida por F0-W antes
 *   de este carril y depende de un servicio en vivo (`/grupos/calendario/calcular`):
 *   quitarla de `Server` la habría roto.
 *
 * Con esos dos cambios, el conteo real es cinco, no seis — no por descuido, por un
 * contrato de backend que todavía no existe.
 */
export const serverRoutes: ServerRoute[] = [
  { path: 'plazos', renderMode: RenderMode.Server, headers: { 'Cache-Control': 'no-store' } },
  { path: 'tarifas', renderMode: RenderMode.Server, headers: { 'Cache-Control': 'public, s-maxage=600' } },
  { path: 'verificar/:codigo', renderMode: RenderMode.Server, headers: { 'Cache-Control': 'no-store', 'X-Robots-Tag': 'noindex, nofollow' } },
  { path: 'publico/grupos/:codigo', renderMode: RenderMode.Server, headers: { 'Cache-Control': 'no-store', 'X-Robots-Tag': 'noindex, nofollow' } },
  { path: 'publico/sorteos/:id', renderMode: RenderMode.Server, headers: { 'Cache-Control': 'no-store', 'X-Robots-Tag': 'noindex, nofollow' } },
  // F4: sin esta entrada `ng build` FALLA («la ruta invitacion/:grupoId/:invitacionId usa prerender y tiene parámetros pero falta
  // getPrerenderParams»): la ruta caía en `**` y no se puede prerenderizar un enlace por invitación. Va en cliente: la página lee el secreto
  // del fragmento (que el servidor nunca ve) y no tiene datos que servir. `noindex` además de la meta; el secreto no viaja en la ruta.
  {
    path: 'invitacion/:grupoId/:invitacionId',
    renderMode: RenderMode.Client,
    headers: { 'Cache-Control': 'no-store', 'X-Robots-Tag': 'noindex, nofollow', 'Referrer-Policy': 'no-referrer' },
  },
  // El código del QR viaja en el fragmento; ni eso ni la dirección se le pasan a otro sitio.
  { path: 'comprobar-extracto', renderMode: RenderMode.Prerender, headers: { 'Referrer-Policy': 'no-referrer' } },
  // CU-186: se pide desde el navegador de quien mira, que es a quien se le cuenta la vista (CU-187).
  {
    path: 'p/:codigo',
    renderMode: RenderMode.Client,
    headers: { 'Cache-Control': 'no-store', 'X-Robots-Tag': 'noindex, nofollow', 'Referrer-Policy': 'no-referrer' },
  },
  { path: '**', renderMode: RenderMode.Prerender },
]
