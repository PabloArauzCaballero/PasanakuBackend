# Reporte — T2 · Integración de todas las ramas

> **AVANCE: 34 / 41 — 82.9 %.** No está listo para fusionar: hay fallas abiertas (abajo) y las suites con las puntas nuevas están corriendo.

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t2-integracion-20261225` (descartable: sin PR)
- Peldaño de evidencia alcanzado: `WRITTEN` como trabajo completo, porque hay fallas abiertas; por recorrido, ver las tablas.
- Foto de la vuelta 7: `dev` 166d34669, #1052 e50dd4fce, #1095, #1102, #1104, #1113, #1114 y E15 `-h8-union`, sobre lo de la vuelta 6. Aparte, cada una sola: #977 (bca126579), `-h14` de E11 (a4fa91f49 y 91cee974b) y la cadena de la cuota (374fce9c8 + b71a7c8da + 00b76c3d7).

## Resultados de la vuelta 7 (17 servicios reales detrás de Kong)
| Recorrido | Resultado | Avisada |
|---|---|---|
| Ciclo completo con alguien que se retira (#1048) | PASA. El cierre corre una vez por hora: el guion esperaba menos | F1, E11 |
| #977 sola: beneficiarios, compra deshecha, entregar y cancelar a la vez, sesión de otro negocio | PASA | F1, E3, orquestadora |
| Retiro con cuota vencida, libro apagado al repartir, reembolso antes, a la vez y después | PASA por plata; la clave repetida daba 403 | E11, F1 |
| Cadena del pago de una cuota, con el segundo factor encendido y apagado | PASA por plata; un mensaje equivocado | F1, E1, E2 |
| Seis toques del QR (#1104), 6 vueltas | PASA | E1 |
| Tope de tres retiros por día (#1095) | PASA: el cuarto da AP-CU40-03 | E1, A1 |
| Aviso de «cobré mi turno» (#1114) | PASA: importe y persona correctos, uno solo | E12 |
| Cuota pagada con cuenta de servicio exigida (#1099) | PASA | D1 |

## Hallazgos abiertos
| Prioridad | Hallazgo | Avisada |
|---|---|---|
| P1 | Cobro del negocio trabado si muere `tarifas` durante la entrega: sigue en bca126579 | E3, arreglo en su `-h2`, espera permiso |
| A decidir | En TEST, con los valores por omisión, ningún negocio se puede aprobar: sin listas el control da 503. Y el nivel del representante viene en INTERMEDIO, no BASICO | D1, F1 |
| A decidir | En TEST el segundo factor de la cuota está apagado: la protección de 24 h tras recuperar la clave no actúa | F1, E1 |
| P2 | Seis toques al pagar una cuota con saldo justo: se cobra una vez, pero uno ve «no te alcanza» | E1, arreglo en `-h29` |
| P2 | Repetir el retiro del grupo con la misma clave da 403 | E11, en su punta final |
| P2 | Pagos y cobros del ERP trabados hasta 24 h con la misma clave si muere a mitad | E14, arreglo en `-h9`, sin repetir |
| P2 | Con el almacén de archivos colgado, ver una foto no responde en minutos; Kong da 503 hasta unos 50 s | E10, arreglos locales |
| P2 | La confirmación del retiro del negocio no queda atada al monto ni al destino | E1, `-h25`, sin repetir |
| Choque | «No abrir expediente a quien ya pagó» resuelto dos veces en `garantia` (#1102 y `-h7`) | E6, F1 |
| Choque | #1114 borra una clase que usa #1064; #1096 cambia la firma del PDF que usa E15; ALR-05 repetida | F1, E6, E12, E15 |
| A coordinar | La app no manda la confirmación nueva de la cuenta donde se cobra | E1, E2 |

## Destrabes de T2 vigentes
Los del ensayo están en `recorrido/stack/override.yml`, y `control.py variables` da el motivo de cada uno. Además: comisión sintética del 2 %, dos personas con alias en el grupo de demostración, y la confirmación de cuota y de cuenta apagada solo para el ciclo completo.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 a M3 | Todas las ramas unidas y derivados regenerados | `git diff --diff-filter=U --name-only` | PASS, vacío |
| H1.S2.M1 a M3 | Base desde cero, humo, compilación | `levantar.sh jars`, `probar_humo.py`, `./gradlew testClasses` | PASS, 174 OK y 0 FALLA |
| H2.S1.M1 a M8 | Stack y recorridos a a g | `recorridos_t2.py`, `autenticador.cjs` | PASS, `evidencia/recorridos-vuelta-6.txt` y `autenticador-por-pantalla.txt` |
| H3.S1 y H3.S2 | Roturas y caídas | `recorridos_t2.py r1` a `r13` | PASS |
| H3.S3.M5 y M6, H3.S4.M1, M2, M4 y M5 | Vuelta 7 | `retiro_vencida.py`, `cadena_cuota.py`, `recorridos_t2.py kyb desh otro r3` | PASS, `evidencia/recorridos-vuelta-7.txt` y `cadena-de-la-cuota.txt` |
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

### H3.S4.M3 — Retiro con cuota vencida y reparto al cierre
- Qué anda: todos los casos de plata, en 91cee974b.
- Qué no anda: repetir el retiro con la misma clave (403).
- Qué falta exactamente: repetirlo entero en la punta final de E11, con el reembolso ganando la carrera y la cuota pagada y no debitada.
- Dónde quedó: `recorrido/retiro_vencida.py`.

### H3.S3.M8 — App contra el stack
- Qué anda: nada demostrado.
- Qué no anda: la compilación web se cortó con el reinicio.
- Qué falta exactamente: compilar, servirla en `localhost:4200` (el único origen que admite Kong en local) y recorrerla.
- Dónde quedó: `apps/movil`, sin cambios propios.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S3.M7 | TODO | nada; es de T2 |

## Evidencia
- `evidencia/`: `dinero-p1.txt`, `recorridos-vuelta-6.txt`, `rama-977-unida.txt`, `autenticador-por-pantalla.txt`, `variables-ensayo-contra-test.txt` y las de vueltas anteriores.
- Guiones: `recorrido/` (`stack/levantar.sh`, `recorridos_t2.py`, `dinero_p1.py`, `control.py`, `autenticador.cjs`, `webs.cjs`).
- Artifact de capturas: ninguno, sin cambio visual propio. Miré dos de las pantallas del autenticador; las del backoffice solo por errores de red y consola.

## No cubierto
- El portal en pantalla lo recorrió E9, sin Kong; T2 no lo abrió en esta vuelta.
- La espera real de 24 h (personas) y de 72 h (negocio): se usan valores cortos.
- La devolución del banco tras avisar el cobro, la app en estos recorridos y el pago automático de la cuota.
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
