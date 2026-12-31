# Plan — cuatro lecciones del pase a TEST del 2026-12-30

- Fecha: 2026-12-30 · Repos afectados: Pasanaku · Predecesor: pase a TEST del 2026-12-30
- Resultado observable: el próximo pase levanta `entregas`, `alarmas` y `grafana`, y dice «listo» solo si Coolify terminó.
- Kill-test: levantar `entregas` con banco simulado sin proveedor; buscar montajes relativos en el compose desplegado; hacer que la cola de Coolify conteste `failed`.

## Alcance
- IN: condiciones del banco simulado y del proveedor de órdenes; imagen del esquema y compose desplegado; `reconstruir-si-cambio.sh`; verificaciones en CI.
- OUT: el servidor, Coolify, la rama del pase, `despliegue/coolify/grafana.yml` (aplicación aparte sin publicar).
- Ambigüedades registradas: tope de espera de 1800 s (SINTÉTICO, a confirmar por quien opera).

## H1 — El próximo pase no repite las tres fallas
**CA:** Dado el pase, cuando se enciende cualquier mezcla de interruptores, Coolify despliega desde el repo y algo falla, entonces el servicio arranca, los archivos llegan y la falla se anuncia como FALLA.
**DoD:** pruebas de `entregas`, dobles del guion, verificadores en verde.
**Estado:** HECHO

### H1.S1 — Arreglos y sus verificaciones
**CA:** el de H1. **DoD:** el de cada fila. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `entregas` arranca con cualquier mezcla de los tres interruptores | las 8 levantan; sin banco que conteste no hay proveedor de órdenes | `gradlew :servicios:entregas:integrationTest --tests '*CombinacionesDeDesembolso*'` | HECHO |
| H1.S1.M2 | Alarmas y Grafana sin montajes del repositorio | el compose desplegado no monta carpetas | `verificar_montajes.py` y Grafana local con los volúmenes | HECHO |
| H1.S1.M3 | Verificación que falle ante un montaje relativo nuevo | falla con el compose anterior | `verificar_montajes.py --self-test`, en CI | HECHO |
| H1.S1.M4 | «listo» solo cuando Coolify terminó | `failed` o vencido es FALLA | `probar_espera_despliegue.sh` y `probar_reconstruir.sh` | HECHO |
| H1.S1.M5 | Todo servicio que entra a la base espera al esquema (agregada a mitad del trabajo) | `alarmas` depende de `esquema` terminado; una prueba lo exige | `python3 scripts/test_generar_compose.py` | HECHO |
| H1.S1.M6 | La espera no se cuelga (ajuste pedido tras la revisión) | cada `docker` de la espera con 60 s; vencido es FALLA | `probar_espera_despliegue.sh` | HECHO |
| H1.S1.M7 | `disparar-despliegue.sh` versionado | falla si no encola todas; los contenedores quedan sanos dentro del tope | `probar_disparar.sh` y `probar_espera_despliegue.sh` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El guion del host se instala a mano | la espera no rige hasta instalarlo | declararlo en el reporte |
