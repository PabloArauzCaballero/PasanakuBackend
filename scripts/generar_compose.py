#!/usr/bin/env python3
"""
Genera el perfil `todo` del compose: los catorce servicios y sus dependencias.

    python3 scripts/generar_compose.py

Lee
    servicios/*/descriptor.yml               que servicios hay
    servicios/*/src/main/resources/*.yml     que variables exige cada uno
Escribe
    despliegue/compose/servicios.yml         un servicio por carpeta, perfil `todo`

La salida es DERIVADA y no se edita a mano. Catorce bloques escritos a mano
divergen, y la divergencia aparece cuando alguien levanta el stack completo y un
servicio no arranca porque le falta una variable que los otros trece si tienen.

Las variables que cada servicio exige NO se inventan: salen de leer su
`application.yml` y buscar los `${...}`. Si alguien agrega una clave nueva y no la
declara aca, este script la incluye sola en la proxima corrida.

Ningun servicio publica puerto: la unica entrada publica sigue siendo NGINX
(ADR-025). Y ninguno arranca antes de que la base este lista y migrada.
"""

import json
import pathlib
import re
import sys

RAIZ = pathlib.Path(__file__).resolve().parent.parent
SERVICIOS = RAIZ / "servicios"
SALIDA = RAIZ / "despliegue/compose/servicios.yml"
# En la RAIZ y no junto a los otros: Coolify ejecuta el compose con
# `--project-directory` en la raiz del clon, y las rutas relativas se resuelven
# desde ahi — con el archivo en despliegue/compose/, `context: ../..` terminaba en
# `/` y la construccion moria con «lstat /despliegue: no such file or directory».
SALIDA_DESPLEGADO = RAIZ / "docker-compose.coolify.yml"

# Lo que vale igual para los catorce. Un valor por variable, y aca se ve entero.
COMUNES = {
    # Tableros: relleno de indicadores al arrancar (meses y dias cerrados hacia atras).
    "INDICADORES_RELLENO_MESES": "13",
    "INDICADORES_RELLENO_DIAS": "35",
    # auditoria (ADR-098): los cargos que ven los importes de cada periodo porque ya ven el libro contable.
    # auditoria: Direccion y Auditoria ven los tableros de todas las areas.
    "TABLEROS_CARGOS_QUE_VEN_TODO": "EXECUTIVE_READONLY,AUDITOR_INTERNO,AUDITOR_READONLY,SUPER_ADMIN,DIRECCION",
    "TABLEROS_CARGOS_QUE_VEN_EL_LIBRO": "TESORERIA,CONTABILIDAD,AUDITOR_INTERNO,AUDITOR_READONLY",
    # auditoria (ADR-098): el p de la regla del p %. En produccion se carga otro valor en Coolify y no se escribe en el repo.
    "TABLEROS_MARGEN_MINIMO": "25",
    # SLO de disponibilidad de todos los servicios (decision del 2026-10-29); el mismo default que application.yml.
    "SALUD_OBJETIVO_SLO": "99.5",
    "PROMETHEUS_URL": "http://prometheus:9090",
    "BD_URL": "jdbc:postgresql://pgbouncer:6432/pasanaku",
    "BD_CLAVE": "pasanaku",
    "KAFKA_URL": "kafka:9092",
    "JWKS_URI": "http://identidad:8080/.well-known/jwks.json",
}

# Secretos y datos del entorno. En el compose local son valores de desarrollo y
# estan a la vista a proposito: lo que NO puede pasar es que en produccion salgan
# de aca. Ahi los pone el almacen de secretos, y el servicio no levanta sin ellos.
DE_DESARROLLO = {
    "SEGURIDAD_PIMIENTA": "pimienta-local-no-es-la-de-produccion",
    # nucleo-financiero · pimienta del HMAC del numero de cuenta de un negocio (CU-149, HuellaDeCuenta). Faltaba en todos
    # los compose (brecha B-L2-3): registrar la cuenta respondia 503 y ningun negocio se podia aprobar (E7, C12).
    "SOCIOS_CUENTAS_PIMIENTA": "pimienta-local-de-cuentas-de-socio-no-es-la-de-produccion",
    # Llaves del secreto TOTP (identidad, F1.S3.M2): formato "<version>:<llave de 32+>". Valor de
    # desarrollo a la vista a proposito; en el desplegado lo pone el almacen de secretos.
    "MFA_LLAVES": "1:llave-local-mfa-no-es-la-de-produccion-0001",
    "MFA_LLAVE_VIGENTE": "1",
    # Fin de la convivencia de la evidencia step-up v1 en los actos de gobierno de identidad (R10-15, REV-13 B7).
    # Valor de desarrollo; en el desplegado la decide Pablo (P-18) y sin ella identidad no arranca.
    "IDENTIDAD_STEP_UP_V1_HASTA": "2026-12-15T00:00:00Z",
    # Llave del cifrado del numero de cuenta de entregas (F1.L2.M07), distinta de la pimienta. Valor de
    # desarrollo a la vista a proposito; en el desplegado lo pone el almacen de secretos.
    "ENTREGAS_LLAVE_CIFRADO_CUENTAS": "llave-local-cuentas-no-es-la-de-produccion",
    # El servidor de archivos (ADR-034). La cedula, la selfie y los comprobantes van
    # ahi, no al disco del contenedor: un contenedor se reemplaza y la evidencia
    # legal no. En la columna queda una clave de objeto, nunca una URL publica.
    "ARCHIVOS_URL": "http://minio:9000",
    "ARCHIVOS_USUARIO": "aportaya",
    "ARCHIVOS_CLAVE": "aportaya-local",
    "ARCHIVOS_BUCKET": "aportaya-archivos",
    "WEBHOOK_SECRETO": "secreto-local-no-es-el-de-produccion",
    # F1.L1.M05: el secreto del webhook de la pasarela en aportes (>= 32 caracteres o no arranca).
    "APORTES_WEBHOOK_SECRETO": "secreto-local-del-webhook-de-aportes-no-es-el-real",
    "CERTIFICADOS_CLAVE_FIRMA": "clave-local-no-es-la-de-produccion",
    "CUENTA_PUENTE_CUSTODIA": "00000000-0000-0000-0000-0000000000c0",
    # Saldo maximo de una billetera (decision C de Pablo, 2026-12-10). El VALOR lo da Pablo y todavia no lo dio: estos
    # dos son SINTETICOS, solo para que el compose de DESARROLLO arranque; no son un parametro financiero ni se copian a
    # TEST/produccion (alli van sin valor por omision: sin ellos nucleo-financiero NO arranca, regla 97.5.4).
    "SALDO_MAXIMO_BILLETERA_BOB": "1000000.00",
    "SALDO_MAXIMO_BILLETERA_USD": "150000.00",
    "BASE_URL_PUBLICA": "http://localhost",
    "SIN_NIT_EMISOR": "1234567890",
    # Vacia a proposito: el compose levanta UNA replica de identidad, y con una sola
    # la clave generada en memoria alcanza. El arranque avisa que lo hizo. En
    # cualquier entorno con dos replicas esto lo inyecta el almacen de secretos, y no
    # este archivo (ADR-037).
    "JWT_CLAVE_FIRMA": "",
    # Ventana de rotacion de la clave de firma: la que firmaba ANTES, publicada solo en el JWKS.
    # Vacia salvo durante una rotacion (docs/operacion/rotacion-de-secretos-ensayada.md).
    "JWT_CLAVE_FIRMA_ANTERIOR": "",
    # Invitaciones con secreto HMAC (identidad) y QR internos (nucleo-financiero): sin su clave el
    # servicio no emite/valida. En el entorno desplegado las pone el almacen de secretos.
    "INVITACIONES_CLAVE": "invitaciones-local-no-es-la-de-produccion-0001",
    "QR_INTERNO_CLAVE": "qr-interno-local-no-es-el-de-produccion-0001",
    # identidad y notificaciones: cifra el correo confirmado que viaja en el evento. La misma en los dos.
    "CONTACTO_LLAVES": "1:contacto-local-no-es-la-de-produccion-0001",
    "CONTACTO_LLAVE_VIGENTE": "1",
    # Inversiones (SINTETICO): el aliado queda DESHABILITADO. Es el unico modo que arranca en un
    # entorno productivo (GuardiaDeProduccion) y no hay aliado contratado (DR-INV-01).
    # B-20 (EJEC10) · fin de la convivencia del segundo factor de operador (autorizar entrega,
    # emitir desembolso). La fecha es decision de Pablo registrada por el orquestador; despues de ella, sin
    # evidencia step-up el acto se rechaza. Igual que el default de cada application.yml.
    "ENTREGAS_STEP_UP_EXIGIDO_DESDE": "2026-12-15T00:00:00Z",
    # D35 (Pablo, 2026-12-10): el desembolso es una transferencia interbancaria (ACH). En desarrollo el banco es un DOBLE
    # (AchInterbancariaSimulada) y la saga entrega-automatica queda ENCENDIDA; el UUID es el de la fila ACH_INTERBANCARIA
    # del catalogo minimo de proveedores (identificador estable de la semilla). SINTETICO: el secreto de firma no es de nadie.
    "ENTREGAS_ENTREGA_AUTOMATICA_HABILITADA": "true",
    "ENTREGAS_METODO_DESEMBOLSO": "ACH_INTERBANCARIA",
    "ENTREGAS_PROVEEDOR_DESEMBOLSO_ID": "a0c00000-0000-4000-8000-000000000001",
    "ENTREGAS_PROVEEDOR_DESEMBOLSO_HABILITADO": "true",
    "ENTREGAS_PROVEEDOR_DESEMBOLSO_SECRETO": "ach-simulado-local-no-es-el-de-produccion-0001",
    "ENTREGAS_ACH_SIMULADO_HABILITADO": "true",
    "ENTREGAS_COMPLETAR_TURNOS_HABILITADO": "false",
    "ENTREGAS_REENVIO_HABILITADO": "false",
    "GRUPOS_REPARTO_REEMITIR_DESDE": "",
    "INVERSIONES_ALIADO_MODO": "deshabilitado",
    # Inversiones NUEVAS apagadas en todos los ambientes (decision del usuario 2026-12-25, ADR-094). No frena rescates.
    "INVERSIONES_ORDENES_HABILITADAS": "${INVERSIONES_ORDENES_HABILITADAS:-false}",
    # Rescates nuevos: prendidos por decision del usuario (ADR-094).
    "INVERSIONES_RESCATES_HABILITADOS": "${INVERSIONES_RESCATES_HABILITADOS:-true}",
    "INVERSIONES_ALIADO_URL": "http://127.0.0.1:4030",
    "INVERSIONES_ALIADO_API_KEY": "",
    "INVERSIONES_ALIADO_FIRMA_SECRETO": "",
    "INVERSIONES_LIBRO_CREDENCIAL_SERVICIO": "",
    # Cuenta de servicio de inversiones en identidad (rol SERVICIO_INVERSIONES). Vacias en el repo: las pone quien
    # opera el entorno; con una de las cuatro puesta y otra no, inversiones NO arranca.
    "INVERSIONES_SERVICIO_TELEFONO": "",
    "INVERSIONES_SERVICIO_CLAVE": "",
    "INVERSIONES_SERVICIO_TOTP_SEMILLA": "",
    # Cuenta de servicio de entregas en identidad (rol SERVICIO_ENTREGAS): con ella entregas le paga al vendedor de un
    # turno (pago-a-tercero). Vacias en el repo: las pone quien opera el entorno; a medias, entregas NO arranca.
    "ENTREGAS_LIBRO_CREDENCIAL_SERVICIO": "",
    "ENTREGAS_SERVICIO_TELEFONO": "",
    "ENTREGAS_SERVICIO_CLAVE": "",
    "ENTREGAS_SERVICIO_TOTP_SEMILLA": "",
    # Cuenta de servicio de aportes en identidad (rol SERVICIO_APORTES, H3.S1.M5): con ella aportes lee el saldo del pozo del
    # mayor. Vacias en el repo: las pone quien opera el entorno; sin ellas el cuadre con el mayor dice SIN_MAYOR (falla cerrado).
    "APORTES_SERVICIO_TELEFONO": "",
    "APORTES_SERVICIO_CLAVE": "",
    "APORTES_SERVICIO_TOTP_SEMILLA": "",
    # Cuenta de servicio de grupos en identidad (rol SERVICIO_GRUPOS): con ella grupos lee la etapa de reputacion de
    # quien entra a un grupo (GET /reputacion/etapas/de-personas). Vacias en el repo: las pone quien opera el entorno;
    # sin ellas toda alta de grupo y todo ingreso fallan cerrados.
    "GRUPOS_TRANSPARENCIA_CREDENCIAL_SERVICIO": "",
    "GRUPOS_SERVICIO_TELEFONO": "",
    "GRUPOS_SERVICIO_CLAVE": "",
    "GRUPOS_SERVICIO_TOTP_SEMILLA": "",
    # Cuenta de servicio de garantia en identidad (rol SERVICIO_GARANTIA, F1.L1.M07): con ella garantia pregunta el
    # recaudo del periodo a aportes. Vacias en local: sin cuenta, el recaudo no se pregunta (falla cerrado).
    "GARANTIA_SERVICIO_TELEFONO": "",
    "GARANTIA_SERVICIO_CLAVE": "",
    "GARANTIA_SERVICIO_TOTP_SEMILLA": "",
    # Cuentas de servicio de cumplimiento, erp y publicidad en identidad (lote I): mismo patron que garantia.
    # Vacias en local: sin cuenta, la llamada al servicio dependido falla cerrada.
    "CUMPLIMIENTO_SERVICIO_TELEFONO": "",
    "CUMPLIMIENTO_SERVICIO_CLAVE": "",
    "CUMPLIMIENTO_SERVICIO_TOTP_SEMILLA": "",
    # publicidad · CU-162: el reclamo de entrega nace apagado (docs/operacion/Encendido del reclamo de entrega.md).
    "PUBLICIDAD_RECLAMOS_HABILITADOS": "false",
    # auditoria · CU-07: aprobar un borrado nace apagado (docs/operacion/Derechos sobre datos personales.md).
    "BORRADO_DE_DATOS_HABILITADO": "false",
    # erp · CU-114: apagado; el plazo de vencimiento lo decide Contabilidad y no tiene valor supuesto.
    "ERP_FACTURAS_PUBLICIDAD_HABILITADO": "false",
    # kyc · CU-02: pedir el nivel mas alto nace apagado (sube topes).
    "KYC_NIVEL_COMPLETO_HABILITADO": "false",
    "ERP_FACTURAS_PUBLICIDAD_DIAS_VENCIMIENTO": "",
    # erp · CU-102: la llave que cifra la cuenta de un proveedor y la espera antes de pagarle a una nueva. Valores de desarrollo.
    "ERP_LLAVE_CIFRADO_CUENTAS": "llave-local-cuentas-de-proveedor-no-es-la-de-produccion",
    "ERP_ESPERA_CUENTA_PROVEEDOR": "PT24H",
    "ERP_SERVICIO_TELEFONO": "",
    "ERP_SERVICIO_CLAVE": "",
    "ERP_SERVICIO_TOTP_SEMILLA": "",
    # Cuenta de servicio de transparencia en identidad (rol SERVICIO_TRANSPARENCIA, F4.L5.M52): con ella transparencia
    # pregunta los hechos al mayor y las excepciones de conciliacion a aportes. Vacias en local: sin cuenta, CU-72 no
    # sella desde el mayor (falla cerrado).
    "TRANSPARENCIA_SERVICIO_TELEFONO": "",
    "TRANSPARENCIA_SERVICIO_CLAVE": "",
    "TRANSPARENCIA_SERVICIO_TOTP_SEMILLA": "",
    "PUBLICIDAD_SERVICIO_TELEFONO": "",
    "PUBLICIDAD_SERVICIO_CLAVE": "",
    "PUBLICIDAD_SERVICIO_TOTP_SEMILLA": "",
    # Cuenta de servicio de kyc en identidad (rol SERVICIO_KYC, H4.S3.M4): con ella kyc le pide a identidad el titular de
    # un expediente y comprueba la verificacion de correo del alta. Vacias en el repo: las pone quien opera el entorno;
    # sin cuenta, la llamada a identidad falla cerrada. kyc lee ademas SEGURIDAD_PIMIENTA (la MISMA de identidad: los
    # hashes de documento anteriores a la mudanza se calcularon con ella) y ARCHIVOS_* (las fotos del expediente).
    "KYC_CREDENCIAL_SERVICIO": "",
    "KYC_SERVICIO_TELEFONO": "",
    "KYC_SERVICIO_CLAVE": "",
    "KYC_SERVICIO_TOTP_SEMILLA": "",
    # nucleo-financiero · CU-15: la pagina publica que comprueba un extracto (https), que va en su QR. Vacia: solo el codigo.
    "URL_COMPROBAR_EXTRACTO": "",
    "CUENTA_SUSPENDIDA_BAJA_SU_EXTRACTO": "false",
    # Cuenta de servicio de nucleo-financiero en identidad (rol SERVICIO_NUCLEO_FINANCIERO, MKT Ola 2 L2): con ella la billetera
    # del socio le pide a publicidad la representacion (CU-148/149). Vacias en el repo: las pone quien opera el entorno;
    # sin cuenta, la billetera del socio responde 503 (falla cerrado). A medias, nucleo-financiero NO arranca.
    "NUCLEO_FINANCIERO_SERVICIO_TELEFONO": "",
    "NUCLEO_FINANCIERO_SERVICIO_CLAVE": "",
    "NUCLEO_FINANCIERO_SERVICIO_TOTP_SEMILLA": "",
    "NUCLEO_FINANCIERO_URL": "http://nucleo-financiero:8080",
    # El mismo literal que application-local.yml (en local el perfil lo ignora).
    "APORTAYA_CORS_ORIGENES": "http://localhost:4200",
    # Nucleo-financiero · consumo de asientos de garantia (D5). En desarrollo queda APAGADO; el mapeo de
    # cuentas logicas es SINTETICO (arbol 9 de infra/seeders/minimos/22-cuentas-de-sistema.json, apto_produccion=false).
    "CONSUMO_DE_ASIENTOS_HABILITADO": "false",
    # Completar entregas y coberturas viejas en la billetera: lo enciende una persona, despues de mirar el diagnostico.
    "COMPLETAR_BILLETERAS_HABILITADO": "false",
    "RECARGA_AVISOS_PROVEEDOR": "SIMULADA",
    "RECARGA_AVISOS_SECRETO": "secreto-local-del-aviso-de-recargas-no-es-el-real",
    "RECARGA_VENCIDAS_PLAZO": "PT72H",
    "RECARGA_VENCIDAS_CADA": "PT15M",
    # nucleo-financiero · reversar a mano un pago con QR: apagado hasta que se decida como se hace.
    "REVERSO_DE_PAGO_CON_QR_HABILITADO": "false",
    "REVERSO_DE_CUOTA_CON_QR_HABILITADO": "false",
    # nucleo-financiero · dar por perdido lo que un reverso no pudo devolver (CU-245): apagado hasta que lo decida el dueno.
    "RESTITUCION_ASUMIR_PERDIDA_HABILITADO": "false",
    "RESTITUCION_DEVOLVER_HABILITADO": "false",
    "RESTITUCION_AVISO_PREVIO_HABILITADO": "false",
    # El plazo del descargo de la mora y el del reclamo de un cobro (CU-245): uno solo.
    "DIAS_HABILES_DE_DESCARGO": "5",
    # aportes · reembolsar una cuota que no se pago con la billetera.
    "REEMBOLSO_DE_OTROS_CANALES_HABILITADO": "false",
    "TARIFAS_PREAVISO_DESDE_CONSTANCIA": "false",
    # notificaciones · el aviso de un precio nuevo (CU-34). Apagado: falta el contrato de a quienes les va a regir.
    "NOTIFICACIONES_AVISO_DE_TARIFARIO_HABILITADO": "false",
    # tarifas · pedir y aprobar la anulacion de una factura (CU-32). Apagado: falta definir el registro ante el SIN.
    "TARIFAS_ANULACION_DE_FACTURAS_HABILITADA": "false",
    # conversaciones · con la cuenta suspendida se pide ayuda a soporte. Apagado: CU-134 A-4 (Pablo, 2026-11-26) no lo permite.
    "CUENTA_SUSPENDIDA_PIDE_SOPORTE": "false",
    # auditoria · cuantos tableros propios puede guardar cada persona (CU-240); el mismo valor que su application.yml.
    "TABLEROS_POR_PERSONA": "30",
    # nucleo-financiero · consumo de socios (MKT Ola 2 L2, decision B): asienta en el mayor el pago al socio, su retiro y la
    # reversa. ENCENDIDO en desarrollo (igual que application-local.yml); sin el, esos eventos no llegan al mayor.
    "CONSUMO_DE_SOCIOS_HABILITADO": "true",
    # identidad · el telefono de un integrante para su grupo: APAGADO hasta la decision del dueño (condicion 210).
    "CONTACTO_EN_GRUPO_HABILITADO": "false",
    # MKT Ola 2 (CU-149, D4): el retiro del socio, APAGADO en desarrollo (se prende a mano para probar). Portal del socio
    # (CU-145): a donde apunta el enlace de la invitacion; en desarrollo, el `ng serve` de apps/portal-socios.
    "SOCIOS_RETIROS_HABILITADOS": "false",
    "SOCIOS_RETIROS_DESPACHO_DESDE": "",
    "SOCIOS_RETIROS_DICTAMEN_L11": "false",
    "SOCIOS_DEVOLUCION_UNICA_HABILITADA": "false",
    "SOCIOS_DECLARACION_SIN_VINCULO_EXIGIDA": "false",
    "SOCIOS_RETIROS_ENFRIAMIENTO": "PT72H",
    # El codigo del retiro del negocio dice la cuenta, el destino, el importe y la clave: sin eso, el servidor no lo acepta.
    "SOCIOS_RETIRO_EXIGIR_LIGADO": "true",
    # nucleo-financiero · desarrollo: «simular desembolso» encendido (perfil local). El QR de negocio de prueba necesita un socio
    # ACTIVO: el de 61_dev/28-socios-demo.sql.
    "RETIRO_DESEMBOLSO_MODO": "prueba",
    "RETIROS_CUPO_PONER_AL_DIA": "false",
    "TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR": "true",
    "COMPRA_EXIGIR_SEGUNDO_FACTOR": "true",
    "APORTAYA_RETENCION_VENCIMIENTO_CRON": "40 * * * * *",
    "APORTAYA_RETENCION_VENCIMIENTO_MARGEN": "PT24H",
    "CUENTA_DESTINO_EXIGIR_SEGUNDO_FACTOR": "true",
    # Hasta que grupos despliegue consultarTitularParaCobro: encendido antes, ofrece un pago automatico que no cobra.
    "PAGO_AUTOMATICO_HABILITADO": "false",
    # aportes · la cuota por QR externo (CU-21). Apagado; para probarlo con la pasarela simulada hace falta tambien la vigencia.
    "CUOTA_POR_QR_HABILITADO": "false",
    "CUOTA_POR_QR_VIGENCIA": "",
    "QR_COMISION_EN_EL_LOCAL": "CERO",
    "QR_NEGOCIO_DE_PRUEBA_SOCIO": "5a5d0000-0000-4000-8000-0000000000a1",
    "PORTAL_SOCIOS_URL": "http://localhost:4300",
    # Cumplimiento · listas simuladas (R0 #639 H2, E7): se prenden solo con CRIBADO_LISTAS_SIMULADAS; los otros valores
    # son sus datos SINTETICOS.
    "DILIGENCIAS_REPUBLICAR_AL_ARRANCAR": "false",
    "CRIBADO_LISTAS_SIMULADAS": "true",
    "CRIBADO_DOBLE_DISPONIBLE": "true",
    "CRIBADO_PERSONAS_HABILITADO": "false",
    "CRIBADO_HUELLA_CLAVE": "huella-local-no-es-la-de-produccion-0001",
    # Configuracion reservada del cotejo: sin valores en el repositorio. La pone quien levanta el entorno.
    "CRIBADO_CRITERIOS_UMBRAL_SIMILITUD": "${CRIBADO_CRITERIOS_UMBRAL_SIMILITUD:-}",
    "CRIBADO_CRITERIOS_REGLAS_FUERTE": "${CRIBADO_CRITERIOS_REGLAS_FUERTE:-}",
    "CRIBADO_CRITERIOS_REGLAS_REVISAR": "${CRIBADO_CRITERIOS_REGLAS_REVISAR:-}",
    "CRIBADO_CRITERIOS_PALABRAS_SIN_PESO": "${CRIBADO_CRITERIOS_PALABRAS_SIN_PESO:-}",
    "CRIBADO_CRITERIOS_VIGENCIA_DESCARTE_DIAS": "${CRIBADO_CRITERIOS_VIGENCIA_DESCARTE_DIAS:-}",
    # identidad y kyc · condicion 125: con que se resume el documento para compararlo con las listas. La misma en los dos.
    "DOCUMENTO_HUELLA_CLAVE": "documento-local-no-es-la-de-produccion-01",
    "CRIBADO_DOBLE_REGISTROS": "Empresa Sintetica Restringida SRL|9990001;Comercial Ficticia de Prueba SA|",
    "CRIBADO_DOBLE_SIN_RESPUESTA": "Empresa Sintetica Sin Fuente SRL",
    # MKT Ola 2 (CU-143, CU-147): configuracion NO secreta del socio; mismos valores que el application.yml de publicidad.
    "SOCIOS_KYB_DOCUMENTOS_OBLIGATORIOS": "NIT,MATRICULA_SEPREC,PODER_REPRESENTANTE",
    # CU-167: con esto se protege la huella del codigo de entrega. Valor de DESARROLLO, publico a proposito.
    "PUBLICIDAD_ENTREGA_PEPPER": "solo-desarrollo-local-no-es-un-secreto-0001",
    "SOCIOS_KYB_UMBRAL_PARTICIPACION": "20",
    "SOCIOS_URL_IMAGENES": "",
    # CU-185 (ADR-088): el dominio de los enlaces esta sin decidir. Vacias = sin QR, y todo destino lo aprueba otra persona.
    "ENLACES_URL_BASE": "",
    "ENLACES_URL_PAGINAS": "",
    "ENLACES_URL_TIENDA_ANDROID": "",
    "ENLACES_URL_TIENDA_IOS": "",
    "ENLACES_DOMINIOS_PERMITIDOS": "",
    "PUBLICIDAD_APROBAR_CORRECCIONES": "false",
    "CUENTAS_LOGICAS_APTO_PRODUCCION": "false",
    # H4.S1.M1: el arbol 9 sintetico se retiro; las tres cuentas logicas del fondo, el pozo y el desembolso mapean al plan MINIMO
    # real (mismos defaults que el application.yml de nucleo-financiero). El plan no tiene cuentas en USD: vacio = se rechaza.
    "CUENTA_LOGICA_FONDO_DE_GARANTIA_BOB": "2.1.03",
    "CUENTA_LOGICA_POZO_GRUPO_BOB": "2.1.02",
    "CUENTA_LOGICA_DESEMBOLSO_BOB": "1.1.01",
    "CUENTA_LOGICA_FONDO_DE_GARANTIA_USD": "",
    "CUENTA_LOGICA_POZO_GRUPO_USD": "",
    "CUENTA_LOGICA_DESEMBOLSO_USD": "",
    # aportes.aporte_cobrado (carril I): pasivo exigible del plan MINIMO (2.1.01 usuarios, 2.1.02 grupos), no del arbol 9
    # sintetico. El plan no tiene cuentas en USD: vacio = un aporte en dolares se rechaza en vez de inventar una cuenta.
    "CUENTA_LOGICA_SALDO_USUARIOS_BOB": "2.1.01",
    "CUENTA_LOGICA_SALDO_GRUPOS_BOB": "2.1.02",
    # F1.L5 (D24, D36): cuentas logicas del fondo del grupo sobre cuentas que YA existen en el plan (01-plan-de-cuentas). Supuesto de
    # Pablo por delegacion (2026-12-10); lo confirma Contabilidad antes del dinero real. USD vacio: la billetera movil es solo en BOB.
    "CUENTA_LOGICA_FONDO_DEL_GRUPO_BOB": "2.1.03",
    "CUENTA_LOGICA_FONDO_DEL_GRUPO_USD": "",
    "CUENTA_LOGICA_POZO_DEL_GRUPO_BOB": "2.1.02",
    "CUENTA_LOGICA_POZO_DEL_GRUPO_USD": "",
    "CUENTA_LOGICA_CUENTA_POR_COBRAR_AL_MOROSO_BOB": "1.2.02",
    "CUENTA_LOGICA_CUENTA_POR_COBRAR_AL_MOROSO_USD": "",
    "CUENTA_LOGICA_CAJA_CUSTODIA_POR_LIQUIDAR_BOB": "1.1.02",
    "CUENTA_LOGICA_CUSTODIA_DE_PAGOS_BOB": "1.1.01",
    "CUENTA_LOGICA_CUSTODIA_DE_PAGOS_USD": "",
    "CUENTA_LOGICA_PAGOS_POR_APLICAR_BOB": "2.1.04",
    "CUENTA_LOGICA_PAGOS_POR_APLICAR_USD": "",
    "CUENTA_LOGICA_CAJA_CUSTODIA_POR_LIQUIDAR_USD": "",
    "CUENTA_LOGICA_SALDO_USUARIOS_USD": "",
    "CUENTA_LOGICA_SALDO_GRUPOS_USD": "",
    # tarifas.comision_devengada y deducciones de la entrega (H1.S2): ver cuentas-logicas de nucleo-financiero. Las DEDUCCION_* no
    # tienen valor por omision a proposito (decision contable pendiente).
    "CUENTA_LOGICA_COMISIONES_POR_COBRAR_BOB": "1.2.01",
    "CUENTA_LOGICA_COMISIONES_POR_COBRAR_USD": "",
    "CUENTA_LOGICA_INGRESO_COMISIONES_BOB": "4.1.01",
    "CUENTA_LOGICA_INGRESO_COMISIONES_USD": "",
    "CUENTA_LOGICA_IMPUESTO_POR_PAGAR_BOB": "2.2.01",
    "CUENTA_LOGICA_IMPUESTO_POR_PAGAR_USD": "",
    # erp.hecho_contable: BANCO_PROPIO vacio deja en espera los pagos y los cobros, hasta que Contabilidad confirme cuenta y banco.
    "CUENTA_LOGICA_GASTO_DE_COMPRAS_BOB": "5.3.02",
    "CUENTA_LOGICA_GASTO_DE_COMPRAS_USD": "",
    "CUENTA_LOGICA_PROVEEDORES_POR_PAGAR_BOB": "2.3.01",
    "CUENTA_LOGICA_PROVEEDORES_POR_PAGAR_USD": "",
    "CUENTA_LOGICA_BANCO_PROPIO_BOB": "",
    "CUENTA_LOGICA_BANCO_PROPIO_USD": "",
    "CUENTA_LOGICA_POR_COBRAR_FACTURA_PUBLICIDAD_BOB": "1.2.03",
    "CUENTA_LOGICA_POR_COBRAR_FACTURA_PUBLICIDAD_USD": "",
    "CUENTA_LOGICA_INGRESO_FACTURA_PUBLICIDAD_BOB": "4.2.01",
    "CUENTA_LOGICA_INGRESO_FACTURA_PUBLICIDAD_USD": "",
    "CUENTA_LOGICA_POR_COBRAR_VENTA_SERVICIO_BOB": "",
    "CUENTA_LOGICA_POR_COBRAR_VENTA_SERVICIO_USD": "",
    "CUENTA_LOGICA_INGRESO_VENTA_SERVICIO_BOB": "",
    "CUENTA_LOGICA_INGRESO_VENTA_SERVICIO_USD": "",
    "CUENTA_LOGICA_POR_COBRAR_OTRO_BOB": "",
    "CUENTA_LOGICA_POR_COBRAR_OTRO_USD": "",
    "CUENTA_LOGICA_INGRESO_OTRO_BOB": "",
    "CUENTA_LOGICA_INGRESO_OTRO_USD": "",
    # CU-245: vacias hasta que Contabilidad diga las cuentas; sin ellas no se puede cerrar ninguna restitucion.
    "CUENTA_LOGICA_RESTITUCION_COBRADA_BOB": "",
    "CUENTA_LOGICA_RESTITUCION_COBRADA_USD": "",
    "CUENTA_LOGICA_RESTITUCION_POR_DEVOLVER_BOB": "",
    "CUENTA_LOGICA_RESTITUCION_POR_DEVOLVER_USD": "",
    "CUENTA_LOGICA_RESTITUCION_PERDIDA_BOB": "",
    "CUENTA_LOGICA_RESTITUCION_PERDIDA_USD": "",
    "CUENTA_LOGICA_DEDUCCION_AJUSTE_ACORDADO_BOB": "",
    "CUENTA_LOGICA_DEDUCCION_AJUSTE_ACORDADO_USD": "",
    "CUENTA_LOGICA_DEDUCCION_APORTE_PROPIO_DEL_PERIODO_BOB": "",
    "CUENTA_LOGICA_DEDUCCION_APORTE_PROPIO_DEL_PERIODO_USD": "",
    "CUENTA_LOGICA_DEDUCCION_COMISION_PLATAFORMA_BOB": "",
    "CUENTA_LOGICA_DEDUCCION_COMISION_PLATAFORMA_USD": "",
    "CUENTA_LOGICA_DEDUCCION_COSTO_TRANSFERENCIA_BOB": "",
    "CUENTA_LOGICA_DEDUCCION_COSTO_TRANSFERENCIA_USD": "",
    "CUENTA_LOGICA_DEDUCCION_DEUDA_VENCIDA_PROPIA_BOB": "",
    "CUENTA_LOGICA_DEDUCCION_DEUDA_VENCIDA_PROPIA_USD": "",
    "CUENTA_LOGICA_DEDUCCION_RECARGO_MORA_PROPIO_BOB": "",
    "CUENTA_LOGICA_DEDUCCION_RECARGO_MORA_PROPIO_USD": "",
    "CUENTA_LOGICA_DEDUCCION_REPOSICION_FONDO_GARANTIA_BOB": "",
    "CUENTA_LOGICA_DEDUCCION_REPOSICION_FONDO_GARANTIA_USD": "",
    "CUENTA_LOGICA_DEDUCCION_RETENCION_IMPUESTO_BOB": "",
    "CUENTA_LOGICA_DEDUCCION_RETENCION_IMPUESTO_USD": "",
    # Correo del alta (identidad): en desarrollo el proveedor es el local —no envia nada— y las
    # credenciales de Gmail quedan vacias. Sin estas cinco claves el generador de desarrollo
    # se negaba a escribir el compose (las del desplegado ya estaban en DE_ENTORNO).
    "NOTIFICATION_EMAIL_PROVIDER": "local",
    "GMAIL_CLIENT_ID": "",
    "GMAIL_CLIENT_SECRET": "",
    "GMAIL_REFRESH_TOKEN": "",
    "GMAIL_FROM_EMAIL": "",
    # identidad · ADR-100: codigo del celular por WhatsApp. Apagado; la pasarela no corre en desarrollo.
    "IDENTIDAD_WHATSAPP_HABILITADO": "false",
    "IDENTIDAD_WHATSAPP_URL": "",
    "IDENTIDAD_WHATSAPP_CLAVE": "",
    "IDENTIDAD_WHATSAPP_POR_RED_POR_HORA": "5",
    "IDENTIDAD_WHATSAPP_TOTAL_POR_HORA": "28",
    "IDENTIDAD_WHATSAPP_POR_RED_POR_DIA": "20",
    "IDENTIDAD_WHATSAPP_TOTAL_POR_DIA": "140",
    "IDENTIDAD_WHATSAPP_VERIFICACIONES_POR_RED": "15",
    "IDENTIDAD_WHATSAPP_VERIFICACIONES_POR_NUMERO": "15",
    "IDENTIDAD_WHATSAPP_VERIFICACIONES_EN_TOTAL": "50",
    "IDENTIDAD_WHATSAPP_RESERVA_INGRESO_POR_HORA": "8",
    "IDENTIDAD_WHATSAPP_RESERVA_INGRESO_POR_DIA": "30",
    "IDENTIDAD_WHATSAPP_RESERVA_INGRESO_VERIFICACIONES": "15",
    # identidad · codigo de correo fijo (P2, solo local/test): en desarrollo, vacio = aleatorio.
    "CODIGO_CORREO_FIJO": "",
    # identidad · cuantos correos manda en 24 horas (condicion 158). Con NOTIFICACIONES_CORREO_TOPE_DIARIO, menos de 500.
    "IDENTIDAD_CORREO_ALTA": "35",
    "IDENTIDAD_CORREO_RECUPERACION": "15",
    "IDENTIDAD_CORREO_RECUPERACION_POR_PERSONA": "3",
    "IDENTIDAD_CORREO_RECUPERACION_POR_RED": "6",
    "IDENTIDAD_CORREO_INGRESO": "20",
    "IDENTIDAD_CORREO_INGRESO_POR_PERSONA": "4",
    "IDENTIDAD_CORREO_INGRESO_POR_RED": "8",
    "IDENTIDAD_CORREO_DINERO": "200",
    "IDENTIDAD_CORREO_DINERO_POR_PERSONA": "10",
    "IDENTIDAD_MEDIDAS_CORREO_ALCANZA": "false",
    "IDENTIDAD_CORREO_SOCIO": "10",
    "IDENTIDAD_CORREO_SOCIO_POR_PERSONA": "2",
    "IDENTIDAD_CORREO_SOCIO_POR_NEGOCIO": "4",
    "IDENTIDAD_CORREO_INTERNO": "30",
    "IDENTIDAD_CORREO_INTERNO_POR_PERSONA": "10",
    "IDENTIDAD_CORREO_ALTA_POR_RED": "20",
    # identidad · ingresos a la vez: menos que sus conexiones, y 64 MiB cada uno fuera de Java.
    "IDENTIDAD_INGRESOS_A_LA_VEZ": "4",
    "IDENTIDAD_INGRESOS_DE_SERVICIOS": "1",
    # identidad · L4: el backoffice de desarrollo (apps/backoffice, puerto 4200; el perfil local admite localhost).
    "URL_BACKOFFICE": "http://localhost:4200",
    # notificaciones · L4: en desarrollo el correo es el simulado y el despachador queda como estaba (apagado).
    "NOTIFICACIONES_CORREO_PROVEEDOR": "simulado",
    "NOTIFICACIONES_CORREO_TOPE_DIARIO": "180",
    "NOTIFICACIONES_CORREO_RESERVADO": "80",
    "NOTIFICACIONES_CORREO_ALARMAS": "40",
    "NOTIFICACIONES_DESPACHO_HABILITADO": "false",
    "NOTIFICACIONES_CAMPANAS_HABILITADO": "false",
    "PUBLICIDAD_PUBLICOS_POR_COMPRAS": "false",
    "NOTIFICACIONES_CONSULTAS_HABILITADO": "false",
    "NOTIFICACIONES_RECORDATORIOS_HABILITADO": "false",
    "NOTIFICACIONES_SERVICIO_TELEFONO": "",
    "NOTIFICACIONES_SERVICIO_CLAVE": "",
    "NOTIFICACIONES_SERVICIO_TOTP_SEMILLA": "",
    # notificaciones · condicion 173: en desarrollo no corre el evaluador de alarmas, asi que nadie espera su senal.
    "ALARMAS_VIGIA_HABILITADO": "false",
    # grupos · interruptores de decision pendiente: en desarrollo conservan el comportamiento de TEST.
    "ADMISION_HUMANA_OBLIGATORIA": "false",
    "SUSTITUCION_AUTOMATICA_ADMIN": "false",
    "SUSTITUCION_CONSUMO_HABILITADO": "false",
    # grupos · tope de participaciones vivas por persona (application.yml: ${MAXIMO_DE_PARTICIPACIONES:4}).
    "MAXIMO_DE_PARTICIPACIONES": "4",
    # grupos · H3.S4.M1: al grupo se entra solo con la invitacion de un miembro (application.yml: ${INGRESO_SOLO_POR_INVITACION:true}).
    "INGRESO_SOLO_POR_INVITACION": "true",
    # kyc · H3.S5.M1: proveedor automatico de identidad; `ninguno` = todo a la bandeja humana (application.yml).
    "KYC_VERIFICADOR_PROVEEDOR": "ninguno",
    # garantia · modelo A (ADR-056): APAGADO hasta la opinion de Cumplimiento (F3.S3.M7). Encendido, garantia no arranca
    # sin sus parametros financieros, que no tienen valor por defecto (ParametrosDelModeloA, F3.L2.M14).
    "MODELO_A_HABILITADO": "false",
    "MODELO_A_CUENTA_DEL_FONDO_BOB": "",
    "MODELO_A_CUENTA_DEL_FONDO_USD": "",
    "GARANTIA_DEUDA_DIAS_PARA_EXIGIR": "",
    "GARANTIA_DEUDA_ANIOS_DE_PRESCRIPCION": "",
    "REPARTO_DE_RECARGOS_HABILITADO": "false",
    # garantia y grupos · CU-66 y CU-67: APAGADO hasta que el reemplazo cambie el titular y la disolucion pague.
    "REEMPLAZO_Y_DISOLUCION_HABILITADO": "false",
    # grupos · CU-64: APAGADO hasta recorrer el traspaso con los servicios que le pagan al nuevo titular.
    "TRASPASO_DE_CUPO_HABILITADO": "false",
    # garantia · expediente automatico de CU-25 por aportes.cuota_en_mora (P-16, EJEC-19b R19-02): ENCENDIDO desde EJEC-19d,
    # cuando grupos expuso el titular del participante (consultarTitularDelParticipante, TitularDelParticipantePorHttp).
    "EXPEDIENTE_AUTOMATICO_HABILITADO": "true",
    "EXPEDIENTE_AVISAR_DE_NUEVO_HABILITADO": "true",
    "EXPEDIENTE_AVISOS_DE_PLAZO_HABILITADO": "true",
    "EXIGIR_CUENTA_DE_SERVICIO": "false",
    # identidad · F1.L4.M13: piso de tiempo de las respuestas uniformes del alta y tope diario de avisos al dueño.
    # identidad · D39: codigo por correo para operadores (solo TEST); apagado en desarrollo.
    "IDENTIDAD_FACTOR_CORREO_OPERADOR": "false",
    # identidad · CU-197: lista «ROL=correo» de operadores a invitar al arrancar. En desarrollo no se siembra.
    "IDENTIDAD_SIEMBRA_OPERADORES": "",
    "IDENTIDAD_SIEMBRA_ARCHIVO": "",
    "IDENTIDAD_PISO_RESPUESTA_MS": "800",
    # CU-01: la edad para abrir una cuenta. Por debajo de 18 identidad no arranca.
    "IDENTIDAD_EDAD_MINIMA": "18",
    "IDENTIDAD_TOPE_AVISOS_ALTA_AJENA": "3",
    "IDENTIDAD_CORREOS_DE_ALARMAS": "40",
    # nucleo-financiero · consumo de aportes.aporte_cobrado (debita al participante, acredita al grupo, asienta en el mayor):
    # ENCENDIDO. Sin el, el aporte queda PAGADO en `aportes` y no mueve billetera ni mayor.
    "CONSUMO_DE_APORTES_HABILITADO": "true",
    # CU-20 (carril P): tarifas congela el precio al consumir grupos.grupo_creado y grupos abre el grupo a inscripciones al
    # consumir tarifas.tarifa_congelada. ENCENDIDOS: sin ellos un grupo creado por la API queda en BORRADOR para siempre.
    "CONGELAMIENTO_CONSUMO_HABILITADO": "true",
    # D14: tipo de cambio oficial del tarifario. La antiguedad maxima es PROPUESTA (confirmar con negocio/cumplimiento).
    "TIPO_CAMBIO_FUENTE": "BCB",
    "TIPO_CAMBIO_ANTIGUEDAD_MAXIMA_DIAS": "5",
    # Condicion 102: desvio (%) de una cotizacion manual desde el que autorizarla exige motivo. PROVISORIO (Cumplimiento).
    "TIPO_CAMBIO_MANUAL_DESVIO_MAXIMO": "10",
    # D29: la cotizacion oficial se descarga de la portada del BCB (formato verificado el 2026-12-09) a las 08:00 y 12:00 La Paz.
    "TIPO_CAMBIO_BCB_URL": "https://www.bcb.gob.bo/",
    "TIPO_CAMBIO_BCB_CRON": "0 0 8,12 * * *",
    "APERTURA_CONSUMO_HABILITADO": "true",
    "TURNOS_ENTREGADOS_CONSUMO_HABILITADO": "true",
    # nucleo-financiero · consumo de aportes.aporte_cobrado (debita al participante, acredita al grupo, asienta en el mayor):
    # ENCENDIDO. Sin el, el aporte queda PAGADO en `aportes` y no mueve billetera ni mayor.
    "CONSUMO_DE_APORTES_HABILITADO": "true",
    # nucleo-financiero (carril Q) · quien abre las billeteras: identidad.usuario_registrado abre la de la persona y
    # grupos.grupo_creado la del grupo. ENCENDIDOS: sin ellos nadie tiene billetera (AP-CU13-01 a todos, AP-CU12-02 al aporte).
    # El estado inicial de la billetera de la persona es ACTIVA (decision delegada, a confirmar con Cumplimiento);
    # EN_APERTURA la deja cerrada a toda operacion hasta que exista una senal de activacion (hoy no existe).
    # aportes (carril Q) · compensacion del aporte PAGADO que nucleo no pudo aplicar por falta de saldo: ENCENDIDA.
    "COMPENSACION_CONSUMO_HABILITADO": "true",
    # aportes · pasarela de pagos SIMULADA (doble, regla 65): solo valida en local/test; en otro perfil el arranque falla.
    "APORTES_PASARELA_MODO": "simulada",
    # D30 · interruptor de servidor del dinero real: apagado en desarrollo (aportes no arranca fuera de local/test sin declararlo).
    "DINERO_REAL_HABILITADO": "false",
    # D31 · tope del piloto: en desarrollo sin tope practico (los recorridos y el volumen crean muchos grupos y personas).
    # grupos · en desarrollo no se precalienta el alta: los demas servicios suelen estar apagados.
    "GRUPOS_PRECALENTAMIENTO_HABILITADO": "false",
    "PILOTO_MAX_GRUPOS": "100000",
    "PILOTO_MAX_PERSONAS": "100000",
    "APORTES_PASARELA_PROVEEDOR": "QR_INTEROP",
    # aportes (R-GRP-20) · abre la cuota 1 de cada cupo cuando grupos emite grupo_iniciado: ENCENDIDO.
    # Sin el, ningun grupo puede sortear (AP-CU60-11: la cuota 1 nunca llega a PAGADO).
    "GRUPO_INICIADO_CONSUMO_HABILITADO": "true",
    "PARTICIPANTE_RETIRADO_CONSUMO_HABILITADO": "true",
    "COMISION_DEVENGO_CONSUMO_HABILITADO": "true",
    "GRUPO_PERFECTO_CONSUMO_HABILITADO": "true",
    # transparencia · sello automatico del periodo recaudado (F1.L5.M22): ENCENDIDO.
    "SELLO_POR_PERIODO_CONSUMO_HABILITADO": "true",
    "APERTURA_USUARIOS_HABILITADO": "true",
    "APERTURA_GRUPOS_HABILITADO": "true",
    "APERTURA_ESTADO_INICIAL_USUARIO": "ACTIVA",
    # notificaciones · push (ConfiguracionDePush): APAGADO y SIMULADO en desarrollo, nada sale a la red. Las credenciales de
    # FCM solo se exigen con el interruptor encendido y proveedor fcm; vacias en el repo, la clave privada se carga en
    # Coolify (o en el entorno del operador), nunca aqui.
    "APORTAYA_NOTIFICACIONES_PUSH_HABILITADO": "false",
    # notificaciones · E6: a donde lleva «Abrir tableros»; en desarrollo, el Grafana de observabilidad/compose.yml.
    "TABLEROS_URL": "http://localhost:3000",
    "APORTAYA_NOTIFICACIONES_PUSH_PROVEEDOR": "simulado",
    "APORTAYA_NOTIFICACIONES_PUSH_FCM_PROYECTO": "",
    "APORTAYA_NOTIFICACIONES_PUSH_FCM_CUENTA": "",
    "APORTAYA_NOTIFICACIONES_PUSH_FCM_CLAVEPRIVADA": "",
}

# Variables que un servicio lee por ENLACE RELAJADO de Spring y que su application.yml no nombra con `${...}`:
# `variables_de` solo ve las que el yml declara, asi que estas se listan aca para que el compose las propague.
VARIABLES_SIN_PLACEHOLDER = {
    # nucleo-financiero · clave de su cuenta de servicio (ConfiguracionDeSocios: `@Value` con omision
    # ${NUCLEO_FINANCIERO_SERVICIO_CLAVE:}); el yml nombra telefono y semilla pero no la clave. Sin ella la cuenta queda
    # a medias y la billetera del socio responde 503 AP-CU148-02 (visto en TEST el 2026-12-08).
    "nucleo-financiero": ["NUCLEO_FINANCIERO_SERVICIO_CLAVE", "SOCIOS_CUENTAS_PIMIENTA", "RECARGA_AVISOS_SECRETO"],
    # notificaciones · push (ConfiguracionDePush, PR #642): interruptor + proveedor + credenciales de FCM HTTP v1.
    "notificaciones": [
        "ALARMAS_VIGIA_HABILITADO",
        "APORTAYA_NOTIFICACIONES_PUSH_HABILITADO",
        "APORTAYA_NOTIFICACIONES_PUSH_PROVEEDOR",
        "APORTAYA_NOTIFICACIONES_PUSH_FCM_PROYECTO",
        "APORTAYA_NOTIFICACIONES_PUSH_FCM_CUENTA",
        "APORTAYA_NOTIFICACIONES_PUSH_FCM_CLAVEPRIVADA",
    ],
}

# ── El mismo cuadro, para un entorno DESPLEGADO (Coolify) ───────────────────
#
# Misma fuente y mismo barrido: lo unico que cambia es de donde sale cada valor.
# Aca ninguno es un literal de desarrollo — los secretos llegan como variables del
# entorno, que en Coolify se editan en la interfaz y no viven en el repositorio.
# Un `${...}` que Coolify no conozca lo crea el solo al leer el compose.
COMUNES_DESPLEGADO = {
    "INDICADORES_RELLENO_MESES": "${INDICADORES_RELLENO_MESES:-13}",
    "INDICADORES_RELLENO_DIAS": "${INDICADORES_RELLENO_DIAS:-35}",
    "TABLEROS_CARGOS_QUE_VEN_TODO": "${TABLEROS_CARGOS_QUE_VEN_TODO:-EXECUTIVE_READONLY,AUDITOR_INTERNO,AUDITOR_READONLY,SUPER_ADMIN,DIRECCION}",
    "TABLEROS_CARGOS_QUE_VEN_EL_LIBRO": "${TABLEROS_CARGOS_QUE_VEN_EL_LIBRO:-TESORERIA,CONTABILIDAD,AUDITOR_INTERNO,AUDITOR_READONLY}",
    "TABLEROS_MARGEN_MINIMO": "${TABLEROS_MARGEN_MINIMO:-25}",
    "SALUD_OBJETIVO_SLO": "${SALUD_OBJETIVO_SLO:-99.5}",
    # L4 (2026-12-12): el Prometheus del mismo stack (servicio `prometheus` de este compose). Se puede pisar desde
    # Coolify; vaciarla deja el tablero de sistemas en «fuente no disponible».
    "PROMETHEUS_URL": "${PROMETHEUS_URL:-http://prometheus:9090}",
    "BD_URL": "jdbc:postgresql://pgbouncer:6432/pasanaku",
    "BD_CLAVE": "${BD_CLAVE}",
    "KAFKA_URL": "kafka:9092",
    "JWKS_URI": "http://identidad:8080/.well-known/jwks.json",
    # B-20 (EJEC10): fin de la convivencia del step-up de operador; el entorno lo puede mover sin tocar el repo.
    # R10-20: SIN omision (`${X}` a secas, Coolify la pide siempre): la fecha la decide Pablo (P-18) y un valor
    # inventado por el compose seria el mismo defecto que la omision del application.yml (regla 90.3.4).
    "ENTREGAS_STEP_UP_EXIGIDO_DESDE": "${ENTREGAS_STEP_UP_EXIGIDO_DESDE}",
    # D35: TEST y produccion comparten este archivo, asi que el desembolso automatico nace APAGADO (`:-false`) y se enciende
    # por entorno en TEST (`ENTREGAS_ENTREGA_AUTOMATICA_HABILITADA=true`, el ACH simulado, el secreto y el UUID de la fila
    # ACH_INTERBANCARIA de ESE entorno: `SELECT id FROM aportes.proveedor_pago WHERE codigo = 'ACH_INTERBANCARIA'`).
    # En produccion encenderlo hace que entregas NO arranque (GuardiaDelDesembolsoSimulado): no hay proveedor real.
    "ENTREGAS_ENTREGA_AUTOMATICA_HABILITADA": "${ENTREGAS_ENTREGA_AUTOMATICA_HABILITADA:-false}",
    "ENTREGAS_METODO_DESEMBOLSO": "${ENTREGAS_METODO_DESEMBOLSO:-}",
    "ENTREGAS_PROVEEDOR_DESEMBOLSO_ID": "${ENTREGAS_PROVEEDOR_DESEMBOLSO_ID:-}",
    "ENTREGAS_PROVEEDOR_DESEMBOLSO_HABILITADO": "${ENTREGAS_PROVEEDOR_DESEMBOLSO_HABILITADO:-false}",
    "ENTREGAS_PROVEEDOR_DESEMBOLSO_SECRETO": "${ENTREGAS_PROVEEDOR_DESEMBOLSO_SECRETO:-}",
    "ENTREGAS_ACH_SIMULADO_HABILITADO": "${ENTREGAS_ACH_SIMULADO_HABILITADO:-false}",
    "ENTREGAS_COMPLETAR_TURNOS_HABILITADO": "${ENTREGAS_COMPLETAR_TURNOS_HABILITADO:-false}",
    "ENTREGAS_REENVIO_HABILITADO": "${ENTREGAS_REENVIO_HABILITADO:-false}",
    "GRUPOS_REPARTO_REEMITIR_DESDE": "${GRUPOS_REPARTO_REEMITIR_DESDE:-}",
}

DE_ENTORNO = {
    # El nombre del host es el mismo que en desarrollo porque los contenedores
    # viven en la red `aportaya-interna`, igual que el compose local.
    "ARCHIVOS_URL": "http://minio:9000",
    "ARCHIVOS_BUCKET": "aportaya-archivos",
    "SEGURIDAD_PIMIENTA": "${SEGURIDAD_PIMIENTA}",
    # Vacia = registrar la cuenta de un negocio responde 503 y no escribe (falla cerrado); el resto del servicio arranca.
    "SOCIOS_CUENTAS_PIMIENTA": "${SOCIOS_CUENTAS_PIMIENTA:-}",
    # Llaves del secreto TOTP (identidad, F1.S3.M2). Se cargan en Coolify desde el almacen de
    # secretos; sin ellas identidad NO arranca (regla 90.3.4). Nunca un valor en el repositorio.
    "MFA_LLAVES": "${MFA_LLAVES}",
    "MFA_LLAVE_VIGENTE": "${MFA_LLAVE_VIGENTE}",
    # Fin de la convivencia step-up v1 de identidad (REV-13 B7). La fecha la decide Pablo (P-18) y se carga en
    # Coolify; sin ella identidad NO arranca (regla 90.3.4). Runbook docs/operacion/step-up-gobierno-identidad.md.
    "IDENTIDAD_STEP_UP_V1_HASTA": "${IDENTIDAD_STEP_UP_V1_HASTA}",
    # Llave del cifrado del numero de cuenta de entregas (F1.L2.M07). Sin valor por defecto: sin ella, o igual a
    # la pimienta, entregas NO arranca (regla 90.3.4). Se carga en Coolify antes de promover.
    "ENTREGAS_LLAVE_CIFRADO_CUENTAS": "${ENTREGAS_LLAVE_CIFRADO_CUENTAS}",
    "WEBHOOK_SECRETO": "${WEBHOOK_SECRETO}",
    "APORTES_WEBHOOK_SECRETO": "${APORTES_WEBHOOK_SECRETO}",
    "CERTIFICADOS_CLAVE_FIRMA": "${CERTIFICADOS_CLAVE_FIRMA}",
    "CUENTA_PUENTE_CUSTODIA": "${CUENTA_PUENTE_CUSTODIA}",
    # Sin valor por omision: el saldo maximo lo define Pablo (decision C, 2026-12-10) y nucleo-financiero no arranca sin el.
    "SALDO_MAXIMO_BILLETERA_BOB": "${SALDO_MAXIMO_BILLETERA_BOB}",
    "SALDO_MAXIMO_BILLETERA_USD": "${SALDO_MAXIMO_BILLETERA_USD}",
    "BASE_URL_PUBLICA": "${BASE_URL_PUBLICA}",
    "SIN_NIT_EMISOR": "${SIN_NIT_EMISOR}",
    "NOTIFICATION_EMAIL_PROVIDER": "${NOTIFICATION_EMAIL_PROVIDER}",
    "GMAIL_CLIENT_ID": "${GMAIL_CLIENT_ID}",
    "GMAIL_CLIENT_SECRET": "${GMAIL_CLIENT_SECRET}",
    "GMAIL_REFRESH_TOKEN": "${GMAIL_REFRESH_TOKEN}",
    "GMAIL_FROM_EMAIL": "${GMAIL_FROM_EMAIL}",
    # notificaciones · E6: direccion de Grafana que ve la persona. Vacia: la pantalla explica como pedir acceso.
    "TABLEROS_URL": "${TABLEROS_URL:-}",
    # identidad · ADR-100: APAGADO hasta que el dueño vincule su numero (docs/operacion/whatsapp-otp.md). Encendido sin
    # URL (http://whatsapp:3000) o sin clave, identidad no arranca. Los topes van por debajo de los de la pasarela (40/15 min).
    "IDENTIDAD_WHATSAPP_HABILITADO": "${IDENTIDAD_WHATSAPP_HABILITADO:-false}",
    "IDENTIDAD_WHATSAPP_URL": "${IDENTIDAD_WHATSAPP_URL:-}",
    "IDENTIDAD_WHATSAPP_CLAVE": "${IDENTIDAD_WHATSAPP_CLAVE:-}",
    "IDENTIDAD_WHATSAPP_POR_RED_POR_HORA": "${IDENTIDAD_WHATSAPP_POR_RED_POR_HORA:-5}",
    "IDENTIDAD_WHATSAPP_TOTAL_POR_HORA": "${IDENTIDAD_WHATSAPP_TOTAL_POR_HORA:-28}",
    "IDENTIDAD_WHATSAPP_POR_RED_POR_DIA": "${IDENTIDAD_WHATSAPP_POR_RED_POR_DIA:-20}",
    "IDENTIDAD_WHATSAPP_TOTAL_POR_DIA": "${IDENTIDAD_WHATSAPP_TOTAL_POR_DIA:-140}",
    "IDENTIDAD_WHATSAPP_VERIFICACIONES_POR_RED": "${IDENTIDAD_WHATSAPP_VERIFICACIONES_POR_RED:-15}",
    "IDENTIDAD_WHATSAPP_VERIFICACIONES_POR_NUMERO": "${IDENTIDAD_WHATSAPP_VERIFICACIONES_POR_NUMERO:-15}",
    "IDENTIDAD_WHATSAPP_VERIFICACIONES_EN_TOTAL": "${IDENTIDAD_WHATSAPP_VERIFICACIONES_EN_TOTAL:-50}",
    "IDENTIDAD_WHATSAPP_RESERVA_INGRESO_POR_HORA": "${IDENTIDAD_WHATSAPP_RESERVA_INGRESO_POR_HORA:-8}",
    "IDENTIDAD_WHATSAPP_RESERVA_INGRESO_POR_DIA": "${IDENTIDAD_WHATSAPP_RESERVA_INGRESO_POR_DIA:-30}",
    "IDENTIDAD_WHATSAPP_RESERVA_INGRESO_VERIFICACIONES": "${IDENTIDAD_WHATSAPP_RESERVA_INGRESO_VERIFICACIONES:-15}",
    # identidad · P2 (2026-12-04): codigo de correo fijo SOLO en TEST; vacio = aleatorio. Con production no se lee.
    "CODIGO_CORREO_FIJO": "${CODIGO_CORREO_FIJO:-}",
    # identidad · cuantos correos manda en 24 horas (condicion 158). Las cinco partes mas NOTIFICACIONES_CORREO_TOPE_DIARIO
    # tienen que quedar por debajo del limite de la casilla que comparten.
    "IDENTIDAD_CORREO_ALTA": "${IDENTIDAD_CORREO_ALTA:-35}",
    "IDENTIDAD_CORREO_RECUPERACION": "${IDENTIDAD_CORREO_RECUPERACION:-15}",
    "IDENTIDAD_CORREO_RECUPERACION_POR_PERSONA": "${IDENTIDAD_CORREO_RECUPERACION_POR_PERSONA:-3}",
    "IDENTIDAD_CORREO_RECUPERACION_POR_RED": "${IDENTIDAD_CORREO_RECUPERACION_POR_RED:-6}",
    "IDENTIDAD_CORREO_INGRESO": "${IDENTIDAD_CORREO_INGRESO:-20}",
    "IDENTIDAD_CORREO_INGRESO_POR_PERSONA": "${IDENTIDAD_CORREO_INGRESO_POR_PERSONA:-4}",
    "IDENTIDAD_CORREO_INGRESO_POR_RED": "${IDENTIDAD_CORREO_INGRESO_POR_RED:-8}",
    "IDENTIDAD_CORREO_DINERO": "${IDENTIDAD_CORREO_DINERO:-200}",
    "IDENTIDAD_CORREO_DINERO_POR_PERSONA": "${IDENTIDAD_CORREO_DINERO_POR_PERSONA:-10}",
    "IDENTIDAD_MEDIDAS_CORREO_ALCANZA": "${IDENTIDAD_MEDIDAS_CORREO_ALCANZA:-false}",
    "IDENTIDAD_CORREO_SOCIO": "${IDENTIDAD_CORREO_SOCIO:-10}",
    "IDENTIDAD_CORREO_SOCIO_POR_PERSONA": "${IDENTIDAD_CORREO_SOCIO_POR_PERSONA:-2}",
    "IDENTIDAD_CORREO_SOCIO_POR_NEGOCIO": "${IDENTIDAD_CORREO_SOCIO_POR_NEGOCIO:-4}",
    "IDENTIDAD_CORREO_INTERNO": "${IDENTIDAD_CORREO_INTERNO:-30}",
    "IDENTIDAD_CORREO_INTERNO_POR_PERSONA": "${IDENTIDAD_CORREO_INTERNO_POR_PERSONA:-10}",
    "IDENTIDAD_CORREO_ALTA_POR_RED": "${IDENTIDAD_CORREO_ALTA_POR_RED:-20}",
    # identidad · ingresos a la vez: menos que sus conexiones (SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE) y 64 MiB cada uno
    # fuera de Java. Si no entran, identidad no arranca y lo dice.
    "IDENTIDAD_INGRESOS_A_LA_VEZ": "${IDENTIDAD_INGRESOS_A_LA_VEZ:-4}",
    "IDENTIDAD_INGRESOS_DE_SERVICIOS": "${IDENTIDAD_INGRESOS_DE_SERVICIOS:-1}",
    # identidad · L4 (2026-12-12): base del enlace de invitacion del operador. SIN omision (`${X}` a secas, Coolify la
    # pide siempre): vacia o en localhost, identidad no arranca (EmisorDeInvitaciones, regla 90.3.4).
    "URL_BACKOFFICE": "${URL_BACKOFFICE}",
    # notificaciones · L4: proveedor de CORREO. `simulado` por omision (no sale nada); `gmail_api` manda por la API de
    # Gmail con las mismas GMAIL_* de identidad, y sin ellas notificaciones no arranca.
    "NOTIFICACIONES_CORREO_PROVEEDOR": "${NOTIFICACIONES_CORREO_PROVEEDOR:-simulado}",
    "NOTIFICACIONES_CORREO_TOPE_DIARIO": "${NOTIFICACIONES_CORREO_TOPE_DIARIO:-180}",
    "NOTIFICACIONES_CORREO_RESERVADO": "${NOTIFICACIONES_CORREO_RESERVADO:-80}",
    "NOTIFICACIONES_CORREO_ALARMAS": "${NOTIFICACIONES_CORREO_ALARMAS:-40}",
    # notificaciones · L4: el despachador de cola_envio (CU-83) nace ENCENDIDO en el desplegado; sin el no sale ningun
    # mensaje. Se apaga con NOTIFICACIONES_DESPACHO_HABILITADO=false.
    "NOTIFICACIONES_DESPACHO_HABILITADO": "${NOTIFICACIONES_DESPACHO_HABILITADO:-true}",
    # CU-181 (ADR-086): los avisos comerciales al telefono nacen apagados; los enciende Operacion.
    "NOTIFICACIONES_CAMPANAS_HABILITADO": "${NOTIFICACIONES_CAMPANAS_HABILITADO:-false}",
    # CU-183 (ADR-087): elegir publico por historial de compras espera a Legal.
    "PUBLICIDAD_PUBLICOS_POR_COMPRAS": "${PUBLICIDAD_PUBLICOS_POR_COMPRAS:-false}",
    # Con la cuenta SERVICIO_NOTIFICACIONES le pregunta a identidad quienes lo permiten hoy. Sin ella no sale ninguna.
    "NOTIFICACIONES_CONSULTAS_HABILITADO": "${NOTIFICACIONES_CONSULTAS_HABILITADO:-false}",
    # CU-81: recordatorios de cuota. Apagados; piden ademas las consultas encendidas y la escalera cargada.
    "NOTIFICACIONES_RECORDATORIOS_HABILITADO": "${NOTIFICACIONES_RECORDATORIOS_HABILITADO:-false}",
    "NOTIFICACIONES_SERVICIO_TELEFONO": "${NOTIFICACIONES_SERVICIO_TELEFONO:-}",
    "NOTIFICACIONES_SERVICIO_CLAVE": "${NOTIFICACIONES_SERVICIO_CLAVE:-}",
    "NOTIFICACIONES_SERVICIO_TOTP_SEMILLA": "${NOTIFICACIONES_SERVICIO_TOTP_SEMILLA:-}",
    # notificaciones · condicion 173: avisa por la campana si el servicio `alarmas` pasa 10 minutos sin completar una vuelta.
    "ALARMAS_VIGIA_HABILITADO": "${ALARMAS_VIGIA_HABILITADO:-true}",
    # Con una sola replica la clave generada en memoria alcanza, pero aca se deja
    # inyectable: el dia que haya dos, cada una firmaria distinto y los tokens de
    # una los rechazaria la otra (ADR-037).
    "JWT_CLAVE_FIRMA": "${JWT_CLAVE_FIRMA}",
    # Opcional (`:-`): vacia fuera de una rotacion. Con `${X}` a secas Coolify la pediria siempre.
    "JWT_CLAVE_FIRMA_ANTERIOR": "${JWT_CLAVE_FIRMA_ANTERIOR:-}",
    # Secretos nuevos: se cargan en Coolify; el servicio no levanta sin ellos (regla 90.3.4).
    "INVITACIONES_CLAVE": "${INVITACIONES_CLAVE}",
    "QR_INTERNO_CLAVE": "${QR_INTERNO_CLAVE}",
    # Opcional: sin ella los servicios arrancan, lo avisan y los avisos por correo no salen.
    "CONTACTO_LLAVES": "${CONTACTO_LLAVES:-}",
    "CONTACTO_LLAVE_VIGENTE": "${CONTACTO_LLAVE_VIGENTE:-}",
    # Inversiones queda con el aliado DESHABILITADO hasta que exista uno contratado (DR-INV-01).
    "INVERSIONES_ALIADO_MODO": "deshabilitado",
    # Inversiones NUEVAS apagadas en todos los ambientes (decision del usuario 2026-12-25, ADR-094). No frena rescates.
    "INVERSIONES_ORDENES_HABILITADAS": "${INVERSIONES_ORDENES_HABILITADAS:-false}",
    # Rescates nuevos: prendidos por decision del usuario (ADR-094).
    "INVERSIONES_RESCATES_HABILITADOS": "${INVERSIONES_RESCATES_HABILITADOS:-true}",
    "INVERSIONES_ALIADO_URL": "http://127.0.0.1:4030",
    "INVERSIONES_ALIADO_API_KEY": "${INVERSIONES_ALIADO_API_KEY:-}",
    "INVERSIONES_ALIADO_FIRMA_SECRETO": "${INVERSIONES_ALIADO_FIRMA_SECRETO:-}",
    "INVERSIONES_LIBRO_CREDENCIAL_SERVICIO": "${INVERSIONES_LIBRO_CREDENCIAL_SERVICIO:-}",
    # Cuenta de servicio de inversiones en identidad (rol SERVICIO_INVERSIONES). Vacias en el repo: las pone quien
    # opera el entorno; con una de las cuatro puesta y otra no, inversiones NO arranca.
    "INVERSIONES_SERVICIO_TELEFONO": "${INVERSIONES_SERVICIO_TELEFONO:-}",
    "INVERSIONES_SERVICIO_CLAVE": "${INVERSIONES_SERVICIO_CLAVE:-}",
    "INVERSIONES_SERVICIO_TOTP_SEMILLA": "${INVERSIONES_SERVICIO_TOTP_SEMILLA:-}",
    # Cuenta de servicio de entregas en identidad (rol SERVICIO_ENTREGAS): con ella entregas le paga al vendedor de un
    # turno (pago-a-tercero). Vacias en el repo: las pone quien opera el entorno; a medias, entregas NO arranca.
    "ENTREGAS_LIBRO_CREDENCIAL_SERVICIO": "${ENTREGAS_LIBRO_CREDENCIAL_SERVICIO:-}",
    "ENTREGAS_SERVICIO_TELEFONO": "${ENTREGAS_SERVICIO_TELEFONO:-}",
    "ENTREGAS_SERVICIO_CLAVE": "${ENTREGAS_SERVICIO_CLAVE:-}",
    "ENTREGAS_SERVICIO_TOTP_SEMILLA": "${ENTREGAS_SERVICIO_TOTP_SEMILLA:-}",
    # Cuenta de servicio de aportes en identidad (rol SERVICIO_APORTES, H3.S1.M5): con ella aportes lee el saldo del pozo del
    # mayor. Vacias en el repo: las pone quien opera el entorno; sin ellas el cuadre con el mayor dice SIN_MAYOR (falla cerrado).
    "APORTES_SERVICIO_TELEFONO": "${APORTES_SERVICIO_TELEFONO:-}",
    "APORTES_SERVICIO_CLAVE": "${APORTES_SERVICIO_CLAVE:-}",
    "APORTES_SERVICIO_TOTP_SEMILLA": "${APORTES_SERVICIO_TOTP_SEMILLA:-}",
    # Cuenta de servicio de grupos en identidad (rol SERVICIO_GRUPOS): con ella grupos lee la etapa de reputacion de
    # quien entra a un grupo (GET /reputacion/etapas/de-personas). Vacias en el repo: las pone quien opera el entorno;
    # sin ellas toda alta de grupo y todo ingreso fallan cerrados.
    "GRUPOS_TRANSPARENCIA_CREDENCIAL_SERVICIO": "${GRUPOS_TRANSPARENCIA_CREDENCIAL_SERVICIO:-}",
    "GRUPOS_SERVICIO_TELEFONO": "${GRUPOS_SERVICIO_TELEFONO:-}",
    "GRUPOS_SERVICIO_CLAVE": "${GRUPOS_SERVICIO_CLAVE:-}",
    "GRUPOS_SERVICIO_TOTP_SEMILLA": "${GRUPOS_SERVICIO_TOTP_SEMILLA:-}",
    # Cuenta de servicio de garantia en identidad (rol SERVICIO_GARANTIA, F1.L1.M07): se cargan en Coolify. Con
    # `${X:-}` y no "" literal, para que Coolify pueda ponerlas; vacias = sin cuenta (el recaudo no se pregunta,
    # falla cerrado). A medias (telefono sin clave o sin semilla TOTP), garantia NO arranca.
    "GARANTIA_SERVICIO_TELEFONO": "${GARANTIA_SERVICIO_TELEFONO:-}",
    "GARANTIA_SERVICIO_CLAVE": "${GARANTIA_SERVICIO_CLAVE:-}",
    "GARANTIA_SERVICIO_TOTP_SEMILLA": "${GARANTIA_SERVICIO_TOTP_SEMILLA:-}",
    # Cuentas de servicio de cumplimiento, erp y publicidad en identidad (lote I): se cargan en Coolify, mismo
    # patron que garantia (`${X:-}`, nunca un valor literal). Vacias = sin cuenta, falla cerrado.
    "CUMPLIMIENTO_SERVICIO_TELEFONO": "${CUMPLIMIENTO_SERVICIO_TELEFONO:-}",
    "CUMPLIMIENTO_SERVICIO_CLAVE": "${CUMPLIMIENTO_SERVICIO_CLAVE:-}",
    "CUMPLIMIENTO_SERVICIO_TOTP_SEMILLA": "${CUMPLIMIENTO_SERVICIO_TOTP_SEMILLA:-}",
    # CU-114: apagado hasta que Contabilidad diga el plazo de vencimiento. Encendido sin plazo, erp no arranca.
    "ERP_FACTURAS_PUBLICIDAD_HABILITADO": "${ERP_FACTURAS_PUBLICIDAD_HABILITADO:-false}",
    "ERP_FACTURAS_PUBLICIDAD_DIAS_VENCIMIENTO": "${ERP_FACTURAS_PUBLICIDAD_DIAS_VENCIMIENTO:-}",
    # CU-102: vacias, cargar o confirmar la cuenta de un proveedor responde 503 y no escribe; el resto de erp anda.
    "ERP_LLAVE_CIFRADO_CUENTAS": "${ERP_LLAVE_CIFRADO_CUENTAS:-}",
    "ERP_ESPERA_CUENTA_PROVEEDOR": "${ERP_ESPERA_CUENTA_PROVEEDOR:-}",
    "ERP_SERVICIO_TELEFONO": "${ERP_SERVICIO_TELEFONO:-}",
    "ERP_SERVICIO_CLAVE": "${ERP_SERVICIO_CLAVE:-}",
    "ERP_SERVICIO_TOTP_SEMILLA": "${ERP_SERVICIO_TOTP_SEMILLA:-}",
    # F4.L5.M52: cuenta de servicio de transparencia (SERVICIO_TRANSPARENCIA), mismo patron que erp (`${X:-}`).
    "TRANSPARENCIA_SERVICIO_TELEFONO": "${TRANSPARENCIA_SERVICIO_TELEFONO:-}",
    "TRANSPARENCIA_SERVICIO_CLAVE": "${TRANSPARENCIA_SERVICIO_CLAVE:-}",
    "TRANSPARENCIA_SERVICIO_TOTP_SEMILLA": "${TRANSPARENCIA_SERVICIO_TOTP_SEMILLA:-}",
    "PUBLICIDAD_SERVICIO_TELEFONO": "${PUBLICIDAD_SERVICIO_TELEFONO:-}",
    "PUBLICIDAD_SERVICIO_CLAVE": "${PUBLICIDAD_SERVICIO_CLAVE:-}",
    "PUBLICIDAD_SERVICIO_TOTP_SEMILLA": "${PUBLICIDAD_SERVICIO_TOTP_SEMILLA:-}",
    # Cuenta de servicio de kyc en identidad (rol SERVICIO_KYC, H4.S3.M4): se carga en Coolify, mismo patron que
    # garantia (`${X:-}`). Vacias = sin cuenta, falla cerrado. SEGURIDAD_PIMIENTA de kyc es la misma variable que la
    # de identidad, a proposito: los hashes de documento anteriores a la mudanza se calcularon con ella.
    "KYC_CREDENCIAL_SERVICIO": "${KYC_CREDENCIAL_SERVICIO:-}",
    "KYC_SERVICIO_TELEFONO": "${KYC_SERVICIO_TELEFONO:-}",
    "KYC_SERVICIO_CLAVE": "${KYC_SERVICIO_CLAVE:-}",
    "KYC_SERVICIO_TOTP_SEMILLA": "${KYC_SERVICIO_TOTP_SEMILLA:-}",
    # nucleo-financiero · CU-15: la pagina publica que comprueba un extracto (https), que va en su QR. Vacia: solo el codigo.
    "URL_COMPROBAR_EXTRACTO": "${URL_COMPROBAR_EXTRACTO:-}",
    # CU-134: apagado hasta que el usuario decida si una cuenta suspendida baja su propio extracto.
    "CUENTA_SUSPENDIDA_BAJA_SU_EXTRACTO": "${CUENTA_SUSPENDIDA_BAJA_SU_EXTRACTO:-false}",
    # Cuenta de servicio de nucleo-financiero en identidad (rol SERVICIO_NUCLEO_FINANCIERO, MKT Ola 2 L2): se carga en
    # Coolify, mismo patron que garantia (`${X:-}`, nunca un valor literal). Vacias = sin cuenta: la billetera del socio
    # responde 503 (falla cerrado).
    "NUCLEO_FINANCIERO_SERVICIO_TELEFONO": "${NUCLEO_FINANCIERO_SERVICIO_TELEFONO:-}",
    "NUCLEO_FINANCIERO_SERVICIO_CLAVE": "${NUCLEO_FINANCIERO_SERVICIO_CLAVE:-}",
    "NUCLEO_FINANCIERO_SERVICIO_TOTP_SEMILLA": "${NUCLEO_FINANCIERO_SERVICIO_TOTP_SEMILLA:-}",
    "NUCLEO_FINANCIERO_URL": "http://nucleo-financiero:8080",
    # Solo la leen staging/production (application-<perfil>.yml): sin valor por omision y nunca
    # `*`; el servicio no arranca si falta. Con el perfil `local` no tiene efecto. No es un secreto.
    "APORTAYA_CORS_ORIGENES": "${APORTAYA_CORS_ORIGENES}",
    # Nucleo-financiero · consumo de asientos de garantia (D5), ENCENDIDO en TEST con un mapeo SINTETICO de
    # cuentas logicas (arbol 9 de infra/seeders/minimos/22-cuentas-de-sistema.json, apto_produccion=false). Cada valor
    # se puede pisar desde Coolify sin tocar el repo; el perfil `production` se niega a arrancar mientras
    # CUENTAS_LOGICAS_APTO_PRODUCCION no sea true, y tambien si este consumo se apaga (GuardiaDeCuentasLogicas).
    "CONSUMO_DE_ASIENTOS_HABILITADO": "${CONSUMO_DE_ASIENTOS_HABILITADO:-true}",
    # nucleo-financiero · completar en la billetera las entregas y coberturas viejas. Apagado hasta que Contabilidad revise la
    # consulta despliegue/diagnosticos/grupos_con_billetera_distinta_del_mayor.sql.
    "COMPLETAR_BILLETERAS_HABILITADO": "${COMPLETAR_BILLETERAS_HABILITADO:-false}",
    "RECARGA_AVISOS_PROVEEDOR": "${RECARGA_AVISOS_PROVEEDOR:-}",
    "RECARGA_AVISOS_SECRETO": "${RECARGA_AVISOS_SECRETO:-}",
    "RECARGA_VENCIDAS_PLAZO": "${RECARGA_VENCIDAS_PLAZO:-PT72H}",
    "RECARGA_VENCIDAS_CADA": "${RECARGA_VENCIDAS_CADA:-PT15M}",
    # nucleo-financiero · reversar a mano un pago con QR: apagado hasta que se decida como se hace.
    "REVERSO_DE_PAGO_CON_QR_HABILITADO": "${REVERSO_DE_PAGO_CON_QR_HABILITADO:-false}",
    "REVERSO_DE_CUOTA_CON_QR_HABILITADO": "${REVERSO_DE_CUOTA_CON_QR_HABILITADO:-false}",
    "RESTITUCION_ASUMIR_PERDIDA_HABILITADO": "${RESTITUCION_ASUMIR_PERDIDA_HABILITADO:-false}",
    "RESTITUCION_DEVOLVER_HABILITADO": "${RESTITUCION_DEVOLVER_HABILITADO:-false}",
    "RESTITUCION_AVISO_PREVIO_HABILITADO": "${RESTITUCION_AVISO_PREVIO_HABILITADO:-false}",
    # El plazo del descargo de la mora y el del reclamo de un cobro (CU-245): uno solo.
    "DIAS_HABILES_DE_DESCARGO": "${DIAS_HABILES_DE_DESCARGO:-5}",
    # aportes · reembolsar una cuota que no se pago con la billetera.
    "REEMBOLSO_DE_OTROS_CANALES_HABILITADO": "${REEMBOLSO_DE_OTROS_CANALES_HABILITADO:-false}",
    "TARIFAS_PREAVISO_DESDE_CONSTANCIA": "${TARIFAS_PREAVISO_DESDE_CONSTANCIA:-false}",
    # notificaciones · el aviso de un precio nuevo (CU-34). Apagado: falta el contrato de a quienes les va a regir.
    "NOTIFICACIONES_AVISO_DE_TARIFARIO_HABILITADO": "${NOTIFICACIONES_AVISO_DE_TARIFARIO_HABILITADO:-false}",
    # tarifas · pedir y aprobar la anulacion de una factura (CU-32). Apagado: falta definir el registro ante el SIN.
    "TARIFAS_ANULACION_DE_FACTURAS_HABILITADA": "${TARIFAS_ANULACION_DE_FACTURAS_HABILITADA:-false}",
    # nucleo-financiero · consumo de socios (MKT Ola 2 L2): ENCENDIDO por omision desde el 2026-12-25. Apagado, la compra en
    # la tienda y el retiro del negocio mueven plata sin asiento, y nadie lo cargaba en TEST. Produccion no queda abierta:
    # sin CUENTAS_LOGICAS_APTO_PRODUCCION=true el servicio no arranca (GuardiaDeCuentasLogicas). Apagarlo con el consumo de
    # asientos encendido tampoco arranca (GuardiaDeAsientosDeSocios).
    "CONSUMO_DE_SOCIOS_HABILITADO": "${CONSUMO_DE_SOCIOS_HABILITADO:-true}",
    # conversaciones · con la cuenta suspendida se pide ayuda a soporte . Apagado en TEST y en produccion: CU-134 A-4
    # (Pablo, 2026-11-26) deja bloqueado reclamar. Encenderlo lo decide el usuario.
    "CUENTA_SUSPENDIDA_PIDE_SOPORTE": "${CUENTA_SUSPENDIDA_PIDE_SOPORTE:-false}",
    # auditoria · cuantos tableros propios puede guardar cada persona (CU-240); el mismo valor que su application.yml.
    "TABLEROS_POR_PERSONA": "${TABLEROS_POR_PERSONA:-30}",
    # identidad · el telefono de un integrante para su grupo: APAGADO por omision en TEST y produccion (condicion 210).
    "CONTACTO_EN_GRUPO_HABILITADO": "${CONTACTO_EN_GRUPO_HABILITADO:-false}",
    # MKT Ola 2 (CU-149, D4, ADR-065 §2): retiros del socio APAGADOS por omision en todo entorno del compose de Coolify
    # (TEST y produccion comparten este archivo; solo cambia PERFIL_SPRING). Tampoco TEST los
    # enciende todavia: sin la consulta de freno de publicidad cada retiro se rechaza. Si esa variable esta cargada en true
    # en Coolify, hay que apagarla. Con el perfil `production` y la bandera en true, el
    # servicio no arranca sin el dictamen L-11 (GuardiaDeRetirosDeSocio). Hallazgo H3 de R0 #620: con `:-true` la
    # variable pisaba el false del application.yml y los retiros quedaban encendidos en produccion.
    # El enfriamiento (D15, A2-2) se puede pisar desde Coolify.
    "SOCIOS_RETIROS_HABILITADOS": "${SOCIOS_RETIROS_HABILITADOS:-false}",
    "SOCIOS_DEVOLUCION_UNICA_HABILITADA": "${SOCIOS_DEVOLUCION_UNICA_HABILITADA:-false}",
    "SOCIOS_DECLARACION_SIN_VINCULO_EXIGIDA": "${SOCIOS_DECLARACION_SIN_VINCULO_EXIGIDA:-false}",
    # Condicion 133: los pedidos desde esta fecha (con zona) salen solos; los de antes, con dos firmas de Tesoreria. Vacia: todos.
    "SOCIOS_RETIROS_DESPACHO_DESDE": "${SOCIOS_RETIROS_DESPACHO_DESDE:-}",
    "SOCIOS_RETIROS_DICTAMEN_L11": "${SOCIOS_RETIROS_DICTAMEN_L11:-false}",
    "SOCIOS_RETIROS_ENFRIAMIENTO": "${SOCIOS_RETIROS_ENFRIAMIENTO:-PT72H}",
    # Condicion 108, cerrada: el portal pide el codigo del retiro con cuenta, destino, importe y clave, y el servidor lo exige.
    # Fijo a proposito: Coolify no lo puede bajar, y en produccion con false no arranca (GuardiaDeSimulaciones).
    "SOCIOS_RETIRO_EXIGIR_LIGADO": "true",
    # nucleo-financiero · simulaciones de dinero (E1): APAGADAS por omision, este archivo lo comparten TEST y produccion. TEST
    # las enciende en Coolify con RETIRO_DESEMBOLSO_MODO=prueba y el id de un socio ACTIVO en QR_NEGOCIO_DE_PRUEBA_SOCIO.
    # Fuera de los perfiles local/test, con cualquiera de las dos el servicio no arranca (GuardiaDeSimulaciones).
    "RETIRO_DESEMBOLSO_MODO": "${RETIRO_DESEMBOLSO_MODO:-proveedor}",
    "RETIROS_CUPO_PONER_AL_DIA": "${RETIROS_CUPO_PONER_AL_DIA:-false}",
    # 3.0.0 · el segundo factor de transferir y comprar es obligatorio y el servicio lo exige por omision. Comprar ya lo EXIGE: la
    # app y publicidad mandan la evidencia. Transferir tambien: la app ya manda la confirmacion (E1 H4.S2.M6). pagarQr no tiene
    # interruptor. En produccion van los dos en true: con false el servicio NO arranca (GuardiaDeSimulaciones).
    "TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR": "${TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR:-true}",
    "COMPRA_EXIGIR_SEGUNDO_FACTOR": "${COMPRA_EXIGIR_SEGUNDO_FACTOR:-true}",
    # Condicion 250: cada cuanto vuelve solo el saldo apartado que vencio. "-" lo apaga (para empezar de a poco si hay mucho acumulado).
    "APORTAYA_RETENCION_VENCIMIENTO_CRON": "${APORTAYA_RETENCION_VENCIMIENTO_CRON:-40 * * * * *}",
    "APORTAYA_RETENCION_VENCIMIENTO_MARGEN": "${APORTAYA_RETENCION_VENCIMIENTO_MARGEN:-PT24H}",
    # entregas 6.0.0 · sin valor en Coolify, EXIGE el codigo. Solo TEST puede ponerlo en false mientras la app (E2) no lo mande.
    "CUENTA_DESTINO_EXIGIR_SEGUNDO_FACTOR": "${CUENTA_DESTINO_EXIGIR_SEGUNDO_FACTOR:-true}",
    "PAGO_AUTOMATICO_HABILITADO": "${PAGO_AUTOMATICO_HABILITADO:-false}",
    "CUOTA_POR_QR_HABILITADO": "${CUOTA_POR_QR_HABILITADO:-false}",
    "CUOTA_POR_QR_VIGENCIA": "${CUOTA_POR_QR_VIGENCIA:-}",
    # El pago con QR en el local no le cobra comision al negocio (decision del usuario, 2026-12-25). TARIFARIO la tomaria de tarifas.
    "QR_COMISION_EN_EL_LOCAL": "${QR_COMISION_EN_EL_LOCAL:-CERO}",
    "QR_NEGOCIO_DE_PRUEBA_SOCIO": "${QR_NEGOCIO_DE_PRUEBA_SOCIO:-}",
    # CU-145: la URL publica del portal del socio en TEST (la pone quien opera el entorno).
    "PORTAL_SOCIOS_URL": "${PORTAL_SOCIOS_URL:-}",
    # Cumplimiento · listas SIMULADAS (decision del usuario, 2026-12-25): solo TEST, y solo si se carga la variable en true.
    # Sin ella el cribado falla cerrado (503); con PERFIL_SPRING=production el servicio no arranca. Ver despliegue/TEST.md.
    "DILIGENCIAS_REPUBLICAR_AL_ARRANCAR": "${DILIGENCIAS_REPUBLICAR_AL_ARRANCAR:-false}",
    "CRIBADO_LISTAS_SIMULADAS": "${CRIBADO_LISTAS_SIMULADAS:-false}",
    "CRIBADO_DOBLE_DISPONIBLE": "${CRIBADO_DOBLE_DISPONIBLE:-true}",
    "CRIBADO_DOBLE_REGISTROS": "${CRIBADO_DOBLE_REGISTROS:-Empresa Sintetica Restringida SRL|9990001;Comercial Ficticia de Prueba SA|}",
    "CRIBADO_DOBLE_SIN_RESPUESTA": "${CRIBADO_DOBLE_SIN_RESPUESTA:-Empresa Sintetica Sin Fuente SRL}",
    # Vacia no traba el arranque: los documentos nuevos quedan sin comparar y se avisa en la bitacora.
    "DOCUMENTO_HUELLA_CLAVE": "${DOCUMENTO_HUELLA_CLAVE:-}",
    "CRIBADO_PERSONAS_HABILITADO": "${CRIBADO_PERSONAS_HABILITADO:-false}",
    "CRIBADO_HUELLA_CLAVE": "${CRIBADO_HUELLA_CLAVE:-}",
    # Configuracion reservada del cotejo: sin valor por omision, a proposito. La carga quien opera el entorno.
    "CRIBADO_CRITERIOS_UMBRAL_SIMILITUD": "${CRIBADO_CRITERIOS_UMBRAL_SIMILITUD:-}",
    "CRIBADO_CRITERIOS_REGLAS_FUERTE": "${CRIBADO_CRITERIOS_REGLAS_FUERTE:-}",
    "CRIBADO_CRITERIOS_REGLAS_REVISAR": "${CRIBADO_CRITERIOS_REGLAS_REVISAR:-}",
    "CRIBADO_CRITERIOS_PALABRAS_SIN_PESO": "${CRIBADO_CRITERIOS_PALABRAS_SIN_PESO:-}",
    "CRIBADO_CRITERIOS_VIGENCIA_DESCARTE_DIAS": "${CRIBADO_CRITERIOS_VIGENCIA_DESCARTE_DIAS:-}",
    # CU-143 / CU-147: lista de documentos que el expediente exige (a confirmar con legal), nivel de KYC del representante.
    # Se pueden pisar desde Coolify; no son secretos.
    "SOCIOS_KYB_DOCUMENTOS_OBLIGATORIOS": "${SOCIOS_KYB_DOCUMENTOS_OBLIGATORIOS:-NIT,MATRICULA_SEPREC,PODER_REPRESENTANTE}",
    # CU-167 · secreto de los codigos de entrega (32 caracteres o mas). Vacio: con PERFIL_SPRING=production el servicio NO
    # arranca; en TEST (local) arranca y las entregas responden 503 AP-CU167-05 (falla cerrado). Cambiarlo solo anula los codigos vigentes, que duran 10 minutos.
    "PUBLICIDAD_ENTREGA_PEPPER": "${PUBLICIDAD_ENTREGA_PEPPER:-}",
    "SOCIOS_KYB_UMBRAL_PARTICIPACION": "${SOCIOS_KYB_UMBRAL_PARTICIPACION:-20}",
    "SOCIOS_URL_IMAGENES": "${SOCIOS_URL_IMAGENES:-}",
    "ENLACES_URL_BASE": "${ENLACES_URL_BASE:-}",
    "ENLACES_URL_PAGINAS": "${ENLACES_URL_PAGINAS:-}",
    "ENLACES_URL_TIENDA_ANDROID": "${ENLACES_URL_TIENDA_ANDROID:-}",
    "ENLACES_URL_TIENDA_IOS": "${ENLACES_URL_TIENDA_IOS:-}",
    "ENLACES_DOMINIOS_PERMITIDOS": "${ENLACES_DOMINIOS_PERMITIDOS:-}",
    # CU-114: APAGADO hasta que erp cierre la cuenta por cobrar de la factura corregida.
    "PUBLICIDAD_RECLAMOS_HABILITADOS": "${PUBLICIDAD_RECLAMOS_HABILITADOS:-false}",
    # auditoria · CU-07: APAGADO hasta que cada servicio ejecute el borrado (condicion 248).
    "BORRADO_DE_DATOS_HABILITADO": "${BORRADO_DE_DATOS_HABILITADO:-false}",
    "KYC_NIVEL_COMPLETO_HABILITADO": "${KYC_NIVEL_COMPLETO_HABILITADO:-false}",
    "PUBLICIDAD_APROBAR_CORRECCIONES": "${PUBLICIDAD_APROBAR_CORRECCIONES:-false}",
    # garantia · modelo A (ADR-056): APAGADO hasta la opinion de Cumplimiento (F3.S3.M7). Encenderlo exige cargar antes
    # sus parametros financieros, que no tienen valor por defecto: sin ellos garantia no arranca (F3.L2.M14).
    "MODELO_A_HABILITADO": "${MODELO_A_HABILITADO:-false}",
    "MODELO_A_CUENTA_DEL_FONDO_BOB": "${MODELO_A_CUENTA_DEL_FONDO_BOB:-}",
    "MODELO_A_CUENTA_DEL_FONDO_USD": "${MODELO_A_CUENTA_DEL_FONDO_USD:-}",
    "GARANTIA_DEUDA_DIAS_PARA_EXIGIR": "${GARANTIA_DEUDA_DIAS_PARA_EXIGIR:-}",
    "GARANTIA_DEUDA_ANIOS_DE_PRESCRIPCION": "${GARANTIA_DEUDA_ANIOS_DE_PRESCRIPCION:-}",
    "REPARTO_DE_RECARGOS_HABILITADO": "${REPARTO_DE_RECARGOS_HABILITADO:-false}",
    # garantia y grupos · CU-66 y CU-67: APAGADO hasta que el reemplazo cambie el titular y la disolucion pague.
    "REEMPLAZO_Y_DISOLUCION_HABILITADO": "${REEMPLAZO_Y_DISOLUCION_HABILITADO:-false}",
    # grupos · CU-64: APAGADO hasta recorrer el traspaso con los servicios que le pagan al nuevo titular.
    "TRASPASO_DE_CUPO_HABILITADO": "${TRASPASO_DE_CUPO_HABILITADO:-false}",
    # garantia · expediente automatico de CU-25 (P-16, EJEC-19b R19-02): ENCENDIDO desde EJEC-19d (grupos expone el titular).
    "EXPEDIENTE_AUTOMATICO_HABILITADO": "${EXPEDIENTE_AUTOMATICO_HABILITADO:-true}",
    "EXPEDIENTE_AVISAR_DE_NUEVO_HABILITADO": "${EXPEDIENTE_AVISAR_DE_NUEVO_HABILITADO:-true}",
    "EXPEDIENTE_AVISOS_DE_PLAZO_HABILITADO": "${EXPEDIENTE_AVISOS_DE_PLAZO_HABILITADO:-true}",
    "EXIGIR_CUENTA_DE_SERVICIO": "${EXIGIR_CUENTA_DE_SERVICIO:-true}",
    # identidad · D39: codigo por correo para operadores, SOLO TEST. Opcional (`:-false`): produccion no lo carga.
    "IDENTIDAD_FACTOR_CORREO_OPERADOR": "${IDENTIDAD_FACTOR_CORREO_OPERADOR:-false}",
    # identidad · CU-197: correos de personas, solo en el entorno (docs/operacion/ingreso-al-backoffice.md). Opcional.
    "IDENTIDAD_SIEMBRA_OPERADORES": "${IDENTIDAD_SIEMBRA_OPERADORES:-}",
    "IDENTIDAD_SIEMBRA_ARCHIVO": "${IDENTIDAD_SIEMBRA_ARCHIVO:-}",
    "IDENTIDAD_PISO_RESPUESTA_MS": "${IDENTIDAD_PISO_RESPUESTA_MS:-800}",
    "IDENTIDAD_EDAD_MINIMA": "${IDENTIDAD_EDAD_MINIMA:-18}",
    "IDENTIDAD_TOPE_AVISOS_ALTA_AJENA": "${IDENTIDAD_TOPE_AVISOS_ALTA_AJENA:-3}",
    "IDENTIDAD_CORREOS_DE_ALARMAS": "${IDENTIDAD_CORREOS_DE_ALARMAS:-40}",
    "CUENTAS_LOGICAS_APTO_PRODUCCION": "${CUENTAS_LOGICAS_APTO_PRODUCCION:-false}",
    # H4.S1.M1: sin arbol 9; las tres cuentas logicas mapean al plan MINIMO real (supuesto a confirmar con Contabilidad, A5).
    "CUENTA_LOGICA_FONDO_DE_GARANTIA_BOB": "${CUENTA_LOGICA_FONDO_DE_GARANTIA_BOB:-2.1.03}",
    "CUENTA_LOGICA_POZO_GRUPO_BOB": "${CUENTA_LOGICA_POZO_GRUPO_BOB:-2.1.02}",
    "CUENTA_LOGICA_DESEMBOLSO_BOB": "${CUENTA_LOGICA_DESEMBOLSO_BOB:-1.1.01}",
    "CUENTA_LOGICA_FONDO_DE_GARANTIA_USD": "${CUENTA_LOGICA_FONDO_DE_GARANTIA_USD:-}",
    "CUENTA_LOGICA_POZO_GRUPO_USD": "${CUENTA_LOGICA_POZO_GRUPO_USD:-}",
    "CUENTA_LOGICA_DESEMBOLSO_USD": "${CUENTA_LOGICA_DESEMBOLSO_USD:-}",
    "CUENTA_LOGICA_SALDO_USUARIOS_BOB": "${CUENTA_LOGICA_SALDO_USUARIOS_BOB:-2.1.01}",
    "CUENTA_LOGICA_SALDO_GRUPOS_BOB": "${CUENTA_LOGICA_SALDO_GRUPOS_BOB:-2.1.02}",
    "CUENTA_LOGICA_FONDO_DEL_GRUPO_BOB": "${CUENTA_LOGICA_FONDO_DEL_GRUPO_BOB:-2.1.03}",
    "CUENTA_LOGICA_FONDO_DEL_GRUPO_USD": "${CUENTA_LOGICA_FONDO_DEL_GRUPO_USD:-}",
    "CUENTA_LOGICA_POZO_DEL_GRUPO_BOB": "${CUENTA_LOGICA_POZO_DEL_GRUPO_BOB:-2.1.02}",
    "CUENTA_LOGICA_POZO_DEL_GRUPO_USD": "${CUENTA_LOGICA_POZO_DEL_GRUPO_USD:-}",
    "CUENTA_LOGICA_CUENTA_POR_COBRAR_AL_MOROSO_BOB": "${CUENTA_LOGICA_CUENTA_POR_COBRAR_AL_MOROSO_BOB:-1.2.02}",
    "CUENTA_LOGICA_CUENTA_POR_COBRAR_AL_MOROSO_USD": "${CUENTA_LOGICA_CUENTA_POR_COBRAR_AL_MOROSO_USD:-}",
    "CUENTA_LOGICA_CAJA_CUSTODIA_POR_LIQUIDAR_BOB": "${CUENTA_LOGICA_CAJA_CUSTODIA_POR_LIQUIDAR_BOB:-1.1.02}",
    "CUENTA_LOGICA_CUSTODIA_DE_PAGOS_BOB": "${CUENTA_LOGICA_CUSTODIA_DE_PAGOS_BOB:-1.1.01}",
    "CUENTA_LOGICA_CUSTODIA_DE_PAGOS_USD": "${CUENTA_LOGICA_CUSTODIA_DE_PAGOS_USD:-}",
    "CUENTA_LOGICA_PAGOS_POR_APLICAR_BOB": "${CUENTA_LOGICA_PAGOS_POR_APLICAR_BOB:-2.1.04}",
    "CUENTA_LOGICA_PAGOS_POR_APLICAR_USD": "${CUENTA_LOGICA_PAGOS_POR_APLICAR_USD:-}",
    "CUENTA_LOGICA_CAJA_CUSTODIA_POR_LIQUIDAR_USD": "${CUENTA_LOGICA_CAJA_CUSTODIA_POR_LIQUIDAR_USD:-}",
    "CUENTA_LOGICA_SALDO_USUARIOS_USD": "${CUENTA_LOGICA_SALDO_USUARIOS_USD:-}",
    "CUENTA_LOGICA_SALDO_GRUPOS_USD": "${CUENTA_LOGICA_SALDO_GRUPOS_USD:-}",
    "CUENTA_LOGICA_COMISIONES_POR_COBRAR_BOB": "${CUENTA_LOGICA_COMISIONES_POR_COBRAR_BOB:-1.2.01}",
    "CUENTA_LOGICA_COMISIONES_POR_COBRAR_USD": "${CUENTA_LOGICA_COMISIONES_POR_COBRAR_USD:-}",
    "CUENTA_LOGICA_INGRESO_COMISIONES_BOB": "${CUENTA_LOGICA_INGRESO_COMISIONES_BOB:-4.1.01}",
    "CUENTA_LOGICA_INGRESO_COMISIONES_USD": "${CUENTA_LOGICA_INGRESO_COMISIONES_USD:-}",
    "CUENTA_LOGICA_IMPUESTO_POR_PAGAR_BOB": "${CUENTA_LOGICA_IMPUESTO_POR_PAGAR_BOB:-2.2.01}",
    "CUENTA_LOGICA_IMPUESTO_POR_PAGAR_USD": "${CUENTA_LOGICA_IMPUESTO_POR_PAGAR_USD:-}",
    # erp.hecho_contable: BANCO_PROPIO vacio deja en espera los pagos y los cobros, hasta que Contabilidad confirme cuenta y banco.
    "CUENTA_LOGICA_GASTO_DE_COMPRAS_BOB": "${CUENTA_LOGICA_GASTO_DE_COMPRAS_BOB:-5.3.02}",
    "CUENTA_LOGICA_GASTO_DE_COMPRAS_USD": "${CUENTA_LOGICA_GASTO_DE_COMPRAS_USD:-}",
    "CUENTA_LOGICA_PROVEEDORES_POR_PAGAR_BOB": "${CUENTA_LOGICA_PROVEEDORES_POR_PAGAR_BOB:-2.3.01}",
    "CUENTA_LOGICA_PROVEEDORES_POR_PAGAR_USD": "${CUENTA_LOGICA_PROVEEDORES_POR_PAGAR_USD:-}",
    "CUENTA_LOGICA_BANCO_PROPIO_BOB": "${CUENTA_LOGICA_BANCO_PROPIO_BOB:-}",
    "CUENTA_LOGICA_BANCO_PROPIO_USD": "${CUENTA_LOGICA_BANCO_PROPIO_USD:-}",
    "CUENTA_LOGICA_POR_COBRAR_FACTURA_PUBLICIDAD_BOB": "${CUENTA_LOGICA_POR_COBRAR_FACTURA_PUBLICIDAD_BOB:-1.2.03}",
    "CUENTA_LOGICA_POR_COBRAR_FACTURA_PUBLICIDAD_USD": "${CUENTA_LOGICA_POR_COBRAR_FACTURA_PUBLICIDAD_USD:-}",
    "CUENTA_LOGICA_INGRESO_FACTURA_PUBLICIDAD_BOB": "${CUENTA_LOGICA_INGRESO_FACTURA_PUBLICIDAD_BOB:-4.2.01}",
    "CUENTA_LOGICA_INGRESO_FACTURA_PUBLICIDAD_USD": "${CUENTA_LOGICA_INGRESO_FACTURA_PUBLICIDAD_USD:-}",
    "CUENTA_LOGICA_POR_COBRAR_VENTA_SERVICIO_BOB": "${CUENTA_LOGICA_POR_COBRAR_VENTA_SERVICIO_BOB:-}",
    "CUENTA_LOGICA_POR_COBRAR_VENTA_SERVICIO_USD": "${CUENTA_LOGICA_POR_COBRAR_VENTA_SERVICIO_USD:-}",
    "CUENTA_LOGICA_INGRESO_VENTA_SERVICIO_BOB": "${CUENTA_LOGICA_INGRESO_VENTA_SERVICIO_BOB:-}",
    "CUENTA_LOGICA_INGRESO_VENTA_SERVICIO_USD": "${CUENTA_LOGICA_INGRESO_VENTA_SERVICIO_USD:-}",
    "CUENTA_LOGICA_POR_COBRAR_OTRO_BOB": "${CUENTA_LOGICA_POR_COBRAR_OTRO_BOB:-}",
    "CUENTA_LOGICA_POR_COBRAR_OTRO_USD": "${CUENTA_LOGICA_POR_COBRAR_OTRO_USD:-}",
    "CUENTA_LOGICA_INGRESO_OTRO_BOB": "${CUENTA_LOGICA_INGRESO_OTRO_BOB:-}",
    "CUENTA_LOGICA_INGRESO_OTRO_USD": "${CUENTA_LOGICA_INGRESO_OTRO_USD:-}",
    "CUENTA_LOGICA_RESTITUCION_COBRADA_BOB": "${CUENTA_LOGICA_RESTITUCION_COBRADA_BOB:-}",
    "CUENTA_LOGICA_RESTITUCION_COBRADA_USD": "${CUENTA_LOGICA_RESTITUCION_COBRADA_USD:-}",
    "CUENTA_LOGICA_RESTITUCION_POR_DEVOLVER_BOB": "${CUENTA_LOGICA_RESTITUCION_POR_DEVOLVER_BOB:-}",
    "CUENTA_LOGICA_RESTITUCION_POR_DEVOLVER_USD": "${CUENTA_LOGICA_RESTITUCION_POR_DEVOLVER_USD:-}",
    "CUENTA_LOGICA_RESTITUCION_PERDIDA_BOB": "${CUENTA_LOGICA_RESTITUCION_PERDIDA_BOB:-}",
    "CUENTA_LOGICA_RESTITUCION_PERDIDA_USD": "${CUENTA_LOGICA_RESTITUCION_PERDIDA_USD:-}",
    "CUENTA_LOGICA_DEDUCCION_AJUSTE_ACORDADO_BOB": "${CUENTA_LOGICA_DEDUCCION_AJUSTE_ACORDADO_BOB:-}",
    "CUENTA_LOGICA_DEDUCCION_AJUSTE_ACORDADO_USD": "${CUENTA_LOGICA_DEDUCCION_AJUSTE_ACORDADO_USD:-}",
    "CUENTA_LOGICA_DEDUCCION_APORTE_PROPIO_DEL_PERIODO_BOB": "${CUENTA_LOGICA_DEDUCCION_APORTE_PROPIO_DEL_PERIODO_BOB:-}",
    "CUENTA_LOGICA_DEDUCCION_APORTE_PROPIO_DEL_PERIODO_USD": "${CUENTA_LOGICA_DEDUCCION_APORTE_PROPIO_DEL_PERIODO_USD:-}",
    "CUENTA_LOGICA_DEDUCCION_COMISION_PLATAFORMA_BOB": "${CUENTA_LOGICA_DEDUCCION_COMISION_PLATAFORMA_BOB:-}",
    "CUENTA_LOGICA_DEDUCCION_COMISION_PLATAFORMA_USD": "${CUENTA_LOGICA_DEDUCCION_COMISION_PLATAFORMA_USD:-}",
    "CUENTA_LOGICA_DEDUCCION_COSTO_TRANSFERENCIA_BOB": "${CUENTA_LOGICA_DEDUCCION_COSTO_TRANSFERENCIA_BOB:-}",
    "CUENTA_LOGICA_DEDUCCION_COSTO_TRANSFERENCIA_USD": "${CUENTA_LOGICA_DEDUCCION_COSTO_TRANSFERENCIA_USD:-}",
    "CUENTA_LOGICA_DEDUCCION_DEUDA_VENCIDA_PROPIA_BOB": "${CUENTA_LOGICA_DEDUCCION_DEUDA_VENCIDA_PROPIA_BOB:-}",
    "CUENTA_LOGICA_DEDUCCION_DEUDA_VENCIDA_PROPIA_USD": "${CUENTA_LOGICA_DEDUCCION_DEUDA_VENCIDA_PROPIA_USD:-}",
    "CUENTA_LOGICA_DEDUCCION_RECARGO_MORA_PROPIO_BOB": "${CUENTA_LOGICA_DEDUCCION_RECARGO_MORA_PROPIO_BOB:-}",
    "CUENTA_LOGICA_DEDUCCION_RECARGO_MORA_PROPIO_USD": "${CUENTA_LOGICA_DEDUCCION_RECARGO_MORA_PROPIO_USD:-}",
    "CUENTA_LOGICA_DEDUCCION_REPOSICION_FONDO_GARANTIA_BOB": "${CUENTA_LOGICA_DEDUCCION_REPOSICION_FONDO_GARANTIA_BOB:-}",
    "CUENTA_LOGICA_DEDUCCION_REPOSICION_FONDO_GARANTIA_USD": "${CUENTA_LOGICA_DEDUCCION_REPOSICION_FONDO_GARANTIA_USD:-}",
    "CUENTA_LOGICA_DEDUCCION_RETENCION_IMPUESTO_BOB": "${CUENTA_LOGICA_DEDUCCION_RETENCION_IMPUESTO_BOB:-}",
    "CUENTA_LOGICA_DEDUCCION_RETENCION_IMPUESTO_USD": "${CUENTA_LOGICA_DEDUCCION_RETENCION_IMPUESTO_USD:-}",
    # grupos · interruptores de decision pendiente (negocio y cumplimiento). Opcionales (`:-`): un entorno que no los
    # carga NO deja de arrancar. TEST conserva su comportamiento (false); PRODUCCION debe fijar
    # ADMISION_HUMANA_OBLIGATORIA=true en Coolify (el valor por omision de la aplicacion, sin variable, es true).
    "ADMISION_HUMANA_OBLIGATORIA": "${ADMISION_HUMANA_OBLIGATORIA:-false}",
    "SUSTITUCION_AUTOMATICA_ADMIN": "${SUSTITUCION_AUTOMATICA_ADMIN:-false}",
    "SUSTITUCION_CONSUMO_HABILITADO": "${SUSTITUCION_CONSUMO_HABILITADO:-false}",
    # grupos · tope de participaciones vivas por persona; opcional, el mismo 4 que trae la aplicacion.
    "MAXIMO_DE_PARTICIPACIONES": "${MAXIMO_DE_PARTICIPACIONES:-4}",
    "INGRESO_SOLO_POR_INVITACION": "${INGRESO_SOLO_POR_INVITACION:-true}",
    "KYC_VERIFICADOR_PROVEEDOR": "${KYC_VERIFICADOR_PROVEEDOR:-ninguno}",
    # Carril I · consumidores del circuito del dinero, ENCENDIDOS por omision (ver DE_DESARROLLO). Opcionales (`:-`).
    "CONSUMO_DE_APORTES_HABILITADO": "${CONSUMO_DE_APORTES_HABILITADO:-true}",
    "CONGELAMIENTO_CONSUMO_HABILITADO": "${CONGELAMIENTO_CONSUMO_HABILITADO:-true}",
    "TIPO_CAMBIO_FUENTE": "${TIPO_CAMBIO_FUENTE:-BCB}",
    "TIPO_CAMBIO_ANTIGUEDAD_MAXIMA_DIAS": "${TIPO_CAMBIO_ANTIGUEDAD_MAXIMA_DIAS:-5}",
    "TIPO_CAMBIO_MANUAL_DESVIO_MAXIMO": "${TIPO_CAMBIO_MANUAL_DESVIO_MAXIMO:-10}",
    "TIPO_CAMBIO_BCB_URL": "${TIPO_CAMBIO_BCB_URL:-https://www.bcb.gob.bo/}",
    "TIPO_CAMBIO_BCB_CRON": "${TIPO_CAMBIO_BCB_CRON:-0 0 8,12 * * *}",
    "APERTURA_CONSUMO_HABILITADO": "${APERTURA_CONSUMO_HABILITADO:-true}",
    "TURNOS_ENTREGADOS_CONSUMO_HABILITADO": "${TURNOS_ENTREGADOS_CONSUMO_HABILITADO:-true}",
    "CONSUMO_DE_APORTES_HABILITADO": "${CONSUMO_DE_APORTES_HABILITADO:-true}",
    "COMPENSACION_CONSUMO_HABILITADO": "${COMPENSACION_CONSUMO_HABILITADO:-true}",
    "APORTES_PASARELA_MODO": "${APORTES_PASARELA_MODO:-simulada}",
    # D30 · beta cerrada: dinero real APAGADO por omision. Encenderlo exige cerrar H15 (despliegue/PRODUCCION-BETA.md §C).
    "DINERO_REAL_HABILITADO": "${DINERO_REAL_HABILITADO:-false}",
    # D31 (Pablo, 2026-12-09) · tamano del piloto: 10 grupos vivos y 100 personas. El TEST que necesite mas lo sube con
    # la variable de entorno; 0 = pausa de altas.
    # grupos · recorre al arrancar las lecturas de crear un grupo: sin esto la primera alta tras un despliegue da 504.
    "GRUPOS_PRECALENTAMIENTO_HABILITADO": "${GRUPOS_PRECALENTAMIENTO_HABILITADO:-true}",
    "PILOTO_MAX_GRUPOS": "${PILOTO_MAX_GRUPOS:-10}",
    "PILOTO_MAX_PERSONAS": "${PILOTO_MAX_PERSONAS:-100}",
    "APORTES_PASARELA_PROVEEDOR": "${APORTES_PASARELA_PROVEEDOR:-QR_INTEROP}",
    "GRUPO_INICIADO_CONSUMO_HABILITADO": "${GRUPO_INICIADO_CONSUMO_HABILITADO:-true}",
    "PARTICIPANTE_RETIRADO_CONSUMO_HABILITADO": "${PARTICIPANTE_RETIRADO_CONSUMO_HABILITADO:-true}",
    "SELLO_POR_PERIODO_CONSUMO_HABILITADO": "${SELLO_POR_PERIODO_CONSUMO_HABILITADO:-true}",
    "COMISION_DEVENGO_CONSUMO_HABILITADO": "${COMISION_DEVENGO_CONSUMO_HABILITADO:-true}",
    "GRUPO_PERFECTO_CONSUMO_HABILITADO": "${GRUPO_PERFECTO_CONSUMO_HABILITADO:-true}",
    "APERTURA_USUARIOS_HABILITADO": "${APERTURA_USUARIOS_HABILITADO:-true}",
    "APERTURA_GRUPOS_HABILITADO": "${APERTURA_GRUPOS_HABILITADO:-true}",
    "APERTURA_ESTADO_INICIAL_USUARIO": "${APERTURA_ESTADO_INICIAL_USUARIO:-ACTIVA}",
    # notificaciones · push por FCM HTTP v1 (ConfiguracionDePush, PR #642). Interruptor y proveedor con default seguro
    # (`false`/`simulado`: nada sale a la red). Las tres credenciales de FCM (proyecto, client_email, private_key de la cuenta
    # de servicio) NO tienen valor por omision (`:-` vacio, como las cuentas de servicio de arriba: con `${X}` a secas Coolify
    # las pediria siempre) y se cargan en Coolify, NUNCA en el repo; ConfiguracionDePush solo las exige con el push
    # habilitado y proveedor fcm.
    "APORTAYA_NOTIFICACIONES_PUSH_HABILITADO": "${APORTAYA_NOTIFICACIONES_PUSH_HABILITADO:-false}",
    "APORTAYA_NOTIFICACIONES_PUSH_PROVEEDOR": "${APORTAYA_NOTIFICACIONES_PUSH_PROVEEDOR:-simulado}",
    "APORTAYA_NOTIFICACIONES_PUSH_FCM_PROYECTO": "${APORTAYA_NOTIFICACIONES_PUSH_FCM_PROYECTO:-}",
    "APORTAYA_NOTIFICACIONES_PUSH_FCM_CUENTA": "${APORTAYA_NOTIFICACIONES_PUSH_FCM_CUENTA:-}",
    "APORTAYA_NOTIFICACIONES_PUSH_FCM_CLAVEPRIVADA": "${APORTAYA_NOTIFICACIONES_PUSH_FCM_CLAVEPRIVADA:-}",
}


def url_de_servicio(variable: str, servicios: list[str]) -> str | None:
    """`URL_GRUPOS` -> `http://grupos:8080`, si `grupos` existe.

    No se escribe una tabla de catorce entradas: **se deriva del nombre del servicio**,
    que es la unica fuente. Una tabla a mano se olvida el dia que alguien agrega un
    adaptador nuevo, y el fallo aparece recien al levantar el stack entero.

    Se comprueba que el servicio exista de verdad: `URL_LOQUESEA` no se convierte en
    `http://loquesea:8080` en silencio, se declara como variable sin valor.
    """
    if not variable.startswith("URL_"):
        return None
    destino = variable.removeprefix("URL_").lower().replace("_", "-")
    return f"http://{destino}:8080" if destino in servicios else None


CABECERA = """# Perfil `todo`: los catorce servicios, GENERADO por scripts/generar_compose.py.
#
#   docker compose -f despliegue/compose/base.yml -f despliegue/compose/servicios.yml \\
#     --profile todo up -d --wait
#
# NO se edita a mano. Un bloque distinto de los otros trece es una divergencia que
# aparece recien cuando alguien levanta el stack entero (ADR-025).
#
# Ninguno publica puerto: la unica entrada publica es NGINX. Y ninguno arranca antes
# de que la base este lista — el orden del despliegue no es negociable.
name: aportaya

# La red la declara base.yml, que es el archivo que siempre se combina con este.
# Repetirla aca con `external: true` haria que un `up` de este solo no la creara.
networks:
  interna:
    name: aportaya-interna

services:
"""

BLOQUE = """  {nombre}:
    build:
      context: ../..
      dockerfile: despliegue/Dockerfile
      args:
        SERVICIO: {nombre}
    image: aportaya/{nombre}:local
    container_name: aportaya-{nombre}
    profiles: [todo]
    networks: [interna]
    # H2.S4.M3: sin escritura salvo /tmp. La JVM escribe ahi (java.io.tmpdir) y
    # Spring Boot no necesita mas para arrancar; un runtime que no puede escribir
    # su propio filesystem no puede dejar un webshell aunque lo comprometan.
    read_only: true
    tmpfs:
      - /tmp
    environment:
{ambiente}
    healthcheck:
      test: ["CMD-SHELL", "wget -q -O /dev/null http://127.0.0.1:8080/actuator/health/readiness || exit 1"]
      interval: 10s
      timeout: 3s
      retries: 18
      start_period: 60s
"""


CABECERA_DESPLEGADO = """# El stack desplegado — GENERADO por `python3 scripts/generar_compose.py --coolify`.
#
# Es el mismo barrido de servicios/ que el perfil `todo`, con estas diferencias, y
# cada una tiene un motivo medido en el primer despliegue de TEST:
#
#   1 · los valores no son literales de desarrollo, son variables del entorno;
#   2 · NO construye: arranca imagenes `aportaya/*:test` ya construidas en el host
#       por /opt/aportaya/bin/construir-todo.sh, UNA POR UNA. Construir desde Coolify
#       lanzo las quince a la vez —Coolify reescribe los Dockerfile para inyectar sus
#       ARG, asi que no reusa la cache—, y con `org.gradle.jvmargs=-Xmx3g` eso fueron
#       16 JVM, carga 49 y la maquina entera (Atlas incluido) camino al OOM.
#       `pull_policy: never` porque Coolify intenta bajar del registro hasta las
#       imagenes locales;
#   3 · postgres, pgbouncer, minio, redis y kafka NO estan aca: viven fuera de Coolify, en
#       /opt/aportaya/, porque Coolify recrea la aplicacion entera en cada despliegue.
#
# La red `aportaya-interna` es externa y ya existe: ahi `postgres`, `pgbouncer`,
# `minio`, `redis`, `kafka` y `gateway` resuelven igual que en la maquina de desarrollo.
name: aportaya

networks:
  interna:
    external: true
    name: aportaya-interna
  # Solo Prometheus y Grafana (despliegue/coolify/grafana.yml): asi Grafana, que se publica, no entra en `interna`.
  metricas:
    name: aportaya-metricas
  # ADR-100: solo `identidad` y la pasarela de WhatsApp (despliegue/coolify/whatsapp.yml). La crea este compose.
  whatsapp:
    name: aportaya-whatsapp

volumes:
  # L4: la serie temporal de Prometheus sobrevive a cada redespliegue de Coolify.
  datos_prometheus:
    name: aportaya-datos-prometheus
  # E6: usuarios y preferencias de Grafana (los tableros NO: salen del repositorio) y que alarmas ya se avisaron.
  datos_grafana:
    name: aportaya-datos-grafana
  datos_alarmas:
    name: aportaya-datos-alarmas
  # Los archivos de Grafana: los copia `grafana-archivos` desde la imagen en cada despliegue.
  grafana_fuentes:
    name: aportaya-grafana-fuentes
  grafana_proveedores:
    name: aportaya-grafana-proveedores
  grafana_tableros:
    name: aportaya-grafana-tableros

services:
  # El esquema viaja con el despliegue. Termina antes de que arranque un solo
  # servicio, y si falla no arranca ninguno.
  esquema:
    image: aportaya/esquema:test
    pull_policy: never
    restart: "no"
    deploy:
      resources:
        limits:
          cpus: "0.25"
          memory: 256m
    cpus: "0.25"
    mem_limit: 256m
    environment:
      PGHOST: postgres
      PGPORT: "5432"
      PGDATABASE: pasanaku
      PGUSER: ${BD_USUARIO_ADMIN}
      PGPASSWORD: ${BD_CLAVE_ADMIN}
      # Credencial de los roles svc_* que todavia no la tienen (ver despliegue/aplicar-esquema.sh):
      # los servicios se conectan con ${BD_CLAVE}, asi que es la misma clave. Un servicio nuevo
      # trae su rol NOLOGIN y no arranca sin esto.
      ROLES_CLAVE: ${BD_CLAVE}
      # E6: clave de rol_alarmas (solo lectura). Vacia: el rol no puede entrar y las alarmas quedan apagadas.
      ALARMAS_BD_CLAVE: ${ALARMAS_BD_CLAVE:-}
    networks: [interna]

  # El gateway: la unica entrada a la API (ADR-025). ADR-060: Kong Gateway OSS 3.9.1 DB-less,
  # imagen construida en el host con
  #   docker build -f despliegue/kong/Dockerfile --build-arg CONFIG=kong.test.yml -t aportaya/kong:test despliegue/kong
  # Mismo nombre (`gateway`) y puerto (8080): Traefik y los fronts no cambian. La clave publica de
  # identidad la toma del JWKS al arrancar y la re-sincroniza; sin APORTAYA_CORS_ORIGENES no arranca.
  gateway:
    image: aportaya/kong:test
    pull_policy: never
    restart: unless-stopped
    init: true
    stop_signal: SIGQUIT
    read_only: true
    tmpfs:
      - /tmp
    deploy:
      replicas: 1
      resources:
        limits:
          cpus: "0.5"
          memory: 512m
    cpus: "0.5"
    mem_limit: 512m
    environment:
      APORTAYA_ENTORNO: ${PERFIL_SPRING}
      APORTAYA_CORS_ORIGENES: ${APORTAYA_CORS_ORIGENES}
      JWKS_URI: http://identidad:8080/.well-known/jwks.json
      KONG_JWKS_ESPERA: "60"
      KONG_JWKS_INTERVALO: "30"
      KONG_PREFIX: /tmp/kong
      KONG_PROXY_LISTEN: 0.0.0.0:8080
      KONG_ADMIN_LISTEN: 127.0.0.1:8001
      KONG_STATUS_LISTEN: 0.0.0.0:8100
      KONG_HEADERS: "off"
      KONG_TRUSTED_IPS: 10.0.0.0/8,172.16.0.0/12,192.168.0.0/16
      KONG_REAL_IP_HEADER: X-Forwarded-For
      KONG_REAL_IP_RECURSIVE: "on"
      KONG_NGINX_HTTP_CLIENT_MAX_BODY_SIZE: 12m
      KONG_UPSTREAM_KEEPALIVE_IDLE_TIMEOUT: "15"
      KONG_DNS_RESOLVER: 127.0.0.11
      KONG_DNS_VALID_TTL: "5"
      KONG_DNS_NOT_FOUND_TTL: "5"
      KONG_TRACING_INSTRUMENTATIONS: request
      KONG_TRACING_SAMPLING_RATE: "0.1"
      KONG_NGINX_HTTP_LOG_FORMAT: >-
        aportaya '$$time_iso8601 $$request_method $$uri $$status rid=$$http_x_request_id
        arriba=$$upstream_addr t=$$request_time'
      KONG_PROXY_ACCESS_LOG: /dev/stdout aportaya
      KONG_PROXY_ERROR_LOG: /dev/stderr
    # H3.S4.M7: el healthcheck prueba el PROXY de :8080 (GET /api/v1/version, respuesta del propio Kong), no
    # solo el master: con `kong health` el gateway seguia healthy con los workers muertos y Traefik en 502.
    healthcheck:
      test: ["CMD", "/opt/aportaya/salud.sh"]
      interval: 10s
      timeout: 3s
      retries: 12
      start_period: 30s
    # NO en `coolify`, la red que comparten todas las aplicaciones del servidor: ahi otra aplicacion tambien se llama `erp`, y el
    # gateway le hablaba a ella (2026-12-30). Traefik llega por la red propia de la aplicacion, que Coolify agrega sola.
    networks: [interna]

  # L4 (2026-12-12) · metricas: los servicios empujan por OTLP al Collector y Prometheus lee del Collector por la red
  # interna (ningun servicio abre /actuator/prometheus). Auditoria consulta a Prometheus en PROMETHEUS_URL. Ningun puerto
  # publicado. Las configuraciones se montan desde el clon: Coolify ejecuta el compose con `--project-directory` en la
  # raiz, por eso las rutas empiezan en `./despliegue/`. Mismas imagenes que despliegue/compose/base.yml.
  otel-collector:
    image: otel/opentelemetry-collector-contrib:0.115.1
    restart: unless-stopped
    command: ["--config=/etc/otelcol/config.yml"]
    read_only: true
    # E6: medido en 216 MiB de 256 con cinco servicios. Con esto Go libera antes de llegar al tope del contenedor.
    environment:
      GOMEMLIMIT: 160MiB
    volumes:
      - ./despliegue/observabilidad/otel-collector.coolify.yml:/etc/otelcol/config.yml:ro
    deploy:
      replicas: 1
      resources:
        limits:
          cpus: "0.25"
          memory: 256m
    cpus: "0.25"
    mem_limit: 256m
    networks: [interna]

  prometheus:
    image: prom/prometheus:v3.1.0
    restart: unless-stopped
    command:
      - --config.file=/etc/prometheus/prometheus.yml
      - --storage.tsdb.path=/prometheus
      - --storage.tsdb.retention.time=15d
      # E6: tope de disco ademas del de dias; manda el que se cumpla primero.
      - --storage.tsdb.retention.size=2GB
    volumes:
      - ./despliegue/observabilidad/prometheus.yml:/etc/prometheus/prometheus.yml:ro
      - datos_prometheus:/prometheus
    deploy:
      replicas: 1
      resources:
        limits:
          cpus: "0.25"
          memory: 512m
    cpus: "0.25"
    mem_limit: 512m
    healthcheck:
      test: ["CMD-SHELL", "wget -q -O /dev/null http://127.0.0.1:9090/-/ready || exit 1"]
      interval: 10s
      timeout: 5s
      retries: 12
    networks: [interna, metricas]

  # E6 (2026-12-25) · Grafana: los tableros de despliegue/observabilidad/grafana, de solo lectura, sobre el Prometheus de
  # arriba. Entra solo quien tiene usuario: sin acceso anonimo y sin registro. El puerto se publica UNICAMENTE en la propia
  # maquina (tunel SSH); publicarlo con dominio es una decision pendiente (despliegue/TEST.md). Sin una clave de al menos 16
  # caracteres no arranca: con la variable vacia Grafana usaria admin/admin.
  # Coolify no copia carpetas del repositorio (un montaje relativo llega vacio): los archivos viajan en la imagen del
  # esquema, que ya se construye en el servidor, y este trabajo los deja en los volumenes de Grafana y termina.
  grafana-archivos:
    image: aportaya/esquema:test
    pull_policy: never
    restart: "no"
    entrypoint:
      - /bin/sh
      - -ec
      - |
        for d in fuentes proveedores tableros; do
          rm -f /destino/$$d/*
          cp /grafana/$$d/* /destino/$$d/
        done
    read_only: true
    network_mode: none
    volumes:
      - grafana_fuentes:/destino/fuentes
      - grafana_proveedores:/destino/proveedores
      - grafana_tableros:/destino/tableros
    cap_drop: [ALL]
    security_opt: ["no-new-privileges:true"]
    deploy:
      replicas: 1
      resources:
        limits:
          cpus: "0.1"
          memory: 64m
    cpus: "0.1"
    mem_limit: 64m

  grafana:
    image: grafana/grafana:13.3.1
    restart: unless-stopped
    depends_on:
      grafana-archivos:
        condition: service_completed_successfully
    entrypoint:
      - /bin/sh
      - -c
      - |
        if [ "$${#GF_SECURITY_ADMIN_PASSWORD}" -lt 16 ]; then
          echo "GRAFANA_ADMIN_PASSWORD falta o tiene menos de 16 caracteres: Grafana no arranca" >&2; sleep 30; exit 1
        fi
        exec /run.sh
    ports:
      - "127.0.0.1:${GRAFANA_PUERTO_LOCAL:-3310}:3000"
    environment:
      GF_SECURITY_ADMIN_PASSWORD: ${GRAFANA_ADMIN_PASSWORD}
      GF_SERVER_ROOT_URL: ${TABLEROS_URL:-http://localhost:3310}
      # `true` cuando se publique por https; por el tunel (http en la propia maquina) impediria entrar.
      GF_SECURITY_COOKIE_SECURE: ${GRAFANA_COOKIE_SEGURA:-false}
      GF_SECURITY_COOKIE_SAMESITE: strict
      GF_AUTH_ANONYMOUS_ENABLED: "false"
      GF_USERS_ALLOW_SIGN_UP: "false"
      GF_USERS_DEFAULT_LANGUAGE: es-ES
      GF_PUBLIC_DASHBOARDS_ENABLED: "false"
      GF_SNAPSHOTS_EXTERNAL_ENABLED: "false"
      GF_SECURITY_DISABLE_GRAVATAR: "true"
      GF_ANALYTICS_REPORTING_ENABLED: "false"
      GF_ANALYTICS_CHECK_FOR_UPDATES: "false"
      GF_ANALYTICS_CHECK_FOR_PLUGIN_UPDATES: "false"
      GF_PLUGINS_PREINSTALL_DISABLED: "true"
      # Grafana levanta un proceso por cada fuente de datos de fabrica (~25 MB cada uno) aunque no se use. Aca solo hay Prometheus.
      GF_PLUGINS_DISABLE_PLUGINS: >-
        cloudwatch,elasticsearch,grafana-postgresql-datasource,grafana-pyroscope-datasource,influxdb,jaeger,loki,mssql,mysql,opentsdb,stackdriver,tempo,zipkin
      # Las alarmas son del servicio `alarmas` (despliegue/alertas): un solo lugar donde se definen.
      GF_UNIFIED_ALERTING_ENABLED: "false"
      GF_DASHBOARDS_DEFAULT_HOME_DASHBOARD_PATH: /etc/grafana/tableros/servicios.json
      GF_LOG_LEVEL: warn
      GOMEMLIMIT: 320MiB
    volumes:
      - grafana_fuentes:/etc/grafana/provisioning/datasources:ro
      - grafana_proveedores:/etc/grafana/provisioning/dashboards:ro
      - grafana_tableros:/etc/grafana/tableros:ro
      - datos_grafana:/var/lib/grafana
    cap_drop: [ALL]
    security_opt: ["no-new-privileges:true"]
    deploy:
      replicas: 1
      resources:
        limits:
          cpus: "0.5"
          memory: 512m
    cpus: "0.5"
    mem_limit: 512m
    healthcheck:
      test: ["CMD-SHELL", "wget -q -O /dev/null http://127.0.0.1:3000/api/health || exit 1"]
      interval: 15s
      timeout: 5s
      retries: 12
      start_period: 40s
    networks: [interna]

  # E6 · el evaluador de alarmas (despliegue/alertas): cada minuto revisa las reglas y deja un aviso en la campana del
  # backoffice. Reusa la imagen del esquema (trae psql y python3). Entra a la base como rol_alarmas, que solo lee las columnas
  # que usan las reglas. Sin sus variables no tumba el despliegue: queda NO SANO y el log dice cual falta.
  alarmas:
    image: aportaya/esquema:test
    pull_policy: never
    restart: unless-stopped
    # Entra a la base: sin esperar al esquema, evaluaba reglas mientras se aplicaba y se trababan (deadlock, TEST 2026-12-30).
    depends_on:
      esquema:
        condition: service_completed_successfully
    entrypoint: ["python3", "-B", "/alertas/evaluar_alarmas.py", "--psql", "psql", "--continuo", "60", "--estado", "/estado"]
    read_only: true
    tmpfs:
      - /tmp
    volumes:
      - datos_alarmas:/estado
    environment:
      PGHOST: postgres
      PGPORT: "5432"
      PGDATABASE: pasanaku
      PGUSER: rol_alarmas
      PGPASSWORD: ${ALARMAS_BD_CLAVE:-}
      PGCONNECT_TIMEOUT: "10"
      PROMETHEUS_URL: http://prometheus:9090
      IDENTIDAD_URL: http://identidad:8080
      NOTIFICACIONES_URL: http://notificaciones:8080
      ALARMAS_SERVICIO_TELEFONO: ${ALARMAS_SERVICIO_TELEFONO:-}
      ALARMAS_SERVICIO_CLAVE: ${ALARMAS_SERVICIO_CLAVE:-}
      ALARMAS_SERVICIO_TOTP_SEMILLA: ${ALARMAS_SERVICIO_TOTP_SEMILLA:-}
      # Correo de las CRITICA a los superusuarios. Apagado hasta que identidad tenga la operacion (E13).
      ALARMAS_CORREO_HABILITADO: ${ALARMAS_CORREO_HABILITADO:-false}
    cap_drop: [ALL]
    security_opt: ["no-new-privileges:true"]
    deploy:
      replicas: 1
      resources:
        limits:
          cpus: "0.1"
          memory: 96m
    cpus: "0.1"
    mem_limit: 96m
    healthcheck:
      # Sano = la ultima vuelta evaluo todo y entrego todo, hace menos de cinco minutos.
      test: ["CMD-SHELL", "find /estado/latido -mmin -5 2>/dev/null | grep -q ."]
      interval: 60s
      timeout: 5s
      retries: 3
      start_period: 180s
    networks: [interna]

"""

# Un compose por front, ADEMAS del principal. La duplicacion es aparente: los tres
# bloques se recortan del MISMO texto que genera el compose del backend, asi que no
# pueden divergir — si alguien cambia el front en un lado, cambia en los dos.
#
# Existen porque en Coolify una aplicacion de tipo compose es UN recurso en la lista: con
# los tres fronts dentro del compose del backend, el panel muestra «aportaya-api» y nada
# mas. Separados, cada uno es su recurso, con su dominio y su boton de desplegar.
#
# Ya NO estan en el compose del backend: cada front es su propia aplicacion en Coolify y se
# despliega solo. El orden en que se hizo el cambio importa y costo caro aprenderlo — la
# primera vez se sacaron del principal ANTES de crear los recursos, el autodespliegue los
# borro como huerfanos y los tres enlaces se cayeron. Primero los destinos, despues mover.
SALIDA_FRONTS = RAIZ / "despliegue/coolify"

TEXTO_DE_LOS_FRONTS = """
  # El portal de operacion. Su nginx inyecta el meta del gateway y reenvia /api/ al
  # gateway por el MISMO origen: la CSP dice `connect-src 'self'`.
  backoffice:
    image: aportaya/backoffice:test
    pull_policy: never
    restart: unless-stopped
    deploy:
      replicas: 1
      resources:
        limits:
          cpus: "0.25"
          memory: 256m
    cpus: "0.25"
    mem_limit: 256m
    healthcheck:
      test: ["CMD-SHELL", "wget -q -O /dev/null http://127.0.0.1:8080/ || exit 1"]
      interval: 15s
      timeout: 3s
      retries: 5
    networks: [interna, publica]

  # El portal del socio comercial (CU-145 a CU-168). Su nginx reenvia /api/ por el MISMO
  # origen y sostiene el WebSocket del chat (ADR-071).
  portal-socios:
    image: aportaya/portal-socios:test
    pull_policy: never
    restart: unless-stopped
    deploy:
      replicas: 1
      resources:
        limits:
          cpus: "0.25"
          memory: 256m
    cpus: "0.25"
    mem_limit: 256m
    healthcheck:
      test: ["CMD-SHELL", "wget -q -O /dev/null http://127.0.0.1:8080/ || exit 1"]
      interval: 15s
      timeout: 3s
      retries: 5
    networks: [interna, publica]

  # El sitio publico, con render en servidor.
  web:
    image: aportaya/web:test
    pull_policy: never
    restart: unless-stopped
    deploy:
      replicas: 1
      resources:
        limits:
          cpus: "0.5"
          memory: 512m
    cpus: "0.5"
    mem_limit: 512m
    environment:
      # La MISMA dirección relativa que usa el navegador, a propósito: el servidor la
      # resuelve contra sí mismo y sale por su propio reenvío de /api (abajo). Con una
      # URL distinta en cada lado, la caché que el servidor transfiere —indexada por
      # URL— no la encuentra el navegador al hidratar, vuelve a pedir los datos y el DOM
      # deja de coincidir: las páginas de verificación pública se quedaban en blanco.
      APORTAYA_GATEWAY: /api/v1
      # ...y el navegador por el mismo origen: server.ts reenvia /api y le
      # inyecta el meta del gateway a la pagina.
      APORTAYA_GATEWAY_INTERNO: http://gateway:8080
      # Angular SSR rechaza con 400 todo host que no este en su lista (defensa contra
      # SSRF): angular.json solo trae aportaya.bo y localhost, asi que el dominio del
      # entorno llega por variable, sin reconstruir la imagen.
      NG_ALLOWED_HOSTS: ${WEB_HOSTS_PERMITIDOS}
      # Traefik agrega X-Forwarded-*: sin confiar en ellos, SSR arma las URL con el
      # host y el esquema internos.
      NG_TRUST_PROXY_HEADERS: x-forwarded-for,x-forwarded-host,x-forwarded-port,x-forwarded-proto,x-forwarded-server
      # Dónde abrir la app en el navegador (el botón de /descargar). Del entorno: es una
      # dirección de este despliegue, no del producto.
      APORTAYA_URL_APP: ${URL_APP}
    networks: [interna, publica]

  # La app movil compilada para la web: se prueba desde un navegador, sin APK ni
  # TestFlight. Su nginx reenvia /api/ al gateway por el mismo origen.
  movil:
    image: aportaya/movil-web:test
    pull_policy: never
    restart: unless-stopped
    deploy:
      replicas: 1
      resources:
        limits:
          cpus: "0.25"
          memory: 256m
    cpus: "0.25"
    mem_limit: 256m
    healthcheck:
      test: ["CMD-SHELL", "wget -q -O /dev/null http://127.0.0.1:8080/ || exit 1"]
      interval: 15s
      timeout: 3s
      retries: 5
    # CU-188: con qué firmas puede abrir la app los enlaces de este dominio. Vacías, queda lo de TEST y Apple no responde.
    environment:
      ANDROID_HUELLAS_SHA256: ${ANDROID_HUELLAS_SHA256:-}
      APPLE_TEAM_ID: ${APPLE_TEAM_ID:-}
    networks: [interna, publica]

"""

FRONTS = {
    "backoffice": "El portal de operacion",
    "portal-socios": "El portal del socio comercial",
    "web": "El sitio publico",
    "movil": "La app movil en el navegador",
}

CABECERA_FRONT = """# {titulo} — GENERADO por `python3 scripts/generar_compose.py --coolify`.
#
# Recortado del compose del backend, que es la unica fuente. Comparte con el sus dos redes
# externas: `aportaya-interna` es donde `gateway` resuelve por nombre —Docker resuelve el
# alias de servicio entre proyectos distintos mientras compartan la red— y `coolify` es por
# donde entra Traefik.
#
# No construye: la imagen la arma /opt/aportaya/bin/construir-fronts.sh en el host.
name: aportaya-{nombre}

networks:
  interna:
    external: true
    name: aportaya-interna
  publica:
    external: true
    name: coolify

services:
"""


def bloque_del_front(nombre):
    """Recorta el bloque de un servicio del texto de los fronts, con su comentario."""
    marca = f"\n  {nombre}:\n"
    i = TEXTO_DE_LOS_FRONTS.index(marca)
    # el comentario que lo precede es parte del bloque: explica por que ese front es asi
    corte = TEXTO_DE_LOS_FRONTS.rfind("\n\n", 0, i)
    # el primero del texto no tiene nada antes: empieza en cero
    inicio = 0 if corte == -1 else corte + 2
    fin = TEXTO_DE_LOS_FRONTS.find("\n\n", i)
    if fin == -1:
        fin = len(TEXTO_DE_LOS_FRONTS)
    return TEXTO_DE_LOS_FRONTS[inicio:fin].rstrip("\n") + "\n"


BLOQUE_DESPLEGADO = """  {nombre}:
    image: aportaya/{nombre}:test
    pull_policy: never
    restart: unless-stopped
    deploy:
      replicas: 1
      resources:
        limits:
          cpus: \"{cpus}\"
          memory: {memoria}
    cpus: \"{cpus}\"
    mem_limit: {memoria}
    read_only: true
    tmpfs:
      - /tmp
    depends_on:
{dependencias}
    environment:
{ambiente}
    healthcheck:
      test: ["CMD-SHELL", "wget -q -O /dev/null http://127.0.0.1:8080/actuator/health/readiness || exit 1"]
      interval: 10s
      timeout: 3s
      retries: 18
      start_period: 60s
    networks: [{redes}]
"""


def recursos_de(servicio):
    """Lee el presupuesto declarado para Kubernetes y lo convierte a Compose."""
    ruta = SERVICIOS / servicio / "descriptor.yml"
    texto = ruta.read_text(encoding="utf-8")
    memoria = re.search(r"^  memoria:\s*(\d+)Mi(?:\s+#.*)?\s*$", texto, re.M)
    cpu = re.search(r"^  cpu:\s*(\d+)m(?:\s+#.*)?\s*$", texto, re.M)
    if not memoria or not cpu:
        raise ValueError(f"{ruta}: recursos.memoria/cpu no se pueden traducir a Compose")
    return f"{int(cpu.group(1)) / 1000:.3f}".rstrip("0").rstrip("."), f"{memoria.group(1)}m"


def tope_de_java(servicio):
    """Lo que el descriptor cambia de Java: el porcentaje de la memoria y sus opciones. JDK_JAVA_OPTIONS gana sobre el de la imagen."""
    texto = (SERVICIOS / servicio / "descriptor.yml").read_text(encoding="utf-8")
    hallado = re.search(r"^  java_porcentaje:\s*(\d+)(?:\s+#.*)?\s*$", texto, re.M)
    opciones = re.search(r'^  java_opciones:\s*"([^"]+)"', texto, re.M)
    partes = [f"-XX:MaxRAMPercentage={hallado.group(1)}"] if hallado else []
    return " ".join(partes + ([opciones.group(1)] if opciones else [])) or None


# Arranque en OLAS de a cuatro, no los catorce a la vez. Arrancar una JVM de Spring es
# CPU pura durante un par de minutos, y catorce juntas llevaron la carga de la máquina a
# 73 —una máquina que además sostiene otro proyecto—. En olas, cada una espera a que la
# anterior esté SANA: el despliegue tarda un poco más y nadie se queda sin CPU.
# `identidad` va en la primera ola porque los demás validan tokens contra su JWKS.
TAMANO_DE_OLA = 4


def olas(servicios):
    orden = ["identidad"] + [s for s in servicios if s != "identidad"]
    return [orden[i:i + TAMANO_DE_OLA] for i in range(0, len(orden), TAMANO_DE_OLA)]


def dependencias_de(servicio, servicios):
    """El bloque depends_on: el esquema siempre, y la ola anterior sana si la hay."""
    lineas = ["      esquema:", "        condition: service_completed_successfully"]
    todas = olas(servicios)
    indice = next(i for i, ola in enumerate(todas) if servicio in ola)
    if indice > 0:
        for previo in todas[indice - 1]:
            lineas += [f"      {previo}:", "        condition: service_healthy"]
    return "\n".join(lineas)


# Quien entra a una red ademas de la interna.
REDES = {"identidad": "interna, whatsapp"}


# Variables que solo existen en el compose local, por servicio. Nunca llegan al desplegado.
SOLO_LOCAL = {
    "identidad": {"APORTAYA_ENTORNO_DESCARTABLE": "true"},
}


def cuenta_del_almacen(servicio, variable):
    """Desplegado, cada servicio entra al almacen de archivos con SU cuenta (condicion 117), que crea
    `despliegue/host/cuentas-del-almacen.sh` y solo alcanza su carpeta. Sin omision: nunca cae a la cuenta de otro."""
    if variable not in ("ARCHIVOS_USUARIO", "ARCHIVOS_CLAVE"):
        return None
    return "${" + servicio.upper().replace("-", "_") + "_" + variable + "}"


def valor_de_entorno(valor):
    """El valor de una variable de entorno como TEXTO de YAML, entre comillas dobles (H3.S2.M9, P-F6-1).

    Sin comillas, YAML tipa el valor antes de que Compose lo vea: `2026-12-15T00:00:00Z` llega al contenedor como
    `2026-12-15 00:00:00 +0000 UTC` (identidad no arranca, EvidenciaDeStepUpJwt.java:85), `true`/`off` como booleano,
    `0123` como numero sin el cero, `null`/`~` como nulo. Con comillas dobles llega el texto tal cual; `${VAR}` se
    interpola igual (la interpolacion de Compose no mira las comillas). Un string JSON es un escalar YAML con comillas
    dobles valido, con los escapes que hagan falta.

    El vacio NO se toca: `CLAVE:` sin valor es nulo para YAML, y Compose lo lee como «pasala desde el entorno del host
    o dejala sin definir»; `""` la fijaria vacia y pisaria el default del application.yml.
    """
    return "" if valor == "" else json.dumps(valor, ensure_ascii=False)


def variables_de(servicio):
    """Las variables que este servicio exige, leidas de su propia configuracion.

    Tambien los application-<perfil>.yml: `APORTAYA_CORS_ORIGENES` vive solo en los de
    staging/production y, al no leerlos, el compose desplegado no la declaraba: con
    PERFIL_SPRING=production nucleo-financiero, inversiones y el gateway morian por
    `aportaya.cors.origenes` (docs/evidencia/carril-D3/log-f2-perfil-production-*.txt).
    """
    archivos = sorted((SERVICIOS / servicio / "src/main/resources").glob("application*.yml"))
    if not archivos:
        return []
    texto = "\n".join(a.read_text(encoding="utf-8") for a in archivos)
    # Una linea comentada no declara variables.
    texto = "\n".join(linea.split("#", 1)[0] for linea in texto.splitlines())
    # Con digitos: `IDENTIDAD_STEP_UP_V1_HASTA` (REV-13 B7) no calzaba con [A-Z_]+ y el compose nunca la declaraba.
    declaradas = set(re.findall(r"\$\{([A-Z][A-Z0-9_]*)[:}]", texto))
    return sorted(declaradas | set(VARIABLES_SIN_PLACEHOLDER.get(servicio, [])))


def _sin_vacios_fijos():
    """Una credencial del desplegado con valor literal "" no se puede poner desde Coolify: el compose la fija vacia
    y la variable del entorno nunca llega al contenedor. Paso asi con las cuentas de servicio de grupos, entregas e
    inversiones en TEST (sorteo, entrega e inversiones fallando cerrados). Toda variable del desplegado lleva valor o
    `${VAR:-}`."""
    fijos = sorted(k for k, v in DE_ENTORNO.items() if v == "")
    if fijos:
        raise SystemExit("DE_ENTORNO con valores vacios fijos (usar ${VAR:-}): " + ", ".join(fijos))


def main():
    # Un solo barrido y un solo cuadro de variables para los dos destinos: si el
    # desplegado tuviera su propio generador, divergirian, y la divergencia
    # aparece recien cuando el entorno de pruebas no arranca.
    desplegado = "--coolify" in sys.argv[1:]
    _sin_vacios_fijos()

    servicios = sorted(
        d.name for d in SERVICIOS.iterdir() if (d / "descriptor.yml").is_file()
    )
    if not servicios:
        print("no hay servicios con descriptor: nada que generar")
        return 1

    sin_valor = []
    bloques = []
    for servicio in servicios:
        lineas = []
        for variable in variables_de(servicio):
            # Con `is not None` y no con `or`: una cadena vacia es un valor legitimo
            # —la clave de firma que se genera sola— y `or` la trataria como ausente.
            if desplegado:
                valor = cuenta_del_almacen(servicio, variable) or COMUNES_DESPLEGADO.get(variable)
                if valor is None:
                    valor = DE_ENTORNO.get(variable)
            else:
                valor = COMUNES.get(variable)
                if valor is None:
                    valor = DE_DESARROLLO.get(variable)
            if valor is None:
                valor = url_de_servicio(variable, servicios)
            if valor is None:
                sin_valor.append(f"{servicio}: {variable}")
                continue
            lineas.append(f"      {variable}: {valor_de_entorno(valor)}")
        if desplegado:
            # Cual perfil corre lo decide el entorno y no este archivo: `local`
            # trae el segundo factor de desarrollo —codigo fijo— y esa es
            # exactamente la clase de decision que no se hornea en el repositorio.
            lineas.append(f"      SPRING_PROFILES_ACTIVE: {valor_de_entorno('${PERFIL_SPRING}')}")
            # Tableros (D4): trazas OTLP apagadas (no hay Tempo en este compose); encenderlas es una variable del entorno.
            lineas.append(f"      TRAZAS_HABILITADAS: {valor_de_entorno('${TRAZAS_HABILITADAS:-false}')}")
            # L4 (2026-12-12): el Collector y Prometheus viven en este compose, asi que las metricas OTLP nacen
            # ENCENDIDAS (se apagan con METRICAS_OTLP_HABILITADAS=false).
            lineas.append(f"      METRICAS_OTLP_HABILITADAS: {valor_de_entorno('${METRICAS_OTLP_HABILITADAS:-true}')}")
            # TEST mantiene una réplica y un pool pequeño por servicio. Las réplicas
            # de producción y sus pools siguen definidos por descriptor.yml/Kubernetes.
            lineas.append("      SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE: \"5\"")
            # En TEST no quedan conexiones ociosas (lo exige scripts/auditoria/verificar_limites_compose.py).
            lineas.append("      SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE: \"0\"")
            if tope_de_java(servicio):
                lineas.append(f"      JDK_JAVA_OPTIONS: \"{tope_de_java(servicio)}\"")
            cpus, memoria = recursos_de(servicio)
            bloques.append(BLOQUE_DESPLEGADO.format(
                nombre=servicio, ambiente="\n".join(lineas), dependencias=dependencias_de(servicio, servicios),
                cpus=cpus, memoria=memoria, redes=REDES.get(servicio, "interna")))
        else:
            # El perfil `local` enciende el simulador de pagos y la mensajeria
            # simulada, que son los defaults del contrato de implementacion.
            lineas.append(f"      SPRING_PROFILES_ACTIVE: {valor_de_entorno('local')}")
            # El perfil `todo` levanta el Collector: en local las trazas y metricas viajan por OTLP.
            lineas.append("      TRAZAS_HABILITADAS: \"true\"")
            lineas.append("      METRICAS_OTLP_HABILITADAS: \"true\"")
            # F1.L4.M03: identidad falla cerrado sin JWT_CLAVE_FIRMA salvo en un entorno descartable
            # DECLARADO. Este compose es una maquina de desarrollo; el desplegado (--coolify) nunca
            # lo declara, y su application.yml tampoco, para que no se pueda heredar por omision.
            for variable, valor in SOLO_LOCAL.get(servicio, {}).items():
                lineas.append(f"      {variable}: {valor_de_entorno(valor)}")
            bloques.append(BLOQUE.format(nombre=servicio, ambiente="\n".join(lineas)))

    if sin_valor:
        print("Variables que ningun valor cubre; agregalas al script antes de generar:")
        for falta in sin_valor:
            print(f"  {falta}")
        return 1

    salida = SALIDA_DESPLEGADO if desplegado else SALIDA
    cabecera = CABECERA_DESPLEGADO if desplegado else CABECERA
    etiqueta = "desplegado (Coolify)" if desplegado else "perfil `todo`"
    salida.parent.mkdir(parents=True, exist_ok=True)
    salida.write_text(cabecera + "\n".join(bloques), encoding="utf-8")
    print(f"compose {etiqueta}: {len(servicios)} servicios -> {salida.relative_to(RAIZ)}")

    if desplegado:
        SALIDA_FRONTS.mkdir(parents=True, exist_ok=True)
        for nombre, titulo in FRONTS.items():
            destino = SALIDA_FRONTS / f"{nombre}.yml"
            destino.write_text(
                CABECERA_FRONT.format(titulo=titulo, nombre=nombre) + bloque_del_front(nombre),
                encoding="utf-8")
            print(f"  front {nombre} -> {destino.relative_to(RAIZ)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
