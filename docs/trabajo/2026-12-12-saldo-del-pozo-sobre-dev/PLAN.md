# Plan — #883/#864 al día con dev: solo `saldo-del-pozo` (H3.S1.M5)

- Fecha: 2026-12-12 · Repos: PasanakuBackend · Rama: `claude/dec7-corr-h3-20261210` (PR #883) · Responsable: Richard-P
- Resultado observable: #883 se puede mergear sin conflictos; trae a dev solo lo que dev no tiene: el endpoint
  `GET /contabilidad/grupos/{grupoId}/saldo-del-pozo` (nucleo-financiero) y su adaptador HTTP en aportes.
- Kill-test: `git merge origin/dev` con conflictos, o cualquier job del CI en rojo.

## Alcance
- IN: merge de dev en la rama; cada conflicto se resuelve con la versión de dev (los trenes 3 y 5 ya integraron
  pago automático, disolución por acuerdo, desembolso automático y asiento del cobro QR con su propia implementación);
  se descarta todo lo de la rama que dev ya cubre; se porta `saldo-del-pozo` contra el código actual de dev.
- OUT: cambiar la semántica del cuadre (`CuadrarRecaudoConElMayor` de dev queda igual); credenciales reales.
- Ambigüedad: el saldo del pozo suma solo `SALDO_GRUPOS` (diseño original de H3.S1.M5); la «masa» de dev suma
  `SALDO_GRUPOS` + `POZO_GRUPO`. Supuesto: se mantiene H3.S1.M5 tal cual. Confirmar con Pablo.

## H1 — saldo-del-pozo sobre dev
**CA:** Dado un grupo con asientos, cuando aportes pide el saldo del pozo con SERVICIO_APORTES, entonces recibe el
haber−debe de SALDO_GRUPOS en esa moneda; sin credencial o con el dueño caído, vacío (falla cerrado).
**DoD:** compilación, barrido, verificadores, pruebas dirigidas y regresión de aportes y nucleo-financiero en verde.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.M1 | Merge de dev, conflictos con la versión de dev, descartar lo ya cubierto | diff contra dev solo saldo-del-pozo + docs | `git diff --name-status origin/dev` | HECHO |
| H1.M2 | Operación y esquema en `nucleo-financiero.yaml` (2.0.0 → 2.1.0, aditivo) | compila el modelo generado | `compileJava` exit 0 | HECHO |
| H1.M3 | Adaptador y credencial de aportes alineados con la plataforma de dev | compila | `compileTestJava` exit 0 | HECHO |
| H1.M4 | Rol `SERVICIO_APORTES` en semillas, compose, barrido de secretos y matriz del backoffice | semillas idempotentes | sembrar ×2: 52 → 52 | HECHO |
| H1.M5 | Pruebas dirigidas (pacto productor/consumidor, CU132) | verde | ver `evidencia/resultados.txt` | HECHO |
| H1.M6 | Regresión aportes + nucleo-financiero y verificadores del CI | verde | ver `evidencia/resultados.txt` | HECHO |
