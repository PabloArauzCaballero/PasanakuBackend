> **AVANCE: 6 / 8 — 75,0 %.** (`python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-12-09-dec2-produccion-beta/PLAN.md`). Las 2 restantes están A MEDIAS: H2.S1.M3 (pausa en stack integrado) y H3.S1.M1 (inventario hecho, falta la firma de Pablo).

# Reporte — Producción = beta cerrada con pagos simulados (D30), límites del piloto (D31), parámetros provisionales (D32)

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec2-produccion-beta-20261209` (desde `origin/dev`, con `origin/dev` mergeado sin rebase)
- Peldaño de evidencia alcanzado: **TESTED** (tests dirigidos en verde contra Postgres real; no hay `VERIFIED` de punta a punta: no se levantó el stack ni se probó el arranque de producción real). Por regla 30 el trabajo no es «listo».
- Avance del plan de endurecimiento: 97 → **98 / 118** (H16.S1.M1 pasa a HECHO). Plan de correcciones: H3.S8.M6 pasa de BLOQUEADO a A MEDIAS (14 / 70 sin cambio).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `InterruptorDeDineroReal` (lectura estricta true/false, `exigirHabilitado` → `AP-CU99-07`) | `./gradlew :plataforma:comun-dominio:test --tests '*InterruptorDeDineroReal*'` | PASS, 12 tests · `evidencia/H1.S1.M1-interruptor.txt` |
| H1.S1.M2 | `aportes`: producción sin la propiedad no arranca; `false` arranca con la pasarela simulada; `modo=real` con `false` no arranca (`AP-CU99-07`); `true`+simulada no arranca; regla ArchUnit: todo adaptador real consulta el interruptor | `./gradlew :servicios:aportes:test --tests '*PasarelaConfiguracionTest' --tests '*ArquitecturaTest' --tests '*PasarelaSimuladaPerfilTest'` | PASS 6 + 9 + 5 · `evidencia/H1.S1.M2-aportes.txt` |
| H1.S1.M3 | Lista de verificación de despliegue de producción beta, sin secretos, con lo que falta para dinero real (todo de Pablo) | `grep -ci "password\|secret=\|token=" despliegue/PRODUCCION-BETA.md` | 0 coincidencias |
| H2.S1.M1 | Tope de grupos vivos (`AP-CU20-09`): el 10.º entra, el 11.º no; reintento idempotente no cuenta; tope 0 = pausa | `./gradlew :servicios:grupos:integrationTest --tests '*CU20LimiteDelPilotoTest' --tests '*CU20Test'` | PASS 3 + 20; con la llamada comentada 2 de 3 fallan · `evidencia/H2.S1.M1-grupos.txt` |
| H2.S1.M2 | Tope de personas con plaza (`AP-CU01-14`): la 100.ª entra, la 101.ª no; tope 0 = pausa | `./gradlew :servicios:identidad:integrationTest --tests '*CU01LimiteDelPilotoTest' --tests '*CU01Test' --tests '*CU01AltaSinDocumentoTest'` | PASS 2 + 20 + 5 · `evidencia/H2.S1.M2-identidad.txt` |
| H2.S1.M4 | Recorrido del plan de endurecimiento: H16.S1.M1 → HECHO; H16.S1.M2 → A MEDIAS; H12.S1.M2/M4, H14.S1.M1/M4/M5, H3.S1.M4 siguen A MEDIAS con el motivo de por qué no se cierran aquí; H15.* y H16.S1.M3/M4 siguen BLOQUEADO con su responsable | `python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-10-08-endurecimiento-integral/PLAN.md` | 98/118 |

Gates de CI corridos a mano (salida en `evidencia/gates.txt`): `testBarrido` OK, `verificar_criterios.py` sin divergencias (130 CU), `spotlessApply` OK, generadores de catálogo y gateway sin diff, `generar_compose.py [--coolify]` regenerado (solo las 3 variables nuevas), Arranque*/Arquitectura* de aportes, grupos e identidad en verde.

## A medias
### H2.S1.M3 (= endurecimiento H16.S1.M2) — Simulacro de pausa
- Qué anda: con `PILOTO_MAX_GRUPOS=0` / `PILOTO_MAX_PERSONAS=0` no entra ningún grupo ni cuenta nueva y lo existente conserva su estado (probado contra Postgres real).
- Qué no anda: no se ejercitó con el stack completo ni con pagos/cuotas en marcha; la pausa de ACTIVACIÓN de un grupo ya conformado (CU-69) no existe: el tope solo mira el alta.
- Qué falta exactamente: levantar el stack local integrado, pausar con grupos en curso y comprobar en el mayor que las obligaciones siguen identificadas; decidir con Pablo si «pausar activación» debe frenar CU-69.
- Dónde quedó: rama `claude/dec2-produccion-beta-20261209`, compila, pruebas dirigidas en verde.

### H3.S1.M1 (= plan-correcciones H3.S8.M6) — Inventario de parámetros
- Qué anda: `docs/trabajo/2026-11-21-plan-correcciones/evidencia/parametros-provisionales.md` (generado por `generar-parametros-provisionales.py`, que lee los seeders y los `application.yml` sin inventar nada): 189 valores de seeders, 7 parámetros sin valor, 68 claves de configuración, 4 literales en código, con valor, ruta:línea, procedencia declarada y columna de decisión.
- Qué no anda: nadie lo firmó. 112 de los 189 valores de seeders no declaran procedencia propia (el archivo lo marca así, no lo rellena).
- Qué falta exactamente: que Pablo complete «Decisión» y la firma (fuente: Pablo, fecha); Cumplimiento confirma después.
- Dónde quedó: solo documentación.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| endurecimiento H15.S1.M1–M5 | BLOQUEADO | Pablo: asesor jurídico, proveedores, capital, responsable fiscal, adaptador real con sandbox oficial |
| endurecimiento H16.S1.M3 | BLOQUEADO | Pablo/Dirección: período y métricas de ampliación, piloto real en marcha |
| endurecimiento H16.S1.M4 | BLOQUEADO | Depende de un piloto realizado |

## Evidencia
`docs/trabajo/2026-12-09-dec2-produccion-beta/evidencia/`: `H1.S1.M1-interruptor.txt`, `H1.S1.M2-aportes.txt`, `H2.S1.M1-grupos.txt`, `H2.S1.M2-identidad.txt`, `gates.txt`.

## No cubierto
- Arranque real de `aportes` en perfil `production` (solo `ApplicationContextRunner` y los `Arranque*Test`); no se desplegó nada.
- El interruptor solo gobierna la pasarela de `aportes`. `nucleo-financiero` y `entregas` ya tienen sus propias guardias de producción (modo prueba prohibido) y NO se tocaron: con la beta cerrada, cómo cobra/desembolsa el simulador en esos dos servicios en producción sigue por definir.
- En producción los endpoints de simulación de pago son solo `local/test`: la beta cerrada no tiene hoy cómo simular un pago desde la app (decisión de producto pendiente).
- Tope de personas: no hay prueba de concurrencia real (hay candado `pg_advisory_xact_lock`, sin test de carrera). Ídem tope de grupos.
- Límite de exposición en dinero del piloto: D31 no lo define; no se inventó.
- Sin capturas ni UI: el cliente no muestra aún `AP-CU20-09` / `AP-CU01-14` con mensaje propio (el servidor ya devuelve el 422 con mensaje legible).

## Desvíos del plan
- Los tests nuevos se nombraron `CU20LimiteDelPilotoTest` / `CU01LimiteDelPilotoTest` (no `LimiteDePiloto…`): el corredor de Gradle solo les da contenedor y timeout largo si calzan con `CU*Test`; los `DisplayName` empiezan con «Rechaza…»/«Reintento…» por el gate `verificar_criterios.py`.
- Códigos finales: `AP-CU20-09` (el plan decía `-07`, ya usado), `AP-CU01-14`, `AP-CU99-07`.

## Riesgos residuales
- **Despliegue de TEST/producción desde `docker-compose.coolify.yml`**: el compose trae por omisión `PILOTO_MAX_GRUPOS=10` y `PILOTO_MAX_PERSONAS=100`. Un TEST que ya supere 10 grupos vivos o 100 cuentas con plaza dejará de crear nuevos hasta que se suba la variable. Cualquier otro entorno que arranque `aportes` fuera de local/test sin `DINERO_REAL_HABILITADO` falla (diseño).
- «Plaza» cuenta cuentas no dadas de baja (incluye pendientes de verificación), más estricto que «alta aprobada».

## Decisiones y ambigüedades
- A1 «grupo activo» = todo grupo no terminal (incluye BORRADOR); se cuenta al crear. Confirma: Pablo.
- A2 «persona con alta aprobada» = cuenta con plaza (ACTIVO, PENDIENTE_VERIFICACION, INCOMPLETO_KYC, SUSPENDIDO, BLOQUEADO_SEGURIDAD), sin personal interno; se controla al abrir la cuenta. Así las ACTIVO nunca pasan de 100. Confirma: Pablo.
- A3 el interruptor cubre la pasarela de `aportes` (único adaptador real previsto). Confirma: Pablo.
- Parámetros 10 / 100 / dinero real apagado: fuente Pablo, D31/D30, 2026-12-09, PROVISIONALES hasta confirmación de Cumplimiento.
