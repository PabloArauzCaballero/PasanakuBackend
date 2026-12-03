# H4.S1.M4 — Contraste de la decisión del 2026-12-02 con la matriz del lote C

Fuente: `inventario/propuesta.md` de la rama `claude/kong-c-inventario` (PR #570, peldaño `DISCOVERED`; revisor lanzado
2026-12-03 02:29 UTC). Verificación propia del orquestador, comandos abajo.

| Separación aprobada | Veredicto del lote C | Contraste | Resultado |
|---|---|---|---|
| `kyc` (de `identidad`) | **Propone `kyc`** (C1), criterios 98.7 (a)+(b)+(c), y unificar lo que hoy está partido entre `identidad` y `cumplimiento`. Lo ubica último en su lista: riesgo alto, después del MVP y de las correcciones 1, 2 y 4 | **Confirma** | Sigue, con el orden que propone C |
| `pagos` (de `aportes`) | **No conviene** (C4): obligación y pago se escriben en la misma transacción; separarlos vuelve saga una operación de dinero. ~~El ingreso de webhooks ya está en una biblioteca común (ADR-058 RM-04).~~ **Corrección (2026-12-03, revisor del lote C, F1):** ADR-058 lo *pide*, pero no existe: `plataforma/comun-web` tiene 0 archivos con «webhook»; el webhook vive en `servicios/aportes`. La conclusión sigue en pie por la transacción única, no por la biblioteca. `qr_cobro`, `orden_cobro`, `intento_pago` y `extracto_bancario` no se usan en `main` | **Contradice** | Vuelve a Pablo (regla de H4) |

## Verificación propia del orquestador

```text
$ sed -n '40,60p' servicios/aportes/.../aplicacion/CU21CobrarAporte.java | grep -nE 'Transactional|Repositorio'
5:    private final ObligacionRepositorio obligaciones;
6:    private final PagoRepositorio pagos;
19:    @Transactional
$ grep -rln 'PasarelaDePagos\|VerificadorDeFirmaWebhook' servicios/*/src/main plataforma/*/src/main | cut -d/ -f1-2 | sort | uniq -c
   8 servicios/aportes
```

Corrige una afirmación del orquestador del 2026-12-02 («la pasarela la necesitan también recargas y desembolsos»): no estaba
verificada, y el código de hoy solo la usa en `aportes`.

## Lo nuevo que trae el lote C (fuera de la decisión original)

Hay correcciones de frontera que no crean servicios, con violaciones de reglas citadas:
1. Lecturas de esquema ajeno (98.1.1): `erp`, `cumplimiento` y `publicidad`.
2. Niveles invertidos (ADR-037): servicios N1 que llaman en sincrónico a N2.
3. Eventos con consumidor y sin productor, y desvío de ADR-040.
4. Tablas AML huérfanas en `auditoria` → `cumplimiento`.
5. Dueño del mercado de turnos.

Quedan para decisión de Pablo. El revisor del lote C las verifica.
