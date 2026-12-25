> **AVANCE: 5 / 5 — 100,0 %.**

# Reporte — Los tópicos y las colas muertas que no se creaban (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225`
- Peldaño de evidencia alcanzado: VERIFIED en local con un broker real. Falta el CI y crear los tópicos en TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `listar_topicos.py` lee constantes, sumas, constantes de otra clase y arreglos mixtos | `test_listar_topicos.py` | PASS; las tres colas muertas que faltaban |
| H1.S1.M2 | Un oyente que no se sabe leer corta con error | oyente `topics = tema()` | salida 2, lo nombra |
| H1.S1.M3 | La prueba corre en el CI (paso 6b4) | `.github/workflows/ci.yml` | YAML válido; falta verlo correr |
| H1.S1.M4 | Los tres oyentes reales se detenían y ahora avanzan | `evidencia/broker.txt` | 0 de 2 antes, 2 de 2 después |
| H1.S1.M5 | Seis eventos de cumplimiento (`seguridad.*`, `riesgo.*`, `plan.*`) tienen tópico | `test_listar_topicos.py` | PASS; sin el tópico, publicar da `TimeoutException` |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- `evidencia/broker.txt`. Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- El broker de TEST. Hay que correr `despliegue/host/crear-topicos.sh` con este código **antes o junto con** el pase
  (`despliegue/TEST.md`). Sin eso, el arreglo no llega a TEST.
- Si hoy hay un oyente detenido en TEST. Se ve en `aportaya.kafka.cola_muerta.fallo_publicacion` y en el ERROR de
  arranque de `VerificadorDeColasMuertas`.

## Desvíos del plan
ninguno

## Riesgos residuales
- Una expresión de Spring en `topics` (`${…}` o `#{…}`) se leería como texto. Hoy no hay ninguna en producción.

## Decisiones y ambigüedades
- M5 no estaba en el plan inicial: apareció al cruzar esta lista con la de `registrar_esquemas.py`.
- La prueba ya existía y detectaba los tres oyentes; ningún workflow la corría.
- Ante lo ilegible el guion corta en vez de avisar: `crear-topicos.sh` sale con error si la lista viene vacía.
