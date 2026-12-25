> **AVANCE: 7 / 7 — 100 %.**

# Reporte — Una persona con la cuenta suspendida puede pedir ayuda a soporte

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e5-soporte-20261225-h15`, encima de #983
- Peldaño de evidencia alcanzado: `TESTED`. El servidor, contra PostgreSQL real; la pantalla, contra un servidor simulado.

**Está apagado en todos los entornos.** CU-134, decisión A-4 (Pablo, 2026-11-26), deja bloqueado reclamar con la cuenta suspendida, y encenderlo
cambia esa decisión: le toca al usuario.

Encendido, la persona suspendida abre, lee y contesta sus propios casos. Todo lo demás responde 403. Quien la atiende ve un
aviso para no hablar del motivo y un texto listo, que no se manda solo.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Nueve rutas abiertas, todas de soporte, y ninguna más | `CuentaSuspendidaListaCerradaTest` | PASS |
| H1.S1.M2 | Con el interruptor apagado, 403 AP-SEG-02. Encendido, siguen cerrados subir fotos, cerrar el caso, el chat del marketplace y la bandeja | `CuentaSuspendidaEnSoporteWebTest` | PASS |
| H1.S1.M3 | Tope de casos en 24 horas: 429 AP-CU160-09 con `Retry-After`; contestar no cuenta; seis a la vez dejan entrar dos | `CU160CuentaSuspendidaTest` | PASS |
| H1.S1.M4 | La marca le llega al operador y nunca a la persona | `CU160CuentaSuspendidaTest` | PASS |
| H1.S2.M1 | Aviso en la ficha del caso | `pantalla-de-ticket.spec.ts` | PASS |
| H1.S2.M2 | «Usar este texto» no borra lo escrito ni manda nada | `pantalla-de-ticket.spec.ts` | PASS |
| H1.S2.M3 | Se ve bien en 3 anchos y 2 temas | `playwright test e2e/soporte` | PASS, 10 de 10; capturas miradas |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| La pantalla de la app | De E4, en su rama `-h6` | Que lea esta punta |

## Evidencia
```text
./gradlew :servicios:conversaciones:{test,integrationTest,webTest,contractTest} :plataforma:comun-web:test --continue
BUILD SUCCESSFUL · test 23 · integrationTest 172 · webTest 136 · fallas 0
yarn ng test (backoffice)            324 archivos, 1992 pruebas en verde
esquema desde test y desde dev, dos veces cada uno: igual a una base nueva, salvo el orden de las columnas
```
- Artifact de capturas: ninguno todavía; van adjuntas al PR.

## Seguridad
- **Amenaza:** que la sesión restringida llegue a algo ajeno o de más, y que alguien del equipo le cuente a la persona por qué la suspendieron.
- **Control:** la guardia de `comun-web` niega lo que no está anotado; la prueba enumera la lista. El dueño del caso sigue saliendo de la consulta: el ajeno es 404. `conversaciones` no recibe el motivo, así que no lo puede mostrar.
- **Riesgo residual:** el texto libre no se puede impedir. El operador con permiso para ver la ficha de participantes puede conocer el motivo por ahí; el aviso le pide que no lo diga.

## No cubierto
- Los E2E completos del backoffice: se corrieron los de soporte. Se corren todos antes de pedir CI.
- La sesión restringida real emitida por `identidad` contra este servicio desplegado.

## Desvíos del plan
- El texto para la persona no menciona el descargo: hay suspensiones que la app tampoco le explica, y nombrarlo las distinguiría.

## Riesgos residuales
- Si suspenden a alguien que no volvió a entrar a su caso, el aviso todavía no aparece. Y la marca de la sesión puede tardar unos minutos en aparecer o irse, hasta que se renueva.

## Decisiones y ambigüedades
- El aviso es el mismo para toda suspensión. Separar las de seguridad o cumplimiento ya le contaría el motivo a quien atiende.
- El tope de 3 casos en 24 horas es un valor de prueba. Lo confirma el usuario.
- `CUENTA_SUSPENDIDA_PIDE_SOPORTE` nace apagada en desarrollo, TEST y producción por A-4. Los dos estados están probados en `CuentaSuspendidaEnSoporteWebTest`.
- Subir fotos y cerrar el caso quedan cerrados: el pedido fue crear, leer y contestar.
