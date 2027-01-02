# Reporte — textos del aviso de correo, reenvío, oyente, alarma de topes y pendientes

> **AVANCE: 7 / 7 — 100 %.**

- Fecha: 2027-01-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-correo-textos-20270102`
- Peldaño: `TESTED` (pruebas en Actions). La regresión completa es la CI del PR.

## Completado
| ID | Qué se logró | Prueba |
|---|---|---|
| M1 | El aviso ya no manda a recuperar la contraseña por código; en la app, 288 caracteres | CU80CorreoCambiadoTest |
| M2 | «¿No te llegó? Pedí otro», con espera de 60 s | correo_de_cuenta_test.dart y capturas de Linux |
| M3 | Mensaje repetido: un aviso; mal formado: ninguno | CU80CorreoCambiadoKafkaTest |
| M4 | Alarma ALR-88, callada sin rechazos; su ensayo entra a la CI | ensayo_metricas.py, CU01 y CU04 |
| M5 | Lista «Antes de encender» en la guía de WhatsApp | lectura |
| M6 | Pendiente de los correos cifrados anotado en ADR-092 | lectura |
| M7 | Frase de la cuenta regresiva con movimiento reducido (también en la clave olvidada) | correo_de_cuenta_test.dart |

## A medias
ninguna.

## Pendiente
| Qué | Estado |
|---|---|
| Purga del outbox de identidad y retención de los dos tópicos con correos cifrados | sin decidir (ADR-092) |
| Aceptar o endurecer el agotamiento del alta, y revisar Coolify, antes de encender WhatsApp | del dueño |

## Evidencia
[evidencia/rojo-sin-arreglos.txt](./evidencia/rojo-sin-arreglos.txt)

## No cubierto
- No se probó con Kafka real, Prometheus desplegado, la pasarela, un correo real ni un teléfono.
- El paso del oyente a la cola muerta es de la plataforma: la prueba llega hasta que el oyente rechaza.
- No se comprobó que la recuperación asistida, a la que manda el aviso, complete para una cuenta sin documento en el
  expediente.
- El texto solo entra si la semilla nueva se aplica antes que la anterior: una versión ya sembrada no se reescribe.

## Desvíos del plan
- Los rojos se tomaron quitando cada arreglo en una rama temporal, que se borró.
- Se agregó M7: la captura mostró la frase rota.

## Riesgos residuales
- La espera de 60 s está escrita en la app; si cambia la política `VERIFICACION_CORREO`, hay que cambiarla. El servidor
  la hace cumplir igual.
- Tope por correo de hoy: 3 códigos por hora y 5 pedidos por día por cuenta; al pasarlo, la app muestra el rechazo.
- Quien sabe la contraseña y cambió el correo puede volver a recuperar la cuenta si la víctima cambia la contraseña y no
  repone su correo: el aviso pide las dos cosas.
- ALR-88 cuenta rechazos: no avisa hasta que a alguien se le niega un código.

## Decisiones y ambigüedades
- «Clave» se escribió «contraseña», como en la app. Canal de soporte: «Ayuda» (con sesión) y «Recuperar con ayuda» (sin
  sesión). El texto del aviso es para que Pablo lo confirme.
