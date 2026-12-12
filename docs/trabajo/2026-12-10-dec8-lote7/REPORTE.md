> **AVANCE: 1 / 20 — 5,0 %.** (filas de mi lote: 20; cerrada HECHO 1 — `dec6-tanda2-a` H1.S1.M8, con supuesto a confirmar con Pablo. El resto sigue A MEDIAS por lo que exige a Pablo, un dispositivo o una acción destructiva; ver abajo.)

# Reporte — dec8 lote7

- Fecha: 2026-12-10 · Plan: sin PLAN propio (regla de la tanda: se editan las filas de los planes de origen) · Rama: `claude/dec8-lote7-20261210`
- Peldaño de evidencia alcanzado: **TESTED** para la matriz negativa y las 2 pruebas nuevas (corridas dirigidas en verde contra Postgres real y MockMvc); **WRITTEN** para lo demás (no hay cambio).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| dec6-tanda2-a H1.S1.M8 | Propiedad de la cuenta publicitaria, con el supuesto «por un anunciante opera solo el backoffice» (a confirmar con Pablo): un anunciante u operador con otro permiso recibe 403 y el caso de uso no se llama; matriz de publicidad en 0 huecos | `./gradlew :servicios:publicidad:webTest --tests '*PublicidadControllerWebTest'` · `python3 scripts/verificar_matriz_negativa.py` | PASS · `evidencia/pruebas-dirigidas.txt`, `evidencia/matriz-negativa.txt` |

## A medias
### dec6-tanda2-a H1.S1.M3 — matriz de propiedad por endpoint
- Qué anda: huecos 12 → 2. Cerrados 10: 8 de `publicidad`, `auditoria.descargarExportacion` y `grupos.canjearInvitacion`. Ocho enlazan pruebas reales que ya rechazaban al ajeno (vínculos declarados en `VINCULOS_DECLARADOS`; **no** se tocó `EXCEPCIONES`); dos pruebas nuevas: `CU150AnaliticaDelSocioTest#resenasDeUnSocioAjenoSeNiegan` (Postgres real: otro socio, sin socio y revocado → 404) y `CU69CanjeOrdenWebTest#invitacionAjenaAlGrupoDeLaRuta` (422 AP-CU69-05, el enlace no se consume). Tope bajado a 0 salvo organizador=2.
- Qué no anda: `aprobarTarea` y `anotarEjecucion` (CU-96) siguen sin prueba negativa porque **no hay control que probar**: PRODUCT_BUG hallado, `CU96EjecutarTarea.aprobar/anotarEjecucion` no verifican que el actor administre el grupo de la tarea (`bloquear` filtra solo por id; sin RLS en `tarea_automatizada`).
- Qué falta exactamente: contrato nuevo en `grupos` («¿administra el grupo X?»), cliente con timeout/circuito en `organizador` (regla 98), el chequeo en CU-96 y su prueba negativa (otro grupo → 404).
- Dónde quedó: rama arriba, compila; sin código de producción tocado.

### dec2-organizador H2.S1.M2 — retirar CU-90/91/92
- Qué anda: `organizador` 2.0.0 ya no los expone. Qué no anda: mover los `.md` a `retirados/` da 5 FALLAS de `verificar_boveda.py` mientras existan las 4 tablas y las R-ORG (probado y revertido). Falta: DROP de tablas del organizador profesional con backup probado — D25 no lo autoriza (solo D27, y para subastas). Dónde quedó: sin cambios.

### Resto (sin cambio de fondo)
- dec3-c H1.S1.M3 (importe en disolución), M4 (cuentas 9.x/TEST), M5 (contracción con backup): decisiones o acciones destructivas que no están en D1–D32. M6 y kong H6.S1.M10: causa sin demostrar, sin trace nuevo.
- kong H1.S3.M5 y dec5 H1.S1.M8: los ejecuta Pablo (ticket a GitHub, galería).
- rediseno-bancario H5.S3.M1, H6.S2.M10, H6.S3.M5, H6.S4.M6: iPhone, cámara real, splash nativo y biometría.

## Pendiente
Ninguna fila nueva (regla de la tanda).

## Evidencia
```text
python3 scripts/verificar_matriz_negativa.py → TOTAL con=287 huecos=2   (antes: con=277 huecos=12)
CU141RechazosTest 16/0 · CU142RechazosTest 10/0 · CU150AnaliticaDelSocioTest 6/0 · DocumentoDeSocioWebTest 5/0
CU69CanjeOrdenWebTest 4/0 · AutorizacionNegativaTest 3/0 · PublicidadControllerWebTest$SeparacionDePermisos 7/0
verificar_criterios.py → Sin divergencias · verificar_boveda.py → TODO OK · testBarrido → BUILD SUCCESSFUL
generar_catalogo_operaciones / generar_postman / catalogo_de_datos / generar_gateway --verificar → sin diff, exit 0
```
## No cubierto
Mutante de las 2 pruebas nuevas no probado (no se rompió el control para ver el rojo); ningún E2E ni navegador; solo los servicios tocados, no la regresión completa; la rama no pasó el CI.
## Desvíos del plan
Ninguno: no hay plan propio.
## Riesgos residuales
BOLA en CU-96 (arriba) sigue abierto; vínculos declarados dependen de que las pruebas enlazadas no se renombren (el script lo valida).
## Decisiones y ambigüedades
Supuesto a confirmar con Pablo: por un anunciante opera solo el backoffice (publicidad H1.S1.M8).
