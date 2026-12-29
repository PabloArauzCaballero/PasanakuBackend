# Reporte — séptima tanda a `dev`

> **AVANCE: 7 / 11 — 63,6 %.** La primera CI completa (`52570433877`) dio cuatro fallas. Las cuatro tienen arreglo; el de Kong
> falta verlo con la imagen real, en la segunda corrida.

- Fecha: 2026-12-28 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-ensayo-septima-20261227`
- Peldaño: compila (3) para el conjunto; las pruebas dirigidas del servidor pasan.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Unidas: tableros `4b6ec70791` y `9367b6448a`, links `6bc3095ee`, ramas `1250198089`, ERP `82f52dd3fc`, recorridos `57eb30c560`, dinero `290c6a3e5e`, roles `adb1cd2f85`, contabilidad `0a95902580`, avisos `582feec2d8` | `git grep -E "^<<<<<<< "` | sin resultados |
| H1.S1.M2 | La unión compila | `./gradlew testClasses` | salida 0 |
| H1.S1.M3a | Formato Dart | `dart format --output=none --set-exit-if-changed lib test` | salida 0 |
| H1.S1.M3b | Revisión independiente de los arreglos | lectura de `354233443c..4ab43bba15` | primera vuelta NO APRUEBA (no compilaba una prueba); segunda, APRUEBA |
| H1.S1.M3d | Las cuatro rutas nuevas, declaradas en las salidas de dinero | `:plataforma:comun-pruebas:contractTest` | en verde |
| H1.S1.M3e | Devolver y pagar una compra a la vez: una gana y la otra recibe `AP-CU13-03` | `integrationTest --tests '*CU13ReclamoDeCompraCarreraTest'` | sin el arreglo, `AP-BD-05`; con él, 5 de 5, dos corridas |
| H1.S1.M3f | `CU50Test.compensa` ya no depende de la fecha de hoy | integración dirigida `CU13*`, `CU50*`, `CU15ComprobarExtracto` | 177 pruebas, 0 fallas |

## A medias
### H1.S1.M3 — Pruebas locales
- Qué anda: `testClasses`, `spotlessCheck`, `testBarrido`, `webTest` y `comun-pruebas` (2.896 pruebas, 0 fallas); los 33 verificadores;
  `regenerar.sh` completo sin diferencias; análisis, formato y accesibilidad de la app.
- Qué no anda: 16 pruebas de la app comparan imágenes generadas en Linux y en Mac difieren en píxeles. Ninguna falla es de comportamiento.
- Qué falta exactamente: que la CI repita todo sobre el último commit. En la primera corrida backoffice y app pasaron en Linux.
- Dónde quedó: rama del ensayo; compila.

### H1.S1.M3c — Guardia de Kong
- Qué anda: admite solo la espera larga del extracto; 10 casos en un intérprete de Lua y 43 pruebas del generador.
- Qué no anda: nada observado; no se ejercitó con la imagen de producción.
- Qué falta exactamente: el paso 6k de la CI.
- Dónde quedó: `1f5b51300`.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4 | TODO | la corrida del PR |
| H1.S1.M5 | TODO | visto bueno de las revisoras y CI en verde |

## Choques resueltos en la unión
- La alarma de cargo bajo su mínimo pasa a `ALR-79` (`ALR-78` es la de huella de documento).
- Versiones: `cumplimiento` 4.1.0, `publicidad` 5.11.0, `nucleo-financiero` 3.56.0, `identidad` 2.44.0.
- Movimientos de billetera: quedan juntos la descripción y el período con paginación.
- `PUBLICIDAD_RECLAMOS_HABILITADOS` entra al generador de compose, apagada.
- Criterios agregados a CU-31, CU-32 y CU-80; dos pruebas de CU-32 renombradas, sin cambiar aserciones.

## Evidencia
```text
./gradlew testClasses -q --continue  -> 0
git grep -l -E "^(<<<<<<< |>>>>>>> )" -> vacío
```

```text
./gradlew testClasses spotlessCheck testBarrido webTest :plataforma:comun-pruebas:test  -> BUILD SUCCESSFUL
scripts/test_controles_en_rojo.py  -> 46 fallas puestas, 0 sin ver
scripts/test_entradas_de_pruebas.py  -> OK · 103 tareas de prueba
```

## No cubierto
La pila completa levantada y la navegación en el simulador de iOS (GitHub no asignó una Mac).
La integración local corrió contra un PostgreSQL 16 sintético, sin Docker ni Kafka.

## Desvíos del plan
ninguno

## Riesgos residuales
- No hay prueba de que el disparador de R-TKT-05 rechace las otras reescrituras de un reclamo terminado. Va a la octava.
- `codigoContraDecision` (`CU162CarrerasDelReclamoTest`) no fuerza el orden de la carrera. Va a la octava.
- Liberar una compra cancelada todavía toma la retención antes que la cuenta: frente a un pago simultáneo
  puede responder `AP-BD-05`. La base no deja que la plata vaya a los dos. Ya era así en `dev`. Va a la octava.
- El job «Release iOS» de `dev` cayó con la prueba en PASSED: `patrol_log` lanzó `Bad state: No element`. Puede repetirse.

## Decisiones y ambigüedades
Los números de alarma y de versión los elegí yo; las sesiones dueñas deben usar estos.
