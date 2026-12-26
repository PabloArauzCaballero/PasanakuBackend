---
tags:
  - arquitectura
  - adr
  - contabilidad
  - backoffice
titulo: "ADR-091 — Libro de asientos del backoffice: lectura en el dueño del mayor y control que parte de los movimientos"
estado: propuesta
fecha: 2026-12-25
---

# ADR-091 — Libro de asientos del backoffice

> Pedido del usuario (2026-12-25): que toda operación tenga su asiento contable visible en el backoffice.

## Contexto

Los asientos viven en `nucleo_financiero` y ningún operador los veía, salvo en la ficha de una recarga. No todas las
operaciones generan asiento: la transferencia entre personas, la inversión y su rescate no lo hacen. Y las que sí, se
enlazan de más de una forma: el movimiento nace con su asiento, el asiento llega después por evento, o uno solo cubre
varios movimientos.

## Decisión

1. **La lectura vive en `nucleo-financiero`**, dueño del mayor (regla 98.1.1). `erp` no copia asientos.
2. **El control parte de los movimientos de billetera, no de los asientos.** Un asiento que falta no aparece en ningún
   listado de asientos.
3. **«Falta» y «todavía no genera asiento» son dos respuestas distintas.** La lista de tipos sin regla es cerrada
   (`SituacionContable`): un tipo nuevo se informa como faltante hasta que alguien decida lo contrario.
4. **La entrega se cruza en el backoffice.** `nucleo-financiero` no puede saber que un evento no llegó. La pantalla pide los
   desembolsos acreditados a `entregas` y pregunta cuáles están en el libro. Ningún servicio lee la base del otro.
5. **Exportar exige más que leer** (`CONTABILIDAD_ERP_REPORTES`), tiene tope y no se recorta. Usa un permiso que ya
   existía: ese ya lo tienen Contabilidad y Auditoría.
6. **El rastro de lectura se escribe como sistema.** Con el rol de la sesión, un operador que no ve billeteras ajenas dejaría un
   rastro que dice que se leyó a sí mismo.
7. **Leer el libro tiene su propio permiso, `CONTABILIDAD_LIBRO_LEER`.** `AUDITORIA_LEER` es el de la bitácora y lo tienen 16
   roles, entre ellos sistemas, identidades, fraude y seguridad: con él, todos verían cada importe del mayor. El nuevo lo reciben
   `CONTABILIDAD`, `FINANCE_MANAGER`, `TESORERIA`, `AUDITOR_INTERNO` y `AUDITOR_READONLY` (supuesto a confirmar por el usuario).
   `SUPER_ADMIN` **conserva** la lectura que ya tenía: sacarle algo está reservado al sí expreso del usuario. Es solo leer, deja el mismo
   rastro, no puede exportar y no le abre la sección Contabilidad del menú, que tampoco tenía. Los otros diez cargos que leían el libro
   con `AUDITORIA_LEER` dejan de hacerlo.
8. **`REVERSADO` no se muestra crudo.** En la base marca al contra-asiento (R-AUD-11); la pantalla usa vigente,
   reversado y reversa, sacados de los enlaces.

## Motivo

El control es útil solo si encuentra lo que no está. Las pruebas de asientos que pide la auditoría (ISA 240) parten de que la
población esté completa: por eso la comparación se hace contra las operaciones.

## Alternativas descartadas

- **Réplica del libro en `erp`:** dos fuentes para el mismo número (regla 91.1.5).
- **Trabajo nocturno que guarde los faltantes:** otra tabla que puede quedar vieja; la consulta con rango de fechas responde al
  momento.
- **Que `entregas` avise sus faltantes:** agrega un contrato entre servicios para algo que la pantalla resuelve con dos lecturas.

## Consecuencias

- Cuando Contabilidad defina el asiento de un tipo, hay que sacarlo de la lista de `SituacionContable`: si no, el control lo
  seguiría disculpando.
- Coberturas, comisiones y castigos de otros servicios cuyo evento no llegó **no** los ve este control.
- El rango del control tiene un tope de 366 días.

## Cómo se verifica

`CU192OperacionTest`, `CU192ControlTest` y `CU193ExportarTest`, con el rol real `svc_nucleo_financiero`; `ControlContableWebTest`
para la matriz negativa.
