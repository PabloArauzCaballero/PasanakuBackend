> **AVANCE: 21 / 38 — 55,3 %.** Filas de origen del lote: 21 cerradas, 1 descartada, 14 a medias y 2 bloqueadas.

# Reporte — Lote `recorridos`

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/cien-recorridos-20261230` (desde `dev` `737e740c3f`) · Sin PR. No se tocó el servidor.
- Peldaño: `VERIFIED` para los recorridos contra la pila local (17 servicios y Kong, datos sintéticos); no es TEST. Dobles: banco, pasarela QR, correo y almacén de archivos.

## Completado
| Filas de origen | Qué se logró | Prueba (en la carpeta `evidencia/` de cada plan) |
|---|---|---|
| e4-cuenta-suspendida H1.S3.M3 | Suspender, responder, pagar y volver contra los servicios reales, por API (13 casos) y por la app | `H1.S3.M3-suspension-real.txt` |
| s4 H7.S1.M2 | Suite completa de la app: 3462 en verde, 4 ya saltadas | `H7.S1.M2-suite-completa.txt` |
| g3-mora H1.S5.M7 | **Defecto corregido:** otra cuenta en el mismo teléfono heredaba la clave de un intento pendiente | `H1.S5.M7-claves-por-persona.txt` |
| cierre-backoffice H2.S1.M1–M3, H3.S1.M2 | Triple factor, visuales y pendientes comprobados en `dev` | `H2-cierre-20261230.txt` |
| pase-test H4.S1.M4–M5, H5.S1.M1–M3, H6.S1.M1–M3 | Ya estaban hechas en `claude/n4-pase-test-20261224`; `dev` tenía la copia vieja | `h4-*`, `h5-stack.txt`, `REPORTE.md` |
| e16 H3.S1.M3 | Pedidos vencidos: solo cantidad y solo Cumplimiento (ya en `dev`) | `H3.S1.M3-pedidos-vencidos.txt` |
| l8 H3.S1.M9 | Las 8 capturas del grafo salen en CI | artifact del run 52810208147 |
| endurecimiento (plan de frontend) H14.S1.M2–M5 | Eran las mismas filas ya cerradas en el plan principal | fila |
| ci-verde H2.S1.M1 | `DESCARTADO`: #961 se cerró y `test` se promueve por PR posteriores | fila |

También: cinco filas que se leían mal quedaron bien (la palabra «todo» de la nota se leía como `TODO`, y dos `|` sin escapar).

**La pila y los recorridos:** 18 imágenes construidas de a una; servicios subidos en olas de cuatro, 18/18 sanos. Ciclo de grupo 17/17 PASS, ciclo de tres turnos hasta `FINALIZADO` y variante en que alguien se va, con el libro cuadrado; recarga, transferencia y retiro 10/10. Evidencia en `../../2026-10-08-endurecimiento-integral/evidencia/`. El arnés estaba viejo (no confirmaba la cuenta de cobro con segundo factor) y se actualizó.

## Sin volver a correr (correcciones hechas al unir)
- `scripts/ciclo_central_recorrido.py` ahora falla si se registra la cuenta sin segundo factor, y `scripts/ciclo_voluntarias_recorrido.py` exige
  `AP-CU121-09` con un producto sintético válido y el saldo exacto (350.00). La pila completa no se levantó en la unión: se comprobó que compilan y
  que las dos filas sintéticas entran en el esquema. La salida `H14.S1.M1-voluntarias-20261230.txt` es del guion anterior (rechazo `AP-CU121-01`,
  sin producto): **no prueba** el apagado.

## A medias
| Fila | Qué anda | Qué no anda | Qué falta exactamente | Dónde |
|---|---|---|---|---|
| H14.S1.M1 y su copia del plan de frontend; dec4 H1.S1.M2 | Ciclo, recarga, retiro y transferencia | F10–F13, F16/F17 y F20–F21 sin recorrer | Decisión del dueño sobre compraventa de turno, encender la inversión (hoy apagada) y H15 | plan de endurecimiento |
| t2 H3.S5.M10 y cierre-recorridos H1.S2.M10 | Matriz versión 9: enlace, invitar, recuperar clave y cobro vistos por pantalla | Seis casillas sin probar | Pasarela simulada que rechace; teléfono para el QR; backoffice contra la pila (quitar acceso, pagar proveedor, operación); una entrega que falle | `MATRIZ-DE-LO-MOSTRADO.md` |
| cierre-recorridos H1.S2.M4 | Ciclo completo con cuota por saldo | La cuota por QR externo no se puede iniciar | Que `aportes` publique la emisión de la orden (`CU21EmitirOrdenDeCobro` no tiene llamador) | lote de `aportes` |
| Intermitente de `invitacion.e2e` (s5, kong, dec3 ×2) | 300/300 en local; detección puesta | Causa sin demostrar | Abrir los traces de los artifacts 16236043049, 16370379924 y 17820696075 (desde aquí el proxy no deja bajarlos) o esperar un rojo con `CAPTURA-FALLIDA` en el log | plan s5 |
| rediseño H5.S3.M1, H6.S2.M10, H6.S3.M5, H9.S1.M1 | Lo que no necesita teléfono | Perfil, cámara y galería en dispositivo | Lo hace el dueño con un teléfono; el paso exacto está en cada fila | plan de rediseño |

## Pendiente
| Fila | Estado | Qué la destraba |
|---|---|---|
| endurecimiento H17.S7.M3 | BLOQUEADO | Clave SSH del servidor; la tiene el dueño |
| cierre-backoffice H3.S1.M1 | BLOQUEADO | Que una persona haga en TEST el alta y el ingreso con correo y autenticador |

## Evidencia
- CI de la rama: run 52810208147 (manual, sobre `a30a55576`). Frontend (Flutter, Angular, E2E del backoffice y del portal) en verde. **La cancelé al final:** el disparo manual incluye «Release iOS», que sube a TestFlight si existen los secretos de firma; se cortó antes de compilar y el paso quedó `skipped`. Rojos conocidos y ajenos: `RetiroDeConfirmarReclamoTest` (la rama parte de antes de que `dev` la moviera) y OSV-Scanner (avisos de dependencias; no se tocó ningún lockfile).
- Controles locales: `verificar_boveda`, `criterios`, `frontend`, `rutas_frontend`, `estados_frontend`, `rutas_llamadas` en verde; `dart format`, `dart analyze` y lint del backoffice en verde.
- Guiones: [`guiones/pantallas.cjs`](./guiones/pantallas.cjs), `../../2026-12-25-e4-cuenta-suspendida/guiones/`, `scripts/ciclo_voluntarias_recorrido.py`.

## No cubierto
- Nada contra TEST, ni teléfono real, ni lector de pantalla. Pantallas de la app: solo 390×844, casi todo en tema claro.
- El backoffice no se recorrió contra la pila: sus capturas de hoy son con la API doblada.
- La regresión completa de servidor no corrió en local; se apoya en la CI.
- Una prueba de la app (`transferencia_igual_test`) falló una vez porque la máquina se quedó sin memoria y el texto depende del reloj real; sola pasa 6/6.

## Desvíos del plan
- `ciclo_central_stack.sh` ahora sube en olas (`OLA=17` vuelve al modo anterior).
- En la base descartable se envejecieron filas sintéticas (plazo de descargo y cupo de correos) para no esperar días.
- Se sumó al inventario de capturas la pantalla «nivel completo», que faltaba.
- Quedaron sin versionar en el contenedor capturas en `2026-10-21-rediseno-bancario/evidencia/cierre/`: el borrado pedía aprobación de una persona.

## Riesgos residuales
- Los guiones nuevos dependen del stack local y no corren en CI: pueden quedar viejos, como el arnés anterior.

## Decisiones y ambigüedades
No se decidió nada de negocio. Preguntas y hallazgos para el dueño:
1. Una invitación repetida aparece bajo «No pudimos cargarlo» con «Volver a intentar». Recomiendo cambiar el título en el próximo lote de app.
2. En un build de prueba, a una cuenta suspendida le sale «No pudimos ver si este pago se puede simular» tras pagar con saldo. Recomiendo no mostrar ese bloque en sesión restringida.
3. El PR #1003 (guía del pase, borrador) quedó superado. Recomiendo cerrarlo.
