# Plan — el QR del extracto que no se lee

- Fecha: 2027-01-02 · Rama: claude/f1-qr-ilegible-20270102 (desde dev)
- Resultado observable: todo extracto descargado lleva un QR que un lector corriente lee.
- Kill-test: un código cuyo QR no se lee.

## Alcance
- IN: `DibujanteDeQrZxing` y su prueba.
- OUT: los QR que dibuja la app y el de cobro del banco.

## H1 — El QR se lee
**CA:** Dado un extracto, cuando se escanea su QR, entonces se lee su código. **DoD:** CI del PR en verde.
**Estado:** EN CURSO

### H1.S1 — Causa y arreglo
**CA:** el de H1. **DoD:** el de H1. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir y separar dibujo de lector | Códigos que fallan guardados y causa medida | `evidencia/experimento.txt` | HECHO |
| H1.S1.M2 | Elegir una máscara que se lea | Los que fallaban y 2000 con semilla fija se leen | `DibujanteDeQrZxingTest` en CI | A MEDIAS |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Ninguna de las 8 máscaras se lee | El extracto no se arma | 0 casos en 100.000 dibujos; falla con error claro |
