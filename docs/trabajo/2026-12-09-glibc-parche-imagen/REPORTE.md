# Reporte — Parche de glibc en la imagen de los servicios

> **AVANCE: 0 / 1 — 0,0 %.** (H1.S1.M1 pasa a HECHO cuando el paso 17b2 del CI salga en verde)

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: pablo/plataforma/glibc-parche
- Peldaño de evidencia alcanzado: RUNS (la instalación sobre el digest fijado da la versión parchada)

## Completado
ninguna

## A medias
### H1.S1.M1 — libc6 y libc-bin parchados
- Qué anda: sobre el digest runtime fijado, `apt-get install libc6 libc-bin` lleva `libc-bin` de 2.39-0ubuntu8.9 a 2.39-0ubuntu8.13 (`evidencia/H1.S1.M1-local.txt`).
- Qué no anda: falta confirmarlo con Trivy en el CI.
- Qué falta exactamente: que el check «bootJar y docker build» (paso 17b2) del PR salga en verde.
- Dónde quedó: `despliegue/Dockerfile`, rama pablo/plataforma/glibc-parche.

## Pendiente
ninguna

## Evidencia
- `evidencia/H1.S1.M1-local.txt`: `antes: 2.39-0ubuntu8.9` / `despues: 2.39-0ubuntu8.13 2.39-0ubuntu8.13`.

## No cubierto
- Trivy no se corrió en la Mac; lo corre el CI.

## Desvíos del plan
ninguno

## Riesgos residuales
- Nombrar paquetes para tomar parches es deuda: la solución de fondo es actualizar el digest base cuando Temurin publique uno con glibc 8.13.

## Decisiones y ambigüedades
- Se sigue el patrón existente del mismo `RUN` (libssl3t64, libbrotli1, apt). No se ignora el CVE en `.trivyignore` porque hay parche.
