# Reporte — T2 · Integración de todas las ramas

> **AVANCE: 28 / 36 — 77,8 %.** No está listo para fusionar: hay fallas P1 abiertas (abajo) y falta repetir las suites con las puntas nuevas.

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t2-integracion-20261225` (descartable: sin PR)
- Peldaño de evidencia alcanzado: `WRITTEN` como trabajo completo, porque hay fallas abiertas; por recorrido, ver las tablas.
- Foto de la vuelta 6: puntas de E1 a E17, T1 y D1 hasta las 09:15 UTC, sobre `dev` e8fe6912c. Aparte se probaron `dev` + #1007 y #977 unida (449bf7264).

## Resultados de la vuelta 6 (17 servicios reales detrás de Kong)
| Recorrido | Resultado | Avisada |
|---|---|---|
| a a g, confirmación de compra, inversiones, foto de KYC | ANDAN | — |
| Cargar, transferir, pagar QR, retirar y pagar a negocio: feliz, peor y límite | 15 de 15 celdas PASAN; el mayor coincide con las billeteras | A1, orquestadora |
| Caídas r1 a r13 (compra, entrega, cancelación, reversa) | ANDAN; ninguna pérdida ni duplicado | — |
| Retiro del negocio con núcleo muerto a mitad | ANDA: una sola orden | E1 |
| Adjuntos del chat | ANDAN | — |
| Enrolar el autenticador por pantalla, entrar con él y con un código de respaldo | ANDA; el código de respaldo sirve una vez | — |
| Backoffice, seis roles, todo lo que ofrece el menú | ANDA, sin errores de servidor salvo un 422 esperado (sin periodo vigente) | — |
| #977 unida | Alta de negocio FALLA; con un parche provisorio de una línea, compra, cortes y subida de archivos ANDAN | F1, E3, E7, R1 |

## Hallazgos abiertos
| Prioridad | Hallazgo | Avisada |
|---|---|---|
| P1 | #977 unida: ningún negocio nuevo se puede aprobar; el control del beneficiario final manda un id que no es de un usuario | E3 lo arregla; F1 la frenó |
| P1 | Corregir un producto aprobado lo deja sin venta (código de `dev`): CORREGIDO en #1101 y confirmado con el recorrido `corr`; falta fusionarlo | E16 |
| P1 | Con la cuenta de servicio exigida, aportes no arranca: nadie se la crea (ramas de D1, no en `dev`) | D1 |
| P1 | Cobro del negocio trabado si muere tarifas al cotizar | E3, arreglo local |
| P1 | Ningún grupo nuevo se sella en transparencia; el arreglo de E10 no se repitió todavía | E10 |
| P2 | Seis toques a la vez de un pago QR: se cobra una vez, pero uno puede ver «QR ya usado» (con 5 conexiones) | E1 |
| P2 | Pagos y cobros del ERP trabados hasta 24 h con la misma clave si muere a mitad | E14 |
| P2 | Con el almacén de archivos colgado, ver una foto no responde en minutos | E10, arreglo local |
| P2 | Tras matar un servicio, Kong da 503 sueltos hasta unos 50 s | E10, arreglo local |
| P2 | La confirmación del retiro del negocio no queda atada al monto ni al destino | E1 |
| A coordinar | La app no manda la confirmación nueva de la cuenta donde se cobra | E1, E2 |
| A coordinar | `ENTREGAS_ENTREGA_AUTOMATICA_HABILITADA` queda en `false` en TEST por omisión; las rutas manuales ya responden 410 | D1 |

Corregidos y confirmados en esta vuelta: repetir un retiro en curso daba 500, y el portal no recibía la cuenta bancaria del negocio (#1063); transferir decía «ese destino no existe» cuando no se había podido averiguar.

## Destrabes de T2 vigentes
Los del ensayo están en `recorrido/stack/override.yml`, y `control.py variables` da el motivo de cada uno. Además: comisión sintética del 2 %, dos personas con alias en el grupo de demostración, y la confirmación de cuota y de cuenta apagada solo para el ciclo completo.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 a M3 | Todas las ramas unidas y derivados regenerados | `git diff --diff-filter=U --name-only` | PASS, vacío |
| H1.S2.M1 a M3 | Base desde cero, humo, compilación | `levantar.sh jars`, `probar_humo.py`, `./gradlew testClasses` | PASS, 174 OK y 0 FALLA |
| H2.S1.M1 a M8 | Stack y recorridos a a g | `recorridos_t2.py`, `autenticador.cjs` | PASS, `evidencia/recorridos-vuelta-6.txt` y `autenticador-por-pantalla.txt` |
| H3.S1 y H3.S2 | Roturas y caídas | `recorridos_t2.py r1` a `r13` | PASS |
| H3.S3.M1 a M4 | Escenarios de dinero, adjuntos, retiro del negocio, control del ensayo | `dinero_p1.py`, `control.py` | PASS, `evidencia/dinero-p1.txt` y `variables-ensayo-contra-test.txt` |

## A medias
### H1.S2.M4, M5 y M6 — Suites de backend, webs y app
- Qué anda: con las puntas nuevas compilan las pruebas de backend, el backoffice y el portal.
- Qué no anda: en la vuelta 5 fallaban 29 de backend, casi todas por choques entre ramas, y 1 de la app (`/identidad/avisos`).
- Qué falta exactamente: correr las tres suites con las puntas nuevas.
- Dónde quedó: en la rama; compila.

### H1.S2.M7 — Guardias
- Qué anda: en la vuelta 5, carriles, maqueta y sin capturas.
- Qué no anda: bóveda y seguridad, por índices y cifras citadas.
- Qué falta exactamente: recalcularlas al fusionar.
- Dónde quedó: sin tocar, son archivos ajenos.

### H3.S3.M5 — Ciclo completo con alguien que se retira
- Qué anda: alta, grupo, sorteo y cuotas del periodo 1.
- Qué no anda: nada observado; la primera corrida la cortó un reinicio del contenedor.
- Qué falta exactamente: que termine la corrida en curso y pasar `control.py cuadre`.
- Dónde quedó: corriendo sobre el árbol con todas las ramas.

### H3.S3.M8 — App contra el stack
- Qué anda: nada demostrado.
- Qué no anda: la compilación web se cortó con el reinicio.
- Qué falta exactamente: compilar, servirla en `localhost:4200` (el único origen que admite Kong en local) y recorrerla.
- Dónde quedó: `apps/movil`, sin cambios propios.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S3.M6 | TODO | que termine el ciclo completo |
| H3.S3.M7 | TODO | nada; es de T2 |

## Evidencia
- `evidencia/`: `dinero-p1.txt`, `recorridos-vuelta-6.txt`, `rama-977-unida.txt`, `autenticador-por-pantalla.txt`, `variables-ensayo-contra-test.txt` y las de vueltas anteriores.
- Guiones: `recorrido/` (`stack/levantar.sh`, `recorridos_t2.py`, `dinero_p1.py`, `control.py`, `autenticador.cjs`, `webs.cjs`).
- Artifact de capturas: ninguno, sin cambio visual propio. Miré dos de las pantallas del autenticador; las del backoffice solo por errores de red y consola.

## No cubierto
- El portal en pantalla lo recorrió E9, sin Kong; T2 no lo abrió en esta vuelta.
- La espera real de 24 h (personas) y de 72 h (negocio): se usan valores cortos.
- `retirar` con seis toques y 5 conexiones por servicio; con 10 pasa.
- Lo que TEST carga en Coolify: nadie lo vio.
- El recorrido de un teléfono, otros tamaños de pantalla y el tema oscuro.
- MinIO (se usa un doble de S3) y la salida real a un banco.

## Desvíos del plan
- Se agregó H3.S3 a pedido de la orquestadora, y la prueba de #977 unida a pedido de F1.
- El paso `webs` de `levantar.sh` no se corrió: las webs se levantaron con comandos sueltos.
- El contenedor se reinició y cortó el ciclo completo y la compilación de la app.

## Riesgos residuales
Las uniones son mías y provisorias: un verde acá no aprueba la fusión de esas ramas.

## Decisiones y ambigüedades
- R-CTB-17: se tomó la versión de E14 que usa el reloj de la base; confirmada por E14.
- El control de dueño de la base: se tomó el de D1; confirmado por D1 y E13.
- Saldo máximo: se controla al recargar y no al recibir. Decisión de cumplimiento; E1 la elevó.
