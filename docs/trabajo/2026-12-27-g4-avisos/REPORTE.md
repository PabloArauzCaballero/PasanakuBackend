> **AVANCE: 18 / 18 — 100 %.**

# Reporte — Avisos, límite restante y vigilancia

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-g4-avisos-20261227`, desde `b192dbb85`, con `dev` (`4d162bbba`) unida. Sin PR abierto.
- Peldaño: `TESTED`. Nada de esto se desplegó.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1, M2 | La consulta respeta la baja general; las pruebas de notificaciones corren con su rol de base (#1117) | las cuatro suites del módulo y `verificar_rol_real.py` | PASS: 731 casos, 0 fallas; 47 de 47 operaciones · [pieza-1](./evidencia/pieza-1.txt) |
| H1.S2.M1–M3 | El rechazo trae `disponible` y `moneda` en el detalle; el importe sale del texto y del evento (#1180) | `:servicios:nucleo-financiero`, en tandas | PASS · [pieza-2](./evidencia/pieza-2.txt) |
| H1.S3.M1, M2 | `identidad` firma el acto nuevo, y para notificaciones ningún otro (#986) | `:servicios:identidad:test webTest contractTest` e integración de step-up | PASS: 685 casos, 0 fallas. Sin el acto fallan 2; con la lista abierta de más, falla la negativa · [pieza-3](./evidencia/pieza-3.txt) |
| H1.S3.M3 | La pantalla ofrece pedir, aprobar y rechazar (#986) | Vitest de Sistemas y Playwright, 3 anchos × 2 temas | PASS: 368 y 13 de 13 · [pieza-3](./evidencia/pieza-3.txt) |
| H1.S4.M1, M2 | Cinco pruebas de la app en Chrome y límite de tiempo en cada trabajo propio (#1050) | `test:navegador` y comparación con la base | PASS: 5 de 5; solo cambió lo buscado · [pieza-4](./evidencia/pieza-4.txt) |
| H1.S5.M1, M2 | ALR-67 vigila el control diario del ERP; lo que nadie mide no pasó (#1112) | `ensayo_metricas.py` con `promtool` y los contratos de alarmas | PASS: 10 casos nuevos y 13 contratos, 0 fallas · [pieza-5](./evidencia/pieza-5.txt) |
| H1.S6.M1, M2 | Generados al día y verificadores, con `dev` unida | `regenerar.sh --rapido` y `scripts/verificar_*.py` | PASS: los 17 (el de frontend, con los tokens generados) · [verificadores](./evidencia/verificadores.txt) |
| H1.S7.M1–M5 | Los cinco avisos de la revisión, corregidos | pruebas por módulo, `promtool`, Vitest y navegador | PASS; sin cada arreglo, su prueba falla · [revision](./evidencia/revision.txt) · [alarma](./evidencia/revision-alarma.txt) |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
Salidas en [`evidencia/`](./evidencia/). Cada pieza tiene su corrida sin el cambio, que falla, y con el cambio.

### Seguridad: la lista de actos que `identidad` firma
| Amenaza | Control | Prueba | Resultado |
|---|---|---|---|
| Que se firme otro acto para `aportaya-notificaciones` | Par exacto (acto, servicio) en una lista cerrada | Recorre todos los actos de dinero, sin dinero y de gobierno, con y sin importe | ver [pieza-3](./evidencia/pieza-3.txt) |
| Que el acto nuevo sirva para otro servicio | La audiencia sale del acto | Cinco audiencias rechazadas; el verificador de referencia de núcleo rechaza la evidencia | ídem |
| Que un participante lo pida | Solo rol de operador | 403 en los 26 actos | ídem |
| Que la firma de un pedido sirva para otro sobre el mismo proveedor | Quien propone firma una huella de proveedor, acción y prioridad, que notificaciones vuelve a calcular; quien aprueba firma el cambio, que no se puede editar | `CU83FirmaDelPedidoTest`, `RecursoDelPedidoTest` y su par en la pantalla | [revision](./evidencia/revision.txt) |

Riesgo residual: identidad firma la huella sin saber qué dice; quien la interpreta es notificaciones. El motivo no entra en la huella.

### Revisión independiente (sobre `258e9198c`: apta con avisos)
| Aviso | Arreglo | Prueba que falla sin él |
|---|---|---|
| #986 · la firma no decía el sentido | Recurso = huella del pedido, versión 1.8.0 de notificaciones | `CU83FirmaDelPedidoTest` |
| #1117 · la consulta miraba solo los canales encendidos | Cuentan las bajas de todos los canales, en una sola consulta | `CU80PedidosConRolRealTest`, con SMS y WHATSAPP |
| #1180 · la prueba del evento pasaba siempre | Se mira el evento guardado, por `cabeDentroDe` | `CU40EventoDeRechazoTest`, si el importe entra al evento |
| #1112 · un reinicio callaba la alarma | `increase()`, y erp publica cada contador en cero al arrancar | tres casos nuevos del ensayo y `CU104PuestaAlDiaTest` · [revision-alarma](./evidencia/revision-alarma.txt) |
| #1050 · límites cortos | codigo 45 y portal-socios 60. Con 480 corridas apareció otro: seguridad, 60 | [pieza-4](./evidencia/pieza-4.txt) |

## No cubierto
- Las pruebas de `identidad` corrieron con `dev` unida. Las completas de notificaciones y nucleo-financiero son de antes de unirla; `dev` no
  tocó esos dos servicios, y después se repitieron 24 casos de los dos, en verde.
- Después de la revisión se repitieron las pruebas unitarias, web y de contrato de notificaciones enteras, y su integración solo en CU-80, CU-82 y CU-83.
- El ciclo de dos personas por HTTP, con `identidad` y `notificaciones` reales, no se repitió sobre esta base. La pantalla se probó contra un
  servidor simulado.
- La app todavía no muestra `disponible`: dice que se superó el límite, sin la cifra.
- El paso nuevo de CI no corrió en GitHub: se ejecutó el mismo comando en un contenedor.
- ALR-67 se probó con series inventadas, no con `erp` levantado.

## Desvíos del plan
- **Alarmas del almacén: no pasan.** Consultaban `aportaya_almacen_fallas_total`, que ningún servicio publica.
- **De las del ERP pasa una sola.** Lo informado y sin asiento ya lo ve ALR-59 a los 30 minutos; ALR-67 cubre lo que esa no puede ver.
- **notificaciones pasa a 1.8.0**, no a 1.7.0: la base ya va por 1.7.1. No cambia la forma; cambia qué firma quien propone un cambio.
- **Los límites de tiempo no son los de #1050:** los trabajos se repartieron desde entonces. Van con lo medido hoy, cerca del doble de la corrida
  más larga. `e2e` conserva 120 porque no tiene corridas; `dependencias` llama a un flujo ajeno y no admite límite.
- #1180 no miraba las ventanas sin operaciones por hacer: ahora ahí queda 0.00.
- CU-80 gana tres criterios, uno por prueba nueva. No se trajeron los documentos de trabajo de los PR de origen.
- Hay más de un commit por pieza: se subió a medida que avanzaba y no se reescribió la rama.
- Dos corridas pasaron de los 6 minutos pedidos: 9 min 37 s y 6 min 10 s.

## Riesgos residuales
- Un cliente que leía el importe en el texto deja de verlo. Se buscó en la app y en el backoffice: ninguno lo hacía.
- El backoffice que ofrece los cambios necesita `identidad` 2.40.0 y `notificaciones` 1.8.0. Si sale antes, pedir un cambio falla sin aplicar nada.

## Decisiones y ambigüedades
| Tema | Qué se hizo | Quién decide |
|---|---|---|
| Umbral de ALR-67 (26 horas, severidad ALTA) y a quién escala | Igual que ALR-15; escala a Contabilidad | Operaciones y Contabilidad |
| Medidas del almacén de archivos | Sin alarma hasta que alguien las publique | Plataforma |
| Mostrar `disponible` en la app | Queda como dato del contrato | Producto |
