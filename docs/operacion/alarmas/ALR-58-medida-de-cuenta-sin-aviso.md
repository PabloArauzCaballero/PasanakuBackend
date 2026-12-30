# ALR-58 · Medida de cuenta sin aviso confirmado

Regla: `despliegue/alertas/reglas.yml` (`ALR-58`, severidad ALTA). Responsable: rol `OFICIAL_CUMPLIMIENTO`.
Escala a: `RESPONSABLE_SEGURIDAD`. Evento de aviso: `OPERACION_MEDIDA_SIN_AVISO`.

## Síntomas

- Una medida sobre la cuenta de una persona (CU-134) espera hace más de `medida_sin_aviso_dias` días que conste el aviso.
- O se decidió, y después volvió el correo con el que se la dio por avisada.
- Efecto: el plazo para defenderse no corre. Si la medida es cautelar, la cuenta sigue frenada mientras tanto.

## Diagnóstico

En el portal: **Riesgo y seguridad → Medidas sin aviso** (`/cumplimiento/participantes/sin-aviso`). Sin portal:

Pedir `GET /identidad/medidas-cuenta/sin-aviso` (permiso `PARTICIPANTES_LEER`). La situación dice qué falta:

| Situación | Qué pasa | Quién sigue |
|---|---|---|
| `FALTA_EL_TEXTO` | Nadie escribió o nadie revisó lo que la persona va a leer | Analista, y otra persona para revisar |
| `SIN_CONFIRMAR` | El aviso salió y no consta que lo haya visto | Soporte, por otro canal |
| `CORREO_RECHAZADO` | El correo volvió | Soporte: corregir el contacto y avisar de nuevo |
| `RECHAZADO_CON_DECISION` | Se decidió y después se supo que el correo no llegó | Quien no propuso ni decidió la medida |

## Acciones seguras

- Escribir o revisar el texto que falta: al aprobarse sale un aviso nuevo.
- Comunicarse con la persona y pedirle que abra la app: al ver el aviso en su bandeja, el plazo empieza a correr.
- **Nunca** cargar a mano la fecha del aviso en la base: el plazo quedaría sin prueba.

## Recuperación

El caso sale de la lista cuando consta el aviso o cuando se cierra. Si se decidió sin que la persona se enterara, se revisa
con la apelación o se desestima; no se edita lo decidido.

## Validación

```bash
python despliegue/alertas/evaluar_alarmas.py --psql "<comando psql>" --registro alarmas.jsonl
```

## Escalamiento

- Muchos casos `SIN_CONFIRMAR` a la vez: revisar que `notificaciones` esté informando los avisos.
- Una medida cautelar con más del doble del plazo de la alarma: `RESPONSABLE_SEGURIDAD`.

## Ver también

[[ALR-03-cola-detenida]] · [[ALR-05-correo-cerca-del-tope]]
