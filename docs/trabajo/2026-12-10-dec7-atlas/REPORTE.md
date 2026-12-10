> **AVANCE: 2 / 4 — 50,0 %.** (plan propio). Filas de origen: 1 de 5 cierra HECHO contra doble (H10.S2.M4); 4 siguen abiertas con causa.

# Reporte — dec7 atlas

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec7-atlas-resto-20261210`
- Peldaño: **TESTED** (tests unitarios/widget en Linux, Flutter 3.44.8). No hay VERIFIED en dispositivo. Solo docs y evidencia; producto sin tocar.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Flutter 3.44.8 / Dart 3.12.2; `tokens.dart` generado con `node scripts/a-dart.mjs` | `flutter --version` | PASS |
| H1.S1.M2 | Candado: arranque en frío bloquea fuera de web y no en web; bloquear/desbloquear/olvidar. **Cerrado contra doble** (la biometría real no se ejercitó) | `flutter test test/unidad/control_de_bloqueo_test.dart …` → 61/61 en el lote | PASS · `evidencia/alta-dobles-flutter.txt` |

## A medias
### H1.S1.M3 — H10.S2.M2 alta completa
- Qué anda: pose (juez y ciclo), calidad y captura desde archivo, expediente, textos, cabecera y componentes de fase (61 tests).
- Qué no anda: `fotos_de_identidad_test` y `estructura_del_alta_test` no cargan sin el cliente OpenAPI generado (ENVIRONMENT, `generateOpenApiClients`); dorso, perfiles, prueba de vida real y subida exigen cámara/escáner nativos.
- Qué falta: dispositivo con cámara, o generar los clientes y correr las suites que los importan.
- Dónde quedó: solo docs; compila.
### H1.S1.M4 — resto
- H6.S3.M8: BLOQUEADO (ENVIRONMENT). No existe doble válido de una medición de cuadros en gama media.
- H2.S2.M2 recorrido-real-local: sin avance; requiere Docker (el daemon no estaba arriba), stack de 8 servicios y `ng serve`. Mutaciones y rutas con parámetro pendientes.
- H3.S3.M1: exige servicio `kyc` y almacén de objetos.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H6.S3.M8 | BLOQUEADO | Android de gama media con `flutter run --profile` |

## Evidencia
`evidencia/alta-dobles-flutter.txt` (`All tests passed!`, exit 0).

## No cubierto
Cámara, escáner, biometría y rendimiento reales; suites que importan el cliente generado; regresión completa y gates (`testBarrido`, criterios, matriz negativa, spotless, catálogo): sin correr, el cambio no toca código.

## Desvíos del plan
Ninguno. No se pudo ejecutar el resto por tiempo y entorno, no por decisión.

## Riesgos residuales
Las filas de dispositivo dependen de Pablo o de un teléfono.

## Decisiones y ambigüedades
Candado en arranque en frío web: se mantiene la web exenta (supuesto, a confirmar con Pablo).
