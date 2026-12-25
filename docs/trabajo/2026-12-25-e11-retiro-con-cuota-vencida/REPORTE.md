> **AVANCE: 5 / 6 — 83,3 %.**

# Reporte — Con una cuota vencida nadie sale del grupo sin pagarla (E11)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h14` (sobre -h12, el reparto del cierre)
- Peldaño de evidencia alcanzado: `TESTED`, con PostgreSQL y el rol real de cada servicio. No se recorrió con los servicios levantados.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `aportes` informa lo vencido por fecha de La Paz: lo de ayer sí, aunque esté en gracia; lo de hoy no | `*CU21CuotasDelRetirado*` | PASS |
| H1.S1.M2 | El retiro se rechaza con AP-CU65-06 y el importe. La persona sigue en el grupo con su cupo; al pagar, puede irse | `*CU65RetiroConCuotaVencida*` | PASS |
| H1.S1.M3 | Si `aportes` no responde, no se retira a nadie (503, AP-CU65-07) | `*GruposRetiroWebTest*` | PASS |
| H1.S1.M4 | El traspaso tampoco la saltea, ni siquiera en gracia | `*TraspasoKycDelEntranteWebTest*` | PASS |
| H1.S1.M5 | Si alguien agrega otro camino que saque a una persona, una prueba falla | `*SalidasDelGrupo*` | PASS |

## A medias
### H1.S1.M6 — Regresión, controles y PR
- Qué anda: `grupos` 842 y `aportes` 674 pruebas, 0 fallos y 0 salteadas; los controles de documentación, seguridad y roles.
- Qué no anda: no hay PR.
- Qué falta exactamente: que F1 dé el turno y confirme las versiones de contrato (`aportes` 3.1.0, `grupos` 3.5.0), y abrir el PR.
- Dónde quedó: rama subida, compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| La app: ver cuánto debe, pagar y hablar con soporte | Rama siguiente | Nada; depende de la pantalla de tickets de #983 |
| Descontar la cuota del reparto en vez de exigirla | PRODUCCIÓN | El contrato de `garantia`, con E4 |

## Evidencia
- `evidencia/regresion.txt`: conteos y tres mutaciones, cada una detectada por su prueba.
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- El recorrido con los servicios reales levantados.
- La medianoche exacta: si cambió el día entre la consulta y la escritura se pide de nuevo (AP-CU65-05). Un período que abre en ese mismo
  instante lo cubre el control que ya existía de cuotas sin confirmar.

## Desvíos del plan
- El plan pedía revisar expulsión, cierre de cuenta y bloqueo. Expulsión y reemplazo no existen en `grupos`. El cierre de la billetera y el
  de la cuenta ya se rechazan mientras la persona siga en un grupo. El bloqueo no la saca del grupo. Por eso el control es una lista cerrada.

## Riesgos residuales
- Una cuota con el pago en proceso sigue contando como vencida hasta que se acredita: la persona espera unos segundos y vuelve a pedirlo.
- `aportes` tiene que desplegarse antes que `grupos`. Con un `aportes` anterior, `grupos` toma la mora como vencido y no ve lo que está en
  gracia.

## Decisiones y ambigüedades
- Quien ya cobró sigue recibiendo AP-CU65-02, con todo lo que le falta aportar: es más que la cuota vencida, y ningún código cambia de
  significado.
- Regla provisoria para TEST, decidida por la orquestadora. La definitiva se confirma antes de producción.
