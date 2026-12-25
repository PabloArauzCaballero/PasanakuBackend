# Reporte — Parche de glibc en la imagen de los servicios

> **AVANCE: 1 / 1 — 100,0 %.**

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: pablo/plataforma/glibc-parche
- Peldaño de evidencia alcanzado: TESTED (Trivy del CI en verde sobre la imagen construida)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | libc6/libc-bin pasan de 2.39-0ubuntu8.9 a 8.13 en la imagen runtime | check «bootJar y docker build» del PR #815 (Trivy 17b2) | PASS — `evidencia/H1.S1.M1.txt`, `evidencia/H1.S1.M1-local.txt` |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- `evidencia/H1.S1.M1-local.txt`: `antes: 2.39-0ubuntu8.9` / `despues: 2.39-0ubuntu8.13 2.39-0ubuntu8.13`.

## No cubierto
- Trivy no se corrió en la Mac; lo corrió el CI del PR #815.

## Desvíos del plan
ninguno

## Riesgos residuales
- Nombrar paquetes para tomar parches es deuda: la solución de fondo es actualizar el digest base cuando Temurin publique uno con glibc 8.13.

## Decisiones y ambigüedades
- Se sigue el patrón existente del mismo `RUN` (libssl3t64, libbrotli1, apt). No se ignora el CVE en `.trivyignore` porque hay parche.
