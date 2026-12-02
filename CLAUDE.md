# CLAUDE.md — Pasanaku

Las instrucciones del proyecto viven en `AGENTS.md` y en `.claude/rules/`. Este archivo solo
declara lo que la regla 70 exige dejar escrito acá.

## Concurrencia de agentes (regla 70.1.2 / 70.1.3)

Autorizado por Pablo el 2026-10-30:

- **Hasta 4 subagentes simultáneos**, con lotes **disjuntos en archivos** (regla 70.4.9). Dos
  agentes nunca escriben el mismo archivo.
- Los subagentes de un workflow orquestado pueden correr en background mientras la sesión
  principal espera su resultado y lo integra antes de cerrar el turno.
- Builds, typecheck y suites corren **de a uno por herramienta** (70.1.4, ampliado por Pablo el
  2026-10-30 para ir más rápido): como máximo un build de Gradle/Java y uno de Flutter/Dart a la
  vez. No comparten daemon, caché ni puertos.
- **Sin cambios** en el resto de la regla 70: un solo navegador de test (70.1.5) y un servidor
  por puerto (70.1.6).

Ampliación pedida por el usuario de la sesión orquestadora del MVP el 2026-12-01, para acelerar
(registrada en `docs/trabajo/2026-12-01-mvp-ciclo-central/`; Pablo puede revertirla):

- **Hasta 8 sesiones en la nube simultáneas** cuando cada una corre en **su propio contenedor**
  (no comparten CPU, disco ni puertos). Siguen obligatorios los **lotes disjuntos en archivos**
  (70.4.9) y una rama por sesión. Dentro de cada contenedor rigen los límites de arriba.
