# Reporte — segunda tanda del emulador

> **AVANCE: 8 / 8 — 100 %.** (plan propio). La matriz de lo mostrado **sigue sin cerrar**: quedan casillas «sin probar».

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-emulador-2-20270101`
- Peldaño: `VERIFIED` en emulador para los recorridos; ninguna afirmación es de un teléfono físico.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La prueba de recarga exige el texto de 429 y el de 503 | `flutter test …dinero_con_limite_o_servicio_caido_test.dart` | PASS, [pruebas.txt](evidencia/pruebas.txt) |
| H1.S1.M2 | `t01` y `t10` usan «Cargar» y «Generar QR»; pasan en el emulador; saldo 590 → 640 | job `pago` | PASS |
| H1.S1.M3 | La cámara lee la invitación y aparece la tarjeta del grupo antes de unirse | job `grupo` | PASS |
| H1.S1.M4 | Grupo completo: lo dice y no ofrece pedir unirse | job `grupo` | PASS |
| H1.S1.M5 | Tienda y ficha: con ofertas, sin resultados, comercio inexistente, sin compras, servicio apagado | job `tienda` | PASS |
| H1.S1.M6 | Mis cobros por reclamar: vacío real; cargando, error, datos y reclamo con doble, claro y oscuro | job `pago` | PASS |
| H1.S2.M1 | Matriz: de 22 líneas con «sin probar» a 11, con motivo | `grep -c -i "sin probar"` | 11 |
| H1.S2.M2 | Filas de origen al día | `plan_status.py` | ver abajo |

Corrida: https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/53146971424 sobre `baf37a3db5`
([emulador.txt](evidencia/emulador.txt)).

Filas de otros planes que pasan a HECHO: emulador-nube H2.S1.M2 (11/11) · rediseno-bancario H6.S2.M10 y H6.S3.M5
(123/126) · novena-dinero H1.S1.M23 (34/35).

## A medias
### Matriz de lo mostrado (t2 H3.S5.M10 · cierre H1.S2.M10)
- Qué anda: lo de la versión 13 de la matriz.
- Qué no anda: quedan casillas «sin probar» de dinero: backoffice (revocar una sola vez, reversos, límite de Operación), traspaso con grupo en curso, acuerdo por Kafka, aviso y alarma, recarga en revisión (la app no la tiene), calificar en errores, avisos, Grafana.
- Qué falta exactamente: un recorrido de backoffice contra la pila, un grupo iniciado con reglamento firmado y una pila con alertas y Grafana; para la recarga en revisión, decidir si la app tendrá ese estado.
- Dónde quedó: la matriz dice el motivo de cada una.

### alta-atlas H10.S2.M2 y dec3-alta-atlas H1.S1.M4 — alta completa
- Qué anda: las pantallas de cámara del alta, sueltas, en el emulador.
- Qué no anda: no se recorrió de punta a punta; la prueba de vida con rostro no vale en emulador.
- Qué falta exactamente: el alta entera (con correo, almacén y `kyc`) y un teléfono para el rostro.
- Dónde quedó: sin cambios de código.

## Pendiente
ninguna.

## Evidencia
[emulador.txt](evidencia/emulador.txt) · [pruebas.txt](evidencia/pruebas.txt). Las capturas son artefactos de la corrida (14 días).

## No cubierto
- Teléfono físico, iPhone, rendimiento y rostro.
- `t01` y `t10` corrieron contra la pila local y no contra TEST; la confirmación «a mano» la contestó `correr.sh` y las capturas se miraron después. En la de la billetera se ve un icono de error bajo «Tus pasanakus»: ese modo no levanta `grupos`. El `PASS` de `t01` no prueba entonces una portada sin errores. Las filas de TestFlight que nombran no cambian.
- «Cobros por reclamar» con datos, error y reclamo se montó con un doble en un `MaterialApp` suelto, fuera del armazón de la app; el reclamo, solo en oscuro, y su envío lo prueba el doble, no la captura.
- La animación del marco no se ve en una captura fija.
- El «antes» se comparó con dos capturas de la galería (escanear y unirse, 412 claro) que no están versionadas; en unirse la diferencia es de aspecto, no de estructura.

## Desvíos del plan
- «Publicar el grupo» no existe como operación: se espera a que pase solo a `ABIERTO_A_INSCRIPCION`.
- Invitar pide además `notificaciones` y pedir unirse, `garantia`; la recarga pide `tarifas`.
- H1.S1.M6 y las filas de pantalla se agregaron por la decisión del dueño que llegó a mitad del trabajo.
- Arreglos del arnés: `--no-start-paused`, app desinstalada antes de cada prueba, `t01` desmonta la app antes de entrar, `set -o pipefail` al preparar datos.

## Riesgos residuales
- `flutter drive` sigue siendo inestable (clase `ENVIRONMENT`): a veces no engancha («Sentinel kind: Collected», también sin pausar al arrancar) y a veces no sale aunque la prueba pasó (124). En la corrida final, `grupo` y `tienda` necesitaron un segundo intento; ahí el job queda en rojo, no en verde falso.
- El modo `grupo` levanta ocho servicios y Kafka en el mismo runner.

## Decisiones y ambigüedades
- H6.S3.M5 se da por HECHA porque su criterio son los marcos y los estados de permiso; la prueba de vida con un rostro real no es parte de ese criterio y queda en H10.S2.M2. Si el dueño la lee como parte de la fila, vuelve a A MEDIAS.
- H1.S1.M23: los datos en pantalla son de un doble; el criterio es ver la pantalla en un equipo.
- Para el dueño o diseño: el 429 no tiene texto propio, dice «Algo salió mal de nuestro lado» (la prueba fija lo que hay; no se cambió el producto). «Cobros por revisar» no tiene botón de volver al llegar por ruta directa y su ayuda queda sangrada respecto del campo.
