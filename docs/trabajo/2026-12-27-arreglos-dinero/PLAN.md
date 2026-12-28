# Arreglos de dinero y avisos · plan

Base: `33525f779c`. Rama: `claude/f1-arreglos-dinero-20261227`. Va en la séptima tanda.

| N.º | Qué hace | Dónde | Prueba |
| --- | --- | --- | --- |
| 1 | Cada código por correo se guarda con su propósito y la huella de su operación, y sirve solo para ella. Si se pide para otra, sale uno nuevo que reemplaza al anterior o se dice desde cuándo pedirlo (`AP-CU04-17`) | `identidad` | `CodigoPorOperacionRepositorioTest`, `DesafioPorCorreoTest` |
| 2 | `uq_acuerdo_abierto` cubre las votaciones `ABIERTO`; dos propuestas a la vez dan una votación y un `AP-CU63-02` | `sql`, `grupos` | `CU63PropuestasALaVezTest` |
| 3 | `freno_acuerdo` tiene un índice único por votación (R-GRP-25) | `sql` | `CU63FrenarTest` |
| 4 | Cada pedido de documentos de una diligencia se avisa; el mismo mensaje, una sola vez | `notificaciones` | `AvisosDeMedidaYDocumentosRepositorioTest` |
| 5 | «Abrimos una revisión» no sale si la medida ya se decidió | `notificaciones` | la misma |
| 6 | Saber de quién es una cuota lee solo las cuotas de esa persona | `aportes` | `QuienDeLaCuotaRepositorioTest` |

No cambia qué operaciones piden código: pagar la cuota con saldo y comprar entre personas siguen sin pedirlo.
