# Plan — ajustes antes de encender los recordatorios de cuota (CU-81)

- Fecha: 2027-01-01 · Repo: backend · Predecesor: #1303 (recordatorios, apagados)
- Resultado observable: un dato malo no frena a los demás, una vuelta que falta dispara alarma y nadie queda «avisado»
  por un push que no sale.
- Kill-test: una cuota que falla al preparar el aviso deja sin aviso a las siguientes.

## Alcance
- IN: `notificaciones` (CU-81), `aportes` y `grupos` (lo que necesita la consulta), alarma ALR-87.
- OUT: encender el interruptor, cargar una escalera, `DespachoDeAviso`, `EnrutadorDePush`, servidores.
- Ambigüedades: umbral de la alarma provisional; recordar en un grupo disuelto es decisión del dueño.

## H1 — Los recordatorios se pueden encender sin sorpresas
**CA:** Dado el interruptor encendido, cuando algo falla, entonces el resto se avisa y el fallo se ve.
**DoD:** CI del PR en verde (en la Mac no se compila ni se prueba).

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Aislar por cuota y por grupo | una que falla no corta la vuelta | CI: `CU81AjustesDeRecordatoriosTest` | A MEDIAS |
| H1.S1.M2 | Métricas y alarma | sin vuelta completa en el día, alarma | CI: pruebas de alarmas; ensayo con Docker | A MEDIAS |
| H1.S1.M3 | Push simulado no cuenta como aviso | sale el correo | CI: ídem M1 | A MEDIAS |
| H1.S1.M4 | Todos los escalones; rechazar lo no respetado | sale cada escalón configurado | CI: ídem M1 | A MEDIAS |
| H1.S1.M5 | No pedir pago en proceso ni a grupo cancelado | quedan fuera | CI: pruebas de `aportes` y `grupos` | A MEDIAS |
