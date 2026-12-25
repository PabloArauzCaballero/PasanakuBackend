# ALR-49 · Reembolsos aprobados que todavía no se devolvieron

Regla: `despliegue/alertas/reglas.yml` (`ALR-49`, severidad ALTA). Responsable: rol `TESORERIA`.
Escala a: `ADMIN_PLATAFORMA`. Evento de aviso: `OPERACION_REEMBOLSO_POR_DEVOLVER`. El plazo de 24 horas es **provisorio**.

## Síntomas

- Hay reembolsos `APROBADO` de cuotas que se pagaron por QR u otro medio que no es el saldo. La plata todavía no volvió a la persona.
- El sistema no los devuelve solo y tampoco los muestra como hechos ([[CU-19 Reembolsar un pago y atender una disputa]]).

## Diagnóstico

1. Backoffice, *Reversos y reembolsos → Reembolsos por devolver*: están todos, el más viejo primero, con su antigüedad.
2. Si la cantidad creció de golpe, revisar cuántos se aprobaron ese día y por qué motivo.

## Acciones seguras

- **No mandar la plata por fuera del sistema** (transferencia desde el banco, efectivo). Todavía no hay una operación que lo registre, y
  la cuota también puede volver con el reparto al terminar el grupo.
- **No reversar el pago para devolverla**: en una cuota que no se pagó con saldo, la reversa corrige el libro y no le acredita nada a la
  persona. El reembolso sigue en la lista.
- Avisarle a la persona que su reembolso está aprobado y todavía no salió.
- Nunca escribir en la base que un reembolso está hecho: sería darle a la persona una devolución que no recibió.

## Recuperación

- Un reembolso sale de la lista cuando la cuota vuelve con el reparto al terminar el grupo
  ([[CU-215 Repartir lo que queda al terminar el grupo]]).
- **Pendiente:** devolverlo desde la app o al banco de origen espera la decisión del dueño sobre a dónde vuelve la plata.

## Validación

- La lista queda vacía, o sin ninguno de más de 24 horas, y ALR-49 se resuelve sola en la vuelta siguiente.

## Escalamiento

- Más de dos días hábiles sin resolver: `ADMIN_PLATAFORMA`. Si la persona reclamó, corre el plazo de
  [[CU-52 Atender un reclamo en plazo]].
