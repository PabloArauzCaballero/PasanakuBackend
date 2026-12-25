---
tags:
  - arquitectura
  - adr
  - garantia
  - grupos
titulo: "ADR-100 — Garantía conoce los grupos por un evento de grupos"
estado: propuesta
fecha: 2026-12-25
---

# ADR-100 — Garantía conoce los grupos por un evento de `grupos`

> Reemplazar a alguien o disolver un grupo no depende de que exista un fondo de garantía. `garantia` guarda su propia
> ficha mínima de cada grupo, que arma con un evento de `grupos`.

## Contexto

Hoy `garantia` solo sabe que un grupo existe si tiene una fila en `fondo_garantia`. Con el modelo A apagado esa fila no se
crea, y disolver responde 404 `AP-CU67-05` aunque el grupo exista (lo ejecutó A1 contra los servicios reales). El fondo es
una función que puede estar apagada; el grupo existe igual.

## Decisión

1. **`grupos` publica `grupos.grupo_activado`** por su outbox al activar un grupo: `grupoId`, `moneda` y `version`. Sin
   nombres ni personas. `grupos.grupo_creado` no sirve: sale antes de que el grupo tenga integrantes confirmados.
2. **`garantia` guarda `grupo_conocido`** (`grupo_id`, `moneda`, `estado`, `version`), con deduplicación por evento y por
   versión: un aviso viejo no pisa a uno nuevo.
3. **CU-66 y CU-67 validan contra `grupo_conocido`.** `fondo_garantia` queda solo para lo del fondo. No se enciende el modelo
   A ni se crea un fondo vacío.
4. **Los grupos que ya existen** se cargan una vez: `grupos` vuelve a publicar los activos con un trabajo idempotente.
   `garantia` no lee la base de `grupos`.
5. **Desfase tolerado: 5 minutos.** Si `garantia` todavía no conoce al grupo, responde que la información está en camino, no
   que el grupo no existe. Quien decide de verdad es `grupos`, al suspender (contrato de 64-B).

## Motivo

Es el cambio más chico que quita la dependencia con el fondo sin sumar una llamada en cada consulta, y repite el patrón de
réplica que el chat ya usa con los miembros de un negocio (R-PUB-22).

## Alternativas descartadas

- **Preguntarle a `grupos` en cada pedido:** más simple, pero ata la disolución a que `grupos` responda en ese momento, y
  `garantia` igual necesita los eventos de suspensión.
- **Crear un `fondo_garantia` vacío por grupo:** encendería a medias el modelo A y mezclaría «no hay fondo» con «hay cero».
- **Leer la base de `grupos`:** prohibido (regla 98.1).

## Consecuencias

- Hay un dato replicado que puede atrasarse. Una alerta avisa si un aviso queda más de 5 minutos sin aplicarse.
- La lista de grupos trabados (64-A) no cambia: sale de los expedientes de incumplimiento, que son de `garantia`.
- Es parte de 64-B. Nada de esto está construido.

## Cómo se verifica

Con el modelo A apagado: activar un grupo, disolverlo y comprobar que no responde `AP-CU67-05`. El mismo aviso dos veces deja
una fila, y uno viejo después de uno nuevo no cambia nada.

## Ver también

[[CU-66 Reemplazar a un participante moroso]] · [[CU-67 Disolver el grupo anticipadamente]] · [[_Arquitectura]]
