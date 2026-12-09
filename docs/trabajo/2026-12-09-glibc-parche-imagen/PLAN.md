# Plan — Parche de glibc en la imagen de los servicios

- Fecha: 2026-12-09 · Repos afectados: PasanakuBackend (despliegue/Dockerfile) · Predecesor: ninguno
- Resultado observable: el paso 17b2 (Trivy) del check «bootJar y docker build» vuelve a verde en el PR dev → test (#814).
- Kill-test: Trivy sobre `aportaya/identidad:ci` sigue reportando CVE-2026-136270 en `libc-bin`.

## Alcance
- IN: línea de `apt-get install` de la etapa runtime de `despliegue/Dockerfile`.
- OUT: el digest de la imagen base, `.github/.trivyignore` (no se ignora un HIGH con parche disponible).
- Ambigüedades registradas: ninguna.

## H1 — glibc parchada en la imagen
**CA:** Dada la imagen de un servicio construida en CI, cuando Trivy la escanea, entonces no hay HIGH/CRITICAL con parche en `libc-bin`/`libc6`.
**DoD:** paso 17b2 del CI en verde (sin Docker local en esta sesión).
**Estado:** EN CURSO

### H1.S1 — Nombrar los paquetes de glibc
**CA:** igual que H1. **DoD:** igual que H1. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Agregar `libc6 libc-bin` a la instalación de la etapa runtime, con el mismo patrón que libssl3t64/libbrotli1/apt | Trivy sin CVE-2026-136270 | check «bootJar y docker build» del PR → `evidencia/H1.S1.M1.txt` | EN CURSO |
