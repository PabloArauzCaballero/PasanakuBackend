> **AVANCE: 4 / 7 — 57,1 %.** (plan propio). De las 5 filas de origen, 0 pasan a HECHO en su forma real: dos ganan evidencia parcial contra doble (H10.S2.M4 arranque, H10.S2.M2 pose), tres siguen abiertas.

# Reporte — dec5 atlas

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec5-atlas-20261210`
- Peldaño: **TESTED** (tests unitarios en VM Linux, Flutter 3.44.8); no hay VERIFIED en dispositivo. Solo documentación y evidencia; código de producto sin tocar.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Flutter 3.44.8 / Dart 3.12.2 instalado | `flutter --version` | PASS |
| H1.S1.M2 | Arranque en frío del candado, fuera de web: `bloquearAlArrancar` bloquea con motivo `arranque`; en web no | `flutter test test/unidad/control_de_bloqueo_test.dart` → 9/9 | PASS · `evidencia/h10-s2-m4-arranque-en-frio.txt` |
| H1.S1.M3 | Doble del contrato de pose: `juez_de_pose` + `ciclo_de_pose` | `flutter test …` → 22/22 | PASS contra doble · `evidencia/h10-s2-m2-doble-camara.txt` |
| H1.S1.M7 | Reporte y PR | — | ver PR |

Verificado contra un doble, no contra cámara real: el contrato de pose (juez y ciclo). Los casos incluyen el reloj que retrocede, el detector silencioso y la toma manual. Falta contra cámara real: ver abajo.

## A medias
### H10.S2.M4 — candado
- Qué anda: 30 s / 70 s / 5 min en web (reporte dec3) y arranque en frío en VM (nuevo).
- Qué no anda: nada falla; falta observar el arranque en frío y la biometría en Android/iOS.
- Qué falta exactamente: una corrida en dispositivo con cuenta de ensayo.
- Dónde quedó: solo docs; compila.
### H10.S2.M2 — alta completa
- Qué anda: fase 1, código y láminas en web; pose contra doble.
- Qué no anda: dorso, perfiles, prueba de vida real, fases 3–4 y subida (exigen cámara y escáner nativos).
- Qué falta: dispositivo con cámara. Dónde quedó: solo docs.
### H2.S2.M2 (recorrido-real-local) — no empezada en esta sesión
- Qué anda: 57 rutas × 6 roles (dec3). Qué falta: servir el backoffice y recorrer rutas con parámetro, mutaciones y 3 viewports × 2 temas. Dónde quedó: sin cambios.
### H3.S3.M1 — resto de campaña
- Sin cambios: H7.S1.M3 exige servicio `kyc` y almacén de objetos; el resto, capturas.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H6.S3.M8 | BLOQUEADO (ENVIRONMENT) | Android de gama media con `flutter run --profile`. Regla 65: no existe doble válido de una medición de cuadros; Chromium por software no la sustituye. |

## Evidencia
`evidencia/h10-s2-m4-arranque-en-frio.txt`, `evidencia/h10-s2-m2-doble-camara.txt`.

## No cubierto
- Suites del alta que importan el cliente generado (`clientes/dart/*/lib/src` no está versionado): 11 archivos fallan al cargar sin `generateOpenApiClients`. No se generó; es ENVIRONMENT, no un defecto del producto.
- Regresión completa de Flutter y backoffice; gates `testBarrido`, `verificar_criterios.py`, `verificar_matriz_negativa.py`, `spotlessApply` y generadores: sin ejecutar, porque el cambio no toca código.
- Cámara, escáner, biometría y rendimiento reales.

## Desvíos del plan
Ninguno.

## Riesgos residuales
Las filas de dispositivo siguen abiertas y dependen de Pablo o del orquestador con teléfono.

## Decisiones y ambigüedades
Ninguna D1–D32 afecta estas filas. A confirmar con Pablo (heredado): si el arranque en frío debe bloquear también en web.
