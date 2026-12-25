> **AVANCE: 5 / 6 — 83,3 %.**

# Reporte — La persona opera su propia billetera con el rol real del servicio (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h6`
- Peldaño de evidencia alcanzado: `TESTED` (servicio entero por HTTP, PostgreSQL real y rol de producción; sin probar en TEST)
- La microtarea que falta (H1.S1.M2) está `DESCARTADO`: soltar una retención salió de este plan, ver «Desvíos».

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El extracto y el pedido de cierre fallan con el código de dev | `integrationTest --tests '*ConRolRealTest'` | reproducido en rojo |
| H1.S1.M3 | Pide el cierre de su billetera, y cada freno rechaza con su mensaje | `--tests '*CU16CierreConRolReal*'` | verde |
| H1.S1.M4 | Emite su extracto, también con saldo retenido | `--tests '*CU15ExtractoConRolReal*'` | verde |
| H1.S1.M5 | Sin regresiones | integración completa y `check` | 939 pruebas, 0 rojas, 0 salteadas; check verde |
| H1.S1.M6 | La persona no suelta ninguna retención | `--tests '*CU16CierreConRolReal*'` | verde |

**Causa.** El cierre diario, las retenciones, los bloqueos y las solicitudes de cierre solo los ve el sistema o el personal. El
código los consultaba con la sesión de la persona: veía las tablas vacías.

**Arreglo.** Primero se comprueba el titular. Después, consultas y escritura van como sistema en la misma transacción. En el
cierre el titular no se comprobaba en el código: lo hacía solo la política de fila. Ahora es explícito.

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M2 | DESCARTADO en este plan | PR aparte: la retención de una inversión la cierra solo el servicio de inversiones |

## Evidencia
```text
con el arreglo:                        [939 pruebas, 0 rojas, 0 salteadas]
sabotaje, un freno que no ve su fila:  [9 pruebas, 4 rojas]
sabotaje, sin exigir titular:          [9 pruebas, 1 roja]
```
Los dos sabotajes son de la primera versión de la rama; el código que prueban no cambió desde entonces.

**Dinero (regla 91.6).**
1. Asientos: ninguna de las dos escribe en el mayor ni mueve saldo.
2. Repetición: el segundo pedido de cierre devuelve la misma solicitud y un solo evento.
3. Cuadre desde el libro (movimientos menos retenciones vigentes): el extracto con 250,00 retenidos sobre 1000,00 da 750,00,
   igual que el cierre del día.
4. Reversa: no aplica, no hay asiento que reversar.
5. Redondeo: no hay divisiones.

**Seguridad (regla 90.6).** Amenaza: operar o leer la billetera de otra persona ahora que la política no lo frena. Control:
titular antes de `comoSistema` en `CU15EmitirExtracto.emitir` y `CU16CerrarBilletera.solicitar`. El extracto que pide el
personal sigue dejando su rastro de lectura.

- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- No se probó en TEST ni con la app.
- El resto de las pruebas de este servicio sigue corriendo con el dueño de la base.

## Desvíos del plan
- El PLAN se escribió después del código, con la condición 115 como guía.
- **Soltar una retención se sacó.** Dos revisiones encontraron que pasarlo a sistema dejaba soltar plata que no era libre: primero
  un embargo (R4), después lo apartado para una inversión que el aliado estaba por confirmar (R5). El código volvió a como está en
  `dev` y las pruebas exigen que la persona no suelte ninguna. La corrección completa va aparte.

## Riesgos residuales
- La solicitud de cierre queda registrada, pero ningún código de producción llama a `CU16CerrarBilletera.ejecutar`: la cuenta no
  llega a cerrarse sola. Ya era así.
- El extracto de un período pasado resta lo retenido HOY. Si la persona tiene saldo apartado, puede responder que no cuadra.
  Ya era así, y antes no se veía.
- El certificado de saldo tiene la misma falla que tenía el extracto. Ninguna ruta lo ofrece: queda anotado.

## Decisiones y ambigüedades
- En el cierre se exige titular estricto: alguien del personal no lo pide por otra persona. La ruta consulta las deudas de quien
  llama, así que con otra persona consultaría las deudas equivocadas.
