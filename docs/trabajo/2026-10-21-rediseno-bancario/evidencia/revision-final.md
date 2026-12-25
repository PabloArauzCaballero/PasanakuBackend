# Revisión final `ui-quality-review` por flujo (dec5, 2026-12-10)

Rúbrica de la skill: 8 dimensiones 0-2; bloqueantes 1 (jerarquía), 4 (sistema), 5 (contraste) y 7 (estados) deben dar 2; las demás ≥ 1. Objetivo: 16/16 con las bloqueantes en 2; aprobado con ≥ 14.

**Qué se miró (y qué no):** las 57 pantallas del arnés en peor caso a 360 dp oscuro (contacto por hojas), las 64 capturas de goldens regenerados, los 3 pasos de «Crear grupo» (3 vp × 2 temas), el traspaso (30 capturas), el recorrido web (6 corridas) y el backoffice (39 e2e verdes). **No** se miraron una por una las 6 variantes de cada pantalla ni los estados cargando/vacío/error de todas; el contraste se apoya en `test/a11y` (verde), no en medición propia de cada captura.

| Flujo | 1 Jer. | 2 Alin. | 3 Esp. | 4 Sist. | 5 Contr. | 6 Dens. | 7 Est. | 8 Pul. | Total | Hallazgos de esta sesión |
|---|---|---|---|---|---|---|---|---|---|---|
| entrada (portada, ingreso, MFA) | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 1 | 15 | Portada: la tarjeta «Qué te vamos a pedir» se cortaba contra los botones → `DesvanecidoInferior` (corregido) |
| alta (registro, documento, cámara) | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 1 | 15 | Marco sobre cámara real sin verificar (teléfono) |
| billetera (inicio, recargar, retirar, transferir, extracto) | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 16 | Peor caso con datos del contrato sin cifras extremas: cubierto con `peor_caso_grupos_test` (importe de 12 dígitos) |
| grupos | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 1 | 15 | Estado de `ItemPasanaku` partía «Participás» a 360 dp → baja debajo del rol (corregido); «Turno 0 de 0 · te toca ahora» → sin riel si no hay turnos (corregido); «Crear grupo» pasó a 3 pasos |
| perfil / identidad | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 1 | 15 | «Confirmar baja» sin operación real (decisión pendiente) |
| tienda | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 1 | 15 | Imagen rota cae al ícono de respaldo (verificado en web) |
| mensajes | 2 | 2 | 2 | 2 | 2 | 1 | 2 | 1 | 14 | Ajustes y lista sin datos: solo estado de error mirado |
| sistema (candado, bloqueo, config inválida) | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 1 | 15 | Splash nativo solo visible en dispositivo |
| backoffice Angular (tokens compartidos, A3) | 2 | 2 | 2 | 2 | 2 | 2 | 2 | 1 | 15 | Sin roturas en 3 anchos × 2 temas |

Veredicto: todos los flujos con las dimensiones bloqueantes en 2 y total ≥ 14. Los puntajes son juicio sobre capturas, con los límites de arriba; no reemplazan el checklist en teléfono real.
