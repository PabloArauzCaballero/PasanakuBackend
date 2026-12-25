> **AVANCE: 2 / 2 — 100 %.**

# Reporte — La identidad de la persona no puede quedar en la conexión (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225`
- Peldaño de evidencia alcanzado: `TESTED`. Falta verlo correr en CI.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Reconoce lo prohibido en Java, configuración y SQL | `python3 -I scripts/verificar_identidad_local.py --self-test` | 26 de 26 |
| H1.S1.M2 | El código de hoy no fija la identidad en la sesión | `python3 -I scripts/verificar_identidad_local.py` | OK, 2347 archivos, 0 lugares |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
Con un `set_config` de sesión partido en dos líneas dentro de un servicio, sale 1 y nombra archivo y línea.
- Artifact de capturas: ninguno: sin cambio visual

## No cubierto
- Es estático. Lo que no puede leer entero (`set_config` por DSL, `SET` con la clave en una variable) da rojo; una sentencia
  armada entera en otra variable no se ve. Un `CREATE FUNCTION … SET app.x`, que se restaura solo, daría un rojo de más.
- No mira si un `set_config` local corre fuera de una transacción: ahí no filtra, pero tampoco tiene efecto.
- `comun-pruebas` queda afuera: abre la conexión con el rol a propósito y no se despliega.

## Desvíos del plan
ninguno

## Riesgos residuales
ninguno nuevo

## Decisiones y ambigüedades
- Exige `true` en todo `set_config`, no solo en las claves de identidad: ninguna otra debería quedar en la conexión.
- `ALTER DATABASE … SET app.entorno` se permite: marca una base de desarrollo.
