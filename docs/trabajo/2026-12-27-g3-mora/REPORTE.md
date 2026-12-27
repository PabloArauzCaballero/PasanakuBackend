> **AVANCE: 12 / 13 — 92 %.**

# Reporte — Mora, tope del recargo por grupo y grupo perfecto

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-g3-mora-20261227` · Base: `b192dbb85`
- Destino: la tanda siguiente a la del domingo. Peldaño de evidencia: `TESTED`. Falta CI y verlo con los servicios levantados.

## Qué hace cada pieza
1. **Expediente solo a quien debe (R-GAR-30, R-GAR-31).** El aviso de mora entra a una cola propia de `garantia`, una fila por cuota. El
   expediente se abre, se le vuelve a preguntar a `aportes` y recién entonces se avisa y se muestra. Guarda la moneda de lo que se debía.
2. **Tope del recargo por grupo (R-GRP-24).** Cada grupo fija su tope al crearse, en su moneda, hasta 100. Sin tope propio rige el de la
   política general, leído en la moneda del grupo. La tasa y el límite de la cuota (R-GRP-22) no cambian.
3. **Grupo perfecto.** Un ciclo que cierra con un descargo abierto queda pendiente y se revisa cada hora hasta que el expediente se cierre.

## Completado
| ID | Qué se logró | Prueba |
|---|---|---|
| H1.S1.M1 | `aportes` informa saldo exigible, días, fin de gracia y pago en curso | `CU67ObligacionParaDeclaracionTest`, pacto en los dos lados |
| H1.S1.M2 | La cola de avisos y la confirmación antes de avisar | `CU25ColaDeAvisosDeMoraTest`, `CU25AbrirYConfirmarTest` |
| H1.S1.M3 | Se conservan `aFavor.aplicar` y la lectura de la apelación | suite CU-25 |
| H1.S1.M4 | El pago antes, en medio y después de abrir; y un pago confirmándose | `CU25PagoMientrasSeAbreTest`, con `aportes` real |
| H1.S1.M5 | Avisos repetidos y fuera de orden: un expediente, un aviso | `CU25AvisosDeMoraKafkaTest` |
| H1.S1.M6 | Lo que resolvió la versión anterior no se repite | `CU25AvisosDeMoraKafkaTest` |
| H1.S1.M7 | El esquema sobre una base existente, dos veces y por dos caminos | [evidencia](./evidencia/esquema-sobre-base-existente.txt) |
| H1.S1.M8 | El expediente guarda la moneda | `CU25AbrirYConfirmarTest` |
| H1.S2.M1 | `grupos` recibe, valida y guarda el tope; queda en el reglamento | `CU20TopeDelRecargoTest` |
| H1.S2.M2 | El tope viaja en `grupo_iniciado`; en marcha no cambia | `CU69TopeDelRecargoAlIniciarTest`, `PactoGrupoIniciadoTest` |
| H1.S2.M3 | `aportes` crea la política del grupo y calcula con ella | `CU21TopeDelGrupoTest` |
| H1.S3.M1 | El logro queda pendiente y se retoma | `GrupoPerfectoPendienteResilienciaTest` |

## A medias
ninguna

## Pendiente
| ID | Por qué | Siguiente acción |
|---|---|---|
| H1.S2.M4 | Este entorno no tiene Flutter | Regenerar el cliente Dart de `grupos` y sumar al alta el campo del tope, con «hasta 100» visible y el error AP-CU20-11 |

## Evidencia
Las pruebas corren con PostgreSQL real y el rol de cada servicio; la cola de avisos, con Kafka real.

```text
modulo          unitarias  web  integracion  rojos
aportes               140  177          521      0
garantia              185  110          356      0   (158 de CU-25 y 198 del resto, en dos corridas)
grupos                160  265          506      0
transparencia          67   82          238      0
```
- Sin el cambio, las pruebas nuevas fallan: [sin-el-cambio.txt](./evidencia/sin-el-cambio.txt).
- `prueba_humo.sql` en una base nueva: 198 OK, 0 fallas. `regenerar.sh --rapido`: nada por cambiar.
- `verificar_*.py`: 16 de 17 en verde. `verificar_frontend.py` pide `packages/tokens/generado/tokens.css`, un archivo que este entorno no genera.

## Dinero (regla 91.6)
Ninguna pieza cambia un asiento. **Idempotencia:** una política por grupo y una fila por cuota, con índice único. **Cuadre:** topes
distintos, dólares y cuota menor que el tope. **Redondeo:** el de siempre. **Reversa:** no cambia.

## Cambios de base y de contrato
- Tablas: `garantia.aviso_de_mora`, `transparencia.logro_pendiente`.
- Columnas, todas opcionales: `registro_incumplimiento.reemplaza_a_id` y `.moneda`, `historial_estado_incumplimiento.motivo_anulacion`,
  `grupo.tope_recargo_mora`.
- Reglas: R-GAR-30, R-GAR-31, R-GRP-24. R-GRP-23 no se usa: la tienen otras ramas.
- Contratos: `aportes` 4.12.0, `garantia` 5.8.0, `grupos` 3.12.0 (campo opcional `topeRecargoMora`, error AP-CU20-11). El evento
  `grupo_iniciado` suma `topeRecargoMora`, opcional.

## Orden de despliegue
1. Correr `despliegue/diagnosticos/topes_de_recargo_fuera_del_maximo.sql`: tiene que volver vacío. Después, el esquema.
2. `aportes`.
3. `garantia`, `grupos` y `transparencia`, en cualquier orden.

## No cubierto
- Los servicios levantados juntos, y la app.
- `RecargoPorMora` de `garantia` (modelo A) calcula con su propio tope. Hoy nada lo llama; antes de encenderlo tiene que leer el del grupo.

## Desvíos del plan
La pieza 2 cambió por decisión de la persona dueña. Las tres piezas se subieron por avances, así que no hay un único commit por pieza.

## Riesgos residuales
Un grupo que arranca con `aportes` todavía en la versión anterior pierde su tope propio y queda con el general: por eso `aportes` va antes.

## Decisiones y ambigüedades
- Supuestos a confirmar: el tope se fija al crear el grupo; en marcha no cambia; tiene que ser mayor que cero.
- Quien no fija tope usa 100 en la moneda de su grupo: en un grupo en dólares son 100 dólares.
