---
tags:
  - moc
  - indice
titulo: "AportaYa — modelo de datos"
entidades: 477
relaciones_fk: 909
modulos: 14
---

# AportaYa — Índice

> [!abstract] Qué es esta bóveda
> El modelo de datos completo del sistema, navegable como grafo. Cada tabla y
> cada clave foránea es una nota, enlazada con las demás, para poder recorrer
> el modelo por relaciones en vez de leer nueve diagramas sueltos.

## Cómo está organizada

```
docs/
├── Index.md                 ← estás acá
├── Modelos/
│   ├── Entidades/           ← una nota por tabla (477), en 14 carpetas
│   │   ├── 01 - Identidad, Usuarios y Seguridad/
│   │   ├── 02 - Grupos, Cupos, Turnos y Gobernanza/
│   │   └── ...
│   └── Relaciones/          ← una nota por clave foránea (909), en 14 carpetas
│       ├── 01 - Identidad, Usuarios y Seguridad/
│       └── ...
├── CasosDeUso/              ← un caso de uso por flujo (171), con criterios de aceptación
├── Cumplimiento.md          ← matriz normativa ASFI · UIF · BCB · SIN · ISO
├── Restricciones.md         ← catálogo de restricciones con DDL
└── entidades/               ← justificación de negocio + diagramas .puml
```

| Carpeta | Qué contiene | Índice |
| --- | --- | --- |
| **Entidades** | Una nota por tabla, agrupadas en una carpeta por módulo: columnas, claves, FK salientes y entrantes, entidades vecinas y las notas del diagrama. | [[_Entidades]] |
| **Relaciones** | Una nota por FK, agrupadas por el módulo de la tabla de origen: destino, cardinalidad, si es opcional y si cruza módulos. | [[_Relaciones]] |
| **entidades/** | Por qué existe cada entidad, a nivel de negocio y de sistema. Un documento por módulo. | [[entidades/README\|Fichas de negocio]] |
| **Cumplimiento** | Contraste requisito por requisito contra ASFI, UIF, BCB, SIN e ISO, con estado y brechas abiertas. | [[Cumplimiento]] |
| **Casos de uso** | Cómo se ejecuta cada flujo: pasos, tablas, validaciones, evidencia y criterios de aceptación. | [[_CasosDeUso]] |
| **Restricciones** | Las reglas que la base de datos hace cumplir, con su DDL y la norma que las obliga. | [[Restricciones]] |

## Los cinco registros que conviene entender primero

Casi todo el modelo se explica con cinco ideas. Si vas a leer solo cinco notas, que sean estas:

1. **[[obligacion_aporte]]** — el eje del dinero. La cubre el fondo, la deduce la entrega y la puntúa la reputación.
2. **[[registro_incumplimiento]]** — el incumplimiento como expediente, no como bandera.
3. **[[asiento_contable]]** — doble partida: nada se edita, todo se reversa.
4. **[[transaccion_billetera]]** — el saldo no se guarda: se deriva de un libro append-only con partida doble interna.
5. **[[concepto_tarifa]]** — la política de cobro completa en seis columnas: se cambia con un seeder, no con un despliegue.

## Módulos

| # | Módulo | Foco de negocio | Tablas | FK | Fichas |
| :-: | --- | --- | --: | --: | --- |
| 01 | Identidad, Usuarios y Seguridad | Saber con certeza a quién le estás confiando plata ajena | 46 | 80 | [[01_identidad_usuarios\|negocio]] |
| 02 | Grupos, Cupos, Turnos y Gobernanza | Reglas del juego, orden de cobro y decisiones colectivas | 29 | 51 | [[02_grupos_turnos\|negocio]] |
| 03 | Aportes, Pagos QR y Conciliación | Que "pagué" signifique "el banco lo confirmó" | 38 | 68 | [[03_aportes_pagos_qr\|negocio]] |
| 04 | Entregas de Fondo | Que la bolsa llegue completa, a la persona correcta, una sola vez | 16 | 34 | [[04_entregas_fondo\|negocio]] |
| 05 | Notificaciones y Comunicaciones | WhatsApp como canal real de cobro, sin spam ni doble aviso | 24 | 34 | [[05_notificaciones\|negocio]] |
| 06 | Transparencia y Reputación | Que nadie tenga que "creerle" al organizador | 20 | 26 | [[06_transparencia_reputacion\|negocio]] |
| 07 | Organizador y Automatización | Administrar es un rol, no un negocio: el organizador no cobra ni custodia | 8 | 13 | [[07_organizador_automatizacion\|negocio]] |
| 08 | Garantía, Incumplimiento, Cobranza y Sanciones | El grupo no se detiene, pero la deuda no se perdona sola | 38 | 103 | [[08_garantia_incumplimiento\|negocio]] |
| 09 | Auditoría, Reportes y Cumplimiento | Poder demostrar todo lo anterior ante un reclamo o un regulador | 32 | 25 | [[09_auditoria_reportes\|negocio]] |
| 10 | Billetera, Custodia y Dinero Electrónico | El saldo no se guarda: se deriva, y todos los días cuadra contra el banco | 39 | 91 | [[10_billetera_custodia\|negocio]] |
| 11 | Tarifas, Comisiones, Impuestos y Facturación | La política de cobro es dato, no código: se cambia con un seeder | 32 | 72 | [[11_tarifas_comisiones\|negocio]] |
| 12 | Cumplimiento Regulatorio y Consumidor Financiero | Que una inspección se responda con consultas, no armando carpetas | 66 | 137 | [[12_cumplimiento_asfi\|negocio]] |
| 13 | Contabilidad Financiera y ERP | Que cerrar un mes no dependa de un Excel armado a mano | 38 | 77 | [[13_contabilidad_erp\|negocio]] |
| 14 | Publicidad y Campañas | Que un partner se anuncie dentro de la app sin inventar un segundo cobro | 51 | 98 | [[14_publicidad_campanas\|negocio]] |

## Entidades más conectadas

El grado (FK entrantes + salientes) es un buen proxy de importancia estructural:

| Entidad | Módulo | FK salientes | FK entrantes | Grado |
| --- | :-: | --: | --: | --: |
| [[usuario]] | 01 | 0 | 353 | **353** |
| [[grupo]] | 02 | 1 | 45 | **46** |
| [[participante]] | 02 | 3 | 25 | **28** |
| [[transaccion_billetera]] | 10 | 5 | 20 | **25** |
| [[registro_incumplimiento]] | 08 | 10 | 13 | **23** |
| [[cuenta_billetera]] | 10 | 4 | 16 | **20** |
| [[asiento_contable]] | 03 | 4 | 15 | **19** |
| [[entrega_fondo]] | 04 | 8 | 11 | **19** |
| [[socio_comercial]] | 14 | 2 | 17 | **19** |
| [[obligacion_aporte]] | 03 | 7 | 9 | **16** |
| [[cuenta_contable]] | 03 | 3 | 13 | **16** |
| [[token_verificacion]] | 01 | 4 | 11 | **15** |

## Acoplamiento entre módulos

De las 909 claves foráneas, **434 cruzan módulos**. La matriz muestra
cuántas FK van de un módulo (fila) a otro (columna):

| desde \ hacia | 01 | 02 | 03 | 04 | 05 | 06 | 07 | 08 | 09 | 10 | 11 | 12 | 13 | 14 |
| :-: | --: | --: | --: | --: | --: | --: | --: | --: | --: | --: | --: | --: | --: | --: |
| **01** | · | · | · | · | · | · | · | 1 | · | · | · | · | · | · |
| **02** | 12 | · | 2 | · | · | · | 1 | 1 | · | · | · | · | · | · |
| **03** | 19 | 10 | · | · | · | · | · | · | · | · | · | · | 1 | · |
| **04** | 12 | 6 | 1 | · | · | · | · | · | · | · | · | · | · | · |
| **05** | 13 | 2 | 1 | · | · | · | · | · | · | · | 1 | · | · | · |
| **06** | 7 | 9 | · | · | · | · | · | · | · | · | · | · | · | · |
| **07** | 5 | 1 | · | · | · | · | · | · | · | · | · | · | · | · |
| **08** | 31 | 25 | 7 | 2 | 1 | · | · | · | · | · | · | · | · | · |
| **09** | 11 | 2 | · | · | · | · | · | · | · | · | · | · | · | · |
| **10** | 30 | 3 | 10 | · | · | · | · | · | 1 | · | · | · | · | · |
| **11** | 18 | 5 | 6 | 1 | · | · | · | 1 | · | 3 | · | 1 | · | · |
| **12** | 81 | 1 | · | · | · | · | · | · | 3 | 5 | 1 | · | · | · |
| **13** | 28 | · | 12 | · | · | · | · | · | · | · | · | · | · | 1 |
| **14** | 37 | · | · | · | · | · | · | · | · | · | 1 | · | 1 | · |

> [!tip] Cómo leerla
> La columna **01** llena de números confirma que identidad es el cimiento: casi
> todo cuelga de `usuario`. La fila **08** muestra lo contrario: el incumplimiento
> consume de todos lados porque necesita el contexto completo para armar el expediente.

## Convenciones de la bóveda

- **Tags**: `#entidad`, `#relacion`, `#fk`, `#cross-modulo`, `#append-only`, `#modulo/0X-...`
- **Propiedades**: cada nota lleva frontmatter con módulo, tabla, clase, claves y conteos, para filtrar con búsqueda o Dataview.
- **`↗`** en una tabla marca que la referencia cruza a otro módulo.
- Las notas **append-only** no admiten `UPDATE` ni `DELETE`: se corrigen registrando el movimiento inverso.
- Los nombres de nota son los **nombres de tabla** (`snake_case`), así que `[[pago]]` autocompleta desde cualquier nota.

## Búsquedas útiles

```
tag:#append-only              → tablas que no se editan nunca
tag:#cross-modulo             → FK que acoplan módulos
tag:#entidad "clave_idempotencia"  → dónde se protege contra duplicados
```

> [!note] Cómo se generó
> Las notas de `Modelos/` se derivan de los `.puml` de `docs/entidades/`: si cambia
> un diagrama, hay que regenerarlas para que no se desincronicen. Las fichas de
> negocio de `docs/entidades/*.md` sí están escritas a mano.

