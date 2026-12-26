# Reporte — Cumplimiento resuelve la apelación de un incumplimiento

> **AVANCE: 16 / 16 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e16-resolver-apelacion-20261225`, desde `3d06cb021`
- Peldaño de evidencia: `REGRESSION_VERIFIED` en local. Falta el CI, que da F1, y la revisión de R2 y R4.

La persona ya podía apelar desde la app y el servidor ya sabía resolver, pero nadie podía ver las apelaciones: ninguna
operación las listaba ni mostraba lo que la persona había alegado. Ahora Cumplimiento tiene la pantalla.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Contrato de garantía 5.3.0: lista de pendientes, apelación dentro del expediente y motivo obligatorio | `verificar_contratos_limites.py` | 0 |
| H1.S1.M2 a M6 | La lista ordena por antigüedad, pagina, dice si quien pregunta puede resolver y deja rastro por persona leída; sin permiso no se lee nada; un motivo vacío es 400 | `:servicios:garantia:check` e `integrationTest` | 559 pruebas, 0 fallas |
| H1.S1.M7 | Catálogos, colecciones, ejemplos y verificadores al día | 11 verificadores | 0 en todos |
| H1.S2.M1 a M5 | Lista, caso, decisión con motivo y confirmación, aviso a quien rechazó el descargo, menú y permiso | `yarn test:front --watch=false` | 1974 pruebas, 0 fallas |
| H1.S2.M6 y M7 | Teclado de punta a punta, foco y contraste; 360, 768 y 1280 en claro y oscuro, miradas | `playwright e2e/apelaciones.e2e.ts` | 5 de 5, sin reintentos |
| H1.S3.M1 | Recorrido con los 17 servicios reales y dos oficiales distintos | [recorrido-real.txt](./evidencia/recorrido-real.txt) | ver abajo |
| H1.S3.M2 | Regresión de garantía, auditoría, portal y simulador | [pruebas.txt](./evidencia/pruebas.txt) | 0 fallas |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Visto bueno de R4 (permisos y debido proceso) | R4 encontró el código conforme y pidió actualizar el catálogo de servicios, ya hecho. R2 aprobó la pantalla en `eec0052ab` | Su confirmación |
| CI | sin turno | F1, corrida 10 |

## Evidencia
```text
quien rechazó el descargo, en el portal   -> ve el caso, el aviso y ningún botón para decidir
quien rechazó el descargo, por HTTP       -> 422 AP-CU25-09, la apelación sigue PRESENTADA
otra persona, en el portal                -> una ACEPTADA (sanción REVOCADA) y una RECHAZADA (sanción FIRME)
resolverla otra vez                       -> 422 AP-CU25-10
el imputado / la organizadora del grupo   -> 403 · sin sesión -> 401
garantía apagada                          -> la pantalla lo dice y ofrece reintentar; al volver, carga
la persona, en su expediente              -> ve la decisión y el motivo
```
- Capturas (60): https://claude.ai/artifact/Cz9f5Qgp7aKb4phd9fRVeC (página privada).

## Seguridad (regla 90.6)
1. **Amenaza:** que quien sancionó resuelva la apelación de su propia decisión, o que alguien lea alegatos ajenos.
2. **Control:** el que ya existía en `ApelacionDelDescargo.resolver` y el disparador R-GAR-17. Lo nuevo solo lo anticipa: `impedimento` habla de
   quien pregunta y nunca dice quién resolvió el descargo. La lista y el expediente exigen `INCUMPLIMIENTO_RESOLVER`.
3. **Prueba:** `LecturaDeApelacionesWebTest`, `CU25LecturaDeApelacionesTest` y el recorrido real.
4. **Resultado:** 0 fallas. El alegato y el motivo no aparecen en los registros de garantía ni del gateway.
5. **Riesgo residual:** el portal no pide un segundo factor al resolver, igual que con los descargos (R14-03, abierta).

## No cubierto
- Lector de pantalla real: solo reglas automáticas, teclado y foco.
- Una lista con miles de apelaciones: no se midió. Se agregó sin índice nuevo.
- Que dos personas resuelvan la misma apelación a la vez desde dos pantallas. En el servidor gana la primera por la condición del cambio, y la segunda recibe AP-CU25-10; se probó una después de la otra.

## Desvíos del plan
- La lista no muestra el monto: en 768 px tapaba «Quién la resuelve». El monto está en el caso.
- La lectura del expediente pasó a una pieza común (`marco-del-expediente.ts`) y el formulario de decisión recibe sus textos. La
  pantalla de descargos usa las mismas piezas. Cambian dos cosas ahí: la confirmación dice solo la consecuencia de lo elegido y el foco va al resultado.
- El recorrido se armó con el guion del repo y la receta que pasó A1; su `mora_ciclo.py` no está subido.

## Riesgos residuales
- El portal necesita garantía 5.3.0: garantía se publica antes que el portal.
- Resolver una apelación no pide segundo factor (P3 de R4): `identidad` no tiene un acto para eso. Lo mismo pasa con los descargos.
- La base no impide dos descargos del mismo expediente (P3 de R4). El caso de uso sí: `presentarDescargo` bloquea el expediente y devuelve el que ya existe, así que la lista no repite filas.
- El botón de la confirmación dice «Resolver apelación» en los dos casos (P3 de R2): conviene «Aceptar» o «Rechazar».
- `EntradaResolucionDescargo` todavía admite un motivo vacío en el servidor. El portal no lo deja enviar. Queda fuera de este pedido.

## Decisiones y ambigüedades
- Un motivo vacío o de solo espacios ahora es 400. Ningún cliente del repositorio llamaba a la operación. R4 lo aceptó.
- El plazo vencido se marca y no impide resolver: la persona igual espera una respuesta. R4 lo aceptó.
