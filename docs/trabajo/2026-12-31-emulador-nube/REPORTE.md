# Reporte — Emulador Android en la nube para las filas que esperaban un teléfono

> **AVANCE: 9 / 11 — 81,8 %.**

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-emulador-nube-20261231` (PR #1290, borrador)
- Peldaño: `VERIFIED` para pagar un QR leído por la cámara **del emulador** contra la pila local; `TESTED` para el arreglo de la cámara y las pruebas nuevas.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Emulador en GitHub Actions con cámara virtual e imagen sintética en el visor | `emulador-android.yml`, job `camara` | PASS — [camara.txt](evidencia/camara.txt) |
| H1.S1.M2 | identidad, nucleo-financiero y Kong reales en el runner | job `pago` | PASS |
| H1.S1.M3 | La cámara lee el QR; código malo no paga; dos toques y el mismo QR dos veces dejan un solo débito (600 → 590) | job `pago` | PASS — [pago.txt](evidencia/pago.txt), repetido en 53101887458 |
| H2.S1.M1 | Marcos de carnet, rostro y QR sobre la imagen de la cámara | job `camara` | PASS — [camara.txt](evidencia/camara.txt) |
| H2.S1.M3 | Filas que ya cubría una corrida de dev (52971111186) | `gh api …/jobs/<id>/logs` | PASS — [iOS](evidencia/semantica-ios-job.txt), [dobles](evidencia/dec7-atlas-dobles-en-ci.txt) (53 pruebas; 61 es el contador del reporter) |
| H3.S1.M1 | Los textos de la cámara ya no se montan sobre el visor ni se tapa el óvalo | `pantalla_camara_encuadre_test.dart` (pixel_6 y 320×568, claro y oscuro) | PASS y capturas miradas — [revision.txt](evidencia/revision.txt) |
| H3.S1.M2 | 429 y 503 al cargar y retirar, contra un doble | `dinero_con_limite_o_servicio_caido_test.dart` | PASS |
| H3.S1.M3 | Matriz sin la frase «no queda nada sin probar»; filas devueltas a A MEDIAS | `grep -c -i "sin probar"` | 22 líneas |
| H3.S1.M4 | `entrar()` espera la billetera cargada; dependencias de pip fijadas | job `pago` | PASS |

Filas de otros planes que pasan a HECHO: **dos** — t1-semantica-ios H1.S1.M4 y dec7-atlas H1.S1.M3.
Aparte, `2027-01-01-prueba-anio-nuevo` queda 2/2.

## A medias

### H2.S1.M2 — Vista previa del grupo leída por la cámara (rediseno H6.S2.M10)
- Qué anda: el visor y su marco sobre la imagen de la cámara.
- Qué no anda: no se escaneó el QR de un grupo; al invitar, `422 AP-CU69-17`.
- Qué falta exactamente: publicar el grupo en `preparar.py` antes de invitar y repetir (prueba en `186888465`); la comparación con el «antes»; cámara de un teléfono.
- Dónde quedó: sin código a medias; compila.

### H3.S1.M5 — Goldens de la cámara
- Qué anda: la pantalla corregida.
- Qué no anda: nada observado. Las 6 imágenes `h10-camara-concedida-*` se reemplazaron por las de la corrida de Linux 53113329455, miradas en los tres anchos (claro y oscuro son iguales: esta pantalla usa siempre el tema oscuro).
- Qué falta exactamente: regenerarlas en Linux y mirarlas. Las dos `h8-camara-identidad-*` dan la misma diferencia con y sin el cambio en la Mac (tipografía), no cambian.
- Dónde quedó: `docs/trabajo/2026-10-11-alta-atlas-sesion-premium/evidencia/h10-visual/`.

### rediseno H6.S3.M5 · t2-integracion H3.S5.M10 · cierre-recorridos H1.S2.M10
Vuelven a A MEDIAS; las cuatro respuestas están en cada fila. La primera pide la cámara de un teléfono; las otras dos, una matriz sin casillas «sin probar».

## Pendiente

ninguna

## Evidencia

- [pago.txt](evidencia/pago.txt), [camara.txt](evidencia/camara.txt), [revision.txt](evidencia/revision.txt).
- Capturas: no se versionan; artefactos `emulador-camara` y `emulador-pago` de la [corrida 53101887458](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/53101887458).

## No cubierto

- Nada de esto es un teléfono físico: foco, luz, ángulo, rendimiento, iPhone y TestFlight quedan sin medir.
- La cámara «frontal» no tiene rostro: no se prueba vida ni rostro.
- El arreglo de la cámara se miró en el emulador en tema oscuro (el de esa pantalla); claro y oscuro, solo por prueba de widget.
- 429 y 503 se probaron contra un doble, no contra el servicio apagado.

## Desvíos del plan

- La revisión del PR sumó H3, con cambio de código de producto (antes fuera de alcance).
- Dos veces `flutter drive` no conectó al VM service y la prueba no empezó (entorno): se relanzó ese job.
- El ingreso de las pruebas esperaba «Cargar saldo», que el Inicio ya no muestra; ahora espera la billetera cargada.
- En la base desechable del runner se apaga el factor por WhatsApp que la semilla deja como principal.
- `despliegue/ensayos/ciclo_central_stack.sh` acepta `SOLO_SERVICIOS`.

## Riesgos residuales

- En el panel «Consejos para la foto» el título queda pegado al borde del recuadro: el margen exterior ahora se confunde con la franja oscura. Es de aspecto; no se corrigió.
- `t01_arranque_testflight_test.dart` y `t10_recarga_capturas_test.dart` todavía buscan «Cargar saldo» (no se tocaron).
- `_telefono.dart`, `pantalla_camara_de_respaldo_test.dart` superan 200 líneas desde antes.

## Decisiones y ambigüedades

- ¿Alcanza el emulador para «visto en pantalla» en pagar por QR? A confirmar por Pablo.
- La app no tiene un estado «recarga en revisión»: ante un importe distinto la orden sigue pendiente. A confirmar si debe tenerlo.
- dec6-rediseno-resto H1.S1.M7 no se cambió: su texto dice «real = iPhone».
