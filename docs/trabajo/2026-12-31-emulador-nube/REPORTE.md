# Reporte — Emulador Android en la nube para las filas que esperaban un teléfono

> **AVANCE: 5 / 6 — 83,3 %.**

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-emulador-nube-20261231` (desde `c4375022b2`)
- Peldaño: `VERIFIED` para pagar un QR leído por la cámara **del emulador** contra la pila local; no hay regresión completa de la app.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Emulador en GitHub Actions con cámara virtual e imagen sintética en el visor | `emulador-android.yml`, job `camara` | PASS — [camara.txt](evidencia/camara.txt) |
| H1.S1.M2 | identidad, nucleo-financiero y Kong reales en el runner | job `pago` | PASS — [corrida 53093718473](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/53093718473) |
| H1.S1.M3 | La cámara lee el QR; código malo no paga; dos toques y el mismo QR dos veces dejan un solo débito (600 → 590) | job `pago` | PASS — [pago.txt](evidencia/pago.txt) |
| H2.S1.M1 | Marcos de carnet, rostro y QR sobre la imagen de la cámara | job `camara` | PASS — [camara.txt](evidencia/camara.txt) |
| H2.S1.M3 | Filas que ya cubría una corrida de dev (52971111186) | `gh api …/jobs/<id>/logs` | PASS — [iOS](evidencia/semantica-ios-job.txt), [dobles](evidencia/dec7-atlas-dobles-en-ci.txt) |

Filas de otros planes que pasan a HECHO: t1-semantica-ios H1.S1.M4 · dec7-atlas H1.S1.M3 · rediseno H6.S3.M5 ·
t2-integracion H3.S5.M10 · cierre-recorridos H1.S2.M10.

## A medias

### H2.S1.M2 — Vista previa del grupo leída por la cámara
- Qué anda: el visor y su marco sobre la imagen de la cámara.
- Qué no anda: no se escaneó el QR de un grupo; al invitar, `422 AP-CU69-17` (el grupo recién creado no está abierto a inscripción).
- Qué falta exactamente: publicar el grupo en `preparar.py` antes de invitar y volver a correr la prueba de vista previa (borrada; está en `186888465`); además la comparación con el «antes» que pide la fila H6.S2.M10.
- Dónde quedó: sin código a medias en la punta; compila.

## Pendiente

ninguna

## Evidencia

- [pago.txt](evidencia/pago.txt): líneas `PREPARAR|`, `FILA|` y `CAPTURA|` literales.
- [camara.txt](evidencia/camara.txt): idem, más el doble del costo por cuadro (3/3; arnés sin GPU).
- Capturas: no se versionan (`.gitignore`). Artefactos `emulador-pago` (corrida 53093718473) y `emulador-camara` (53057705519); vencen con la retención del repositorio.

## No cubierto

- Nada de esto es un teléfono físico: foco, luz, ángulo, rendimiento, iPhone y TestFlight quedan sin medir.
- La cámara «frontal» no tiene rostro: las capturas de la prueba de vida salen por cuenta regresiva sin detector. No prueba vida ni rostro.
- La matriz de t2 se dio por cerrada según la lista de pendientes de su versión 11; no se re-auditaron las demás casillas.
- La rama del workflow que corre tras este reporte (sin disparador por push) no se ejecutó.

## Desvíos del plan

- Varias corridas fallidas antes de la verde: memoria del runner (compilar antes de arrancar el emulador, un trabajo por recorrido),
  el ingreso de las pruebas esperaba «Cargar saldo», que el Inicio ya no muestra (una línea en `integration_test/telefono/_telefono.dart`),
  y quien paga tenía en la semilla un factor por WhatsApp como principal (se apaga en la base desechable del runner).
- Un fallo de entorno de `flutter drive` (no conectó al VM service, la prueba no empezó) y un cuelgue tras terminar la prueba: se relanzó el primero y se puso tope al segundo.
- `despliegue/ensayos/ciclo_central_stack.sh` acepta `SOLO_SERVICIOS`.

## Riesgos residuales

- `_telefono.dart` sigue escribiendo el código de ingreso sin elegir celda: si un teléfono pide segundo factor al entrar, fallará (son seis celdas).
- `integration_test/telefono/_telefono.dart` supera las 200 líneas desde antes.
- El workflow solo se puede lanzar a mano cuando esté en la rama por defecto.

## Decisiones y ambigüedades

- t2/cierre se marcaron HECHO porque su criterio es «ninguna casilla sin probar», aunque la nota decía «pendiente de un teléfono real». **A confirmar por el dueño**; si exige teléfono físico, vuelven a A MEDIAS.
- dec6-rediseno-resto H1.S1.M7 no se cambió: su texto dice «real = iPhone», aunque el doble ahora corre en verde en este workflow.
