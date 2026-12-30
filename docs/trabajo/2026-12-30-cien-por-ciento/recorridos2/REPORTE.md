> **AVANCE: 4 / 6 — 66,7 %.** Dos quedan a medias: el recorrido por cargo y tres casillas de la matriz.

# Reporte — recorridos finales

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/cien-recorridos2-20261230` (desde `claude/f1-union-nube-20261230` más `dev`).
- Peldaño: `VERIFIED` para lo recorrido en la pila desechable (17 servicios, Kong, PostgreSQL y Kafka; datos sintéticos; banco, pasarela, listas y
  almacén dobles). No es TEST. No cambió código del producto: por eso no se corrió la regresión de módulos.

## Completado
| ID | Qué se logró | Cómo | Resultado |
|---|---|---|---|
| M1 | Salida de plata de un negocio: cuenta verificada por otra persona, retiro pagado, freno sin mover nada, liberación por otro oficial y segundo retiro | `guiones/salida_de_plata.py` | 28/28 |
| M3 | Reclamo de entrega con publicidad, conversaciones y núcleo reales | `../compras/evidencia/recorrido_reclamo.py` | 41/41 |
| M4 | Cumplimiento y Soporte sin reportes reservados | `guiones/sin_reservados.py` y pruebas de `cumplimiento` | 13/13 y 16/16 |
| M6 | El inventario de componentes sale con el escaneo de secretos en rojo (y sin la guarda no sale) | `guiones/job_seguridad.py` | 17 SBOM contra 0 |

## A medias
### M2 — recorrido por cargo desde el backoffice (e13 H4.S1.M5, cierre-roles H1.S1.M11)
- Qué anda: los 37 cargos entran y abren todo su menú (546 pantallas). ADMIN_PLATAFORMA revoca un acceso, TESORERIA paga a un proveedor, TESORERIA
  pide un reverso y RESPONSABLE_RIESGOS lo autoriza.
- Qué no anda: no se vio ninguna falla; las tareas que escriben de los demás cargos no se recorrieron.
- Qué falta exactamente: hacer desde la pantalla la tarea principal de cada uno de los demás cargos y anotar la fila que queda en la base.
- Dónde quedó: `guiones/operadores_por_cargo.py` y `sesion_backoffice.cjs` dejan el ingreso resuelto para seguir.

### M5 — matriz de lo mostrado (t2 H3.S5.M10, cierre-recorridos H1.S2.M10)
- Qué anda: quitar un acceso, pagar a un proveedor y límite de Operación, por pantalla.
- Qué no anda: quedan tres casillas sin probar.
- Qué falta exactamente: (1) cargar rechazada: que la pasarela simulada sepa rechazar y recorrer la app; (2) pagar por QR: un teléfono real;
  (3) errores de la entrega: un grupo con ciclo completo y una entrega que el banco simulado rechace, vista en pantalla.
- Dónde quedó: matriz versión 10.

## Pendiente
ninguna

## Evidencia
Cada fila deja su salida en `evidencia/` de su plan de origen (rutas en el PLAN). La pila se levanta con `despliegue/ensayos/ciclo_central_stack.sh`;
el backoffice, con `yarn workspace @aportaya/backoffice start:stack` después de `yarn turbo run build --filter='@aportaya/backoffice^...'` y
`./gradlew generateOpenApiClients`.

Encendido o acortado SOLO en la pila (archivo fuera del repositorio): retiros de negocio y su dictamen sintético, reclamos de compra, criterios de
cribado sintéticos, enfriamiento de retiro (1 s) y espera de cuenta de proveedor (2 s).

Precondiciones sintéticas escritas en la base desechable: NIT numérico del negocio de demostración, operadores por cargo con su autenticador y,
para SUPER_ADMIN, correo comprobado.

`scripts/verificar_{boveda,criterios,frontend,rutas_frontend,estados_frontend,rutas_llamadas,seguridad,dinero_del_erp}.py` y
`regenerar.sh --rapido`: en verde, sin divergencia.

## No cubierto
- TEST, teléfono real, lector de pantalla, móvil, tableta y tema oscuro: el backoffice se recorrió solo a 1280×900 claro.
- El dictamen de retiros: su guardia solo actúa con los perfiles `production` y `staging`; en la pila (perfil local) no se evaluó.
- El control de secretos en la variante de push (`gitleaks-action`) y la CI de GitHub: no se ejecutaron.
- El pago a proveedor queda sin asentar en la pila: no hay mes abierto ni cuenta de banco propio configurada.

## Desvíos del plan
- La pila se levantó dos veces: los retiros repetidos agotaron el tope diario, que se calcula desde el mayor y no se toca.
- El reclamo de entrega ya lo había cerrado el lote de compras; se volvió a correr sobre esta pila.
- `claude/cien-qr-cuota-20261230` y `claude/cien-qr-cierre-20261230` no se unieron: la emisión por QR está a medias, con su interruptor que no debe
  encenderse todavía (ver su reporte), y no trae pantalla. No cambia la casilla «pagar por QR», que pide cámara.
- `dev` avanzó durante la sesión; se unió solo lo que había al empezar.

## Riesgos residuales
- Los guiones dependen de la pila local y no corren en CI: pueden quedar viejos.

## Decisiones y preguntas
No se decidió nada de negocio. Preguntas, con recomendación:
1. ¿Quién debe poder ver el listado de reportes regulatorios? Hoy también lo ve quien tiene lectura de auditoría. Recomiendo que Cumplimiento lo
   confirme.
2. Recorrer a mano la tarea principal de 34 cargos: recomiendo que Operaciones nombre una tarea por cargo y se haga en TEST, donde además cuenta
   como aceptación.
3. Recarga rechazada en pantalla: recomiendo agregar a la pasarela simulada la respuesta «rechazada», como ya la tiene el desembolso.
