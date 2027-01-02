# Plan — la suite de la app en verde sobre `dev`

- Fecha: 2026-12-31 · Rama: `claude/f1-app-en-verde-20261231` (desde `origin/dev`)
- Resultado observable: las 4 pruebas que fallaban pasan, cada una corregida por su causa.
- Kill-test: `flutter test` de la app con una falla.
- OUT: `apps/backoffice`, partidas a aclarar, pantalla de cuota por QR.

## H1 — Suite en verde
**CA:** dado `dev`, cuando corre la suite de la app, entonces no hay fallas. **DoD:** pruebas dirigidas y suite completa (CI).

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Inventario con `/billetera/cobros-por-reclamar` | ruta inventariada y capturada | `inventario_test` + capturas | HECHO |
| H1.S1.M2 | Contrato de conversaciones | cada operación clasificada | `contrato_completo_test` | HECHO |
| H1.S1.M3 | Contrato del retiro | pasa con node disponible | `contrato_del_retiro_test` | HECHO |
| H1.S1.M4 | Escáner sin espera fija | pasa repetido con carga | 10 vueltas con la máquina cargada | HECHO |
| H1.S1.M5 | Suite completa | sin fallas | CI o `flutter test` | HECHO (2027-01-01): `yarn workspace @aportaya/movil test:suite` en Linux: «3532 tests passed, 4 skipped», corrida 53157913842 (`../2027-01-01-pantalla-cobranza/evidencia/suite-app.txt`) |
