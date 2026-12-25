# Reporte — Preparar los pases a `test` y a `main` (D1)

> **AVANCE: 21 / 27 — 77.8 %.** Hoy no se puede fusionar: 32 de las 37 condiciones siguen abiertas.

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Ramas: `claude/d1-pases-20261225` (esto), `-h2` (#1010), `-h3` (#1014)
- Peldaño: `VERIFIED` en Docker para `test` 5b391ffd8 → `dev` d3d7f9ca5. **Nada se comprobó en un servidor.** Se repite con el `dev` final.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1 | Matriz de condiciones, riesgos de `main` e informe a la orquestadora | ver los documentos | PASS |
| H2.S1 | Datos: 0 filas perdidas, 0 columnas borradas, 0 deriva en 11.813 objetos, segunda pasada sin cambios, 17.000 = 17.000 | `ensayo/datos.sh` | PASS, `evidencia/ensayo-datos-d3d7f9ca5.txt` |
| H2.S2 | 17 servicios y Kong sanos después del pase; vuelta atrás completa; tiempos | `ensayo/stack.sh` | PASS en la segunda corrida, `evidencia/ensayo-pase-d3d7f9ca5.txt` |
| H3.S1 | Variables y guía única | consultas de la guía corridas sobre la base vieja | PASS |
| H3.S2.M1 | Landing sin datos falsos y publicación a mano (#1010) | capturas en 360, 768 y 1440, dos temas | PASS; sin revisar por R4 |
| H3.S2.M2 | Los 13 avisos contra las excepciones | `api.osv.dev` y búsqueda en el código | PASS |
| H3.S2.M3 | TEST ofrece «Simular carga» (#1014) | `probar_reconstruir.sh` | 37 bien, 0 fallos; sin revisar |
| H3.S2.M6 | El gateway de producción cierra pagos y cobros del ERP (#1018) | pruebas del generador y guardia con Kong real | 39 y 132 bien, 0 fallas; sin revisar |
| H3.S2.M7 | Plan de Kafka y Spring Boot, con ensayo chico de Kafka 7.7.1 → 4.2.2 y vuelta | `PLAN-ACTUALIZACIONES.md` | PASS |
| H3.S2.M4 | Condiciones nuevas y pasos del portal | — | PASS |

**Qué cambia en los datos con este `dev`:** los textos de `auditoria.definicion_reporte` se actualizan, y se agregan filas de catálogo
en 4 tablas (permisos, roles y un proveedor de mensajes). Los PR que faltan van a cambiar más: por eso se repite.

## A medias
### H3.S2.M5 — Ensayo con un solo comando
- Qué anda: cada paso, corrido por separado.
- Qué no anda: nada conocido; `todo.sh` de punta a punta en una carpeta nueva todavía no terminó.
- Qué falta exactamente: que termine con 18 sanos.
- Dónde quedó: `ensayo/todo.sh`, en esta rama.

### H3.S2.M8 — Causa del reinicio de PostgreSQL
- Qué anda: descartada la memoria (pico de 433 MB sobre 700) y las conexiones abiertas (con ellas el cambio de nombre se niega, no se cae).
- Qué no anda: no se sabe quién cerró ese proceso con código 2, que es el de una señal de cierre.
- Qué falta exactamente: reproducirlo, o verlo de nuevo con más registro.
- Dónde quedó: `evidencia/ensayo-pase-d3d7f9ca5.txt`. Sigue como riesgo abierto del pase.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H4.S1.M1 a M3 | BLOQUEADO (`DECISION_REQUIRED`) | La orquestadora declara `dev` completo |
| H4.S1.M4 | TODO | Este reporte se cierra con los pases |

## Evidencia
```text
[05:19:25] B. PASE. Se cierra la entrada: empieza el corte
[05:23:09]    sanos: 18 de 18 en 187s
[05:23:09]    CORTE TOTAL sin contar construccion de imagenes: 224s
[05:30:50]    CORTE TOTAL de la vuelta atras: 181s
```
- Capturas: miradas en la sesión, no publicadas como artifact.

## No cubierto
- Servidor, Coolify, Traefik, certificados, portal y datos reales de TEST; los guiones del servidor que no están en el repositorio.
- El tiempo de construcción de imágenes en el servidor, que también es corte.
- Movimientos de plata sobre el stack: se probó ingreso, perfil, desafío de retiro y billetera. Los recorridos son de T2 y A1.
- Subida de archivos. La imagen de los sitios y de la app.
- El salto desde 63f1ed691: lo ensayó #1003.
- El reproceso de la cola muerta.

## Desvíos del plan
- Se sumaron 5 microtareas y dos PR a pedido de la orquestadora.
- Las imágenes se arman con los jar compilados fuera de Docker, sin las actualizaciones de paquetes de Ubuntu del Dockerfile.

## Riesgos residuales
- **PostgreSQL se reinició solo una vez** en la primera vuelta atrás. Ver «A medias». Corrección: las 5 primeras repeticiones no
  reproducían el caso, porque usaron una base sin conexiones. La que vale es la vuelta atrás completa, que salió bien una vez.
- `test` y `main` no tienen protección de rama, y #1001 sigue abierto hacia `test`.
- La actualización de Kafka y la de Spring Boot 4 no tienen dueño ni fecha.

## Decisiones y ambigüedades
| Qué | Supuesto | A quién confirmar |
|---|---|---|
| `IDENTIDAD_FACTOR_CORREO_OPERADOR` | `false` cuando cada operador tenga su autenticador. Las guías ajenas se contradicen | El usuario |
| Dominio del portal del proveedor | `socios.aportaya.…` | El usuario |
| Qué corre hoy en TEST | 5b391ffd8, por la rama; no comprobado | Quien opera |

La guía reusa las de #1001 y #1003 (`docs/trabajo/2026-12-24-pase-test/`), que no se tocaron.
