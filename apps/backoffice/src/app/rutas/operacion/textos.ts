/** Los textos del dominio operación, en voz de marca. Un archivo por dominio. */
export const textosOperacion = {
  billetera: {
    titulo: 'Billetera del titular',
    proposito: 'Ver el saldo real de una cuenta para atender una consulta o un reclamo, sin tocar nada.',
    cargando: 'Cargando el saldo de la cuenta',
    alcance: 'Este es solo el saldo de la billetera personal. El dinero de un grupo (pozos y aportes) y lo invertido no forman parte de lo gastable: lo comprometido en pozos se muestra aparte, y la posición de inversiones vive en su propia pantalla.',
    incoherente: 'No mostramos este saldo porque sus cifras no se pueden explicar (importes fuera de contrato, negativos o en monedas distintas). Es un problema de datos, no de la cuenta: reportalo con el código de seguimiento.',
    alCorteDe: 'Al corte de',
    enCero: 'La cuenta está en cero. No es un error de consulta: el titular todavía no recargó, o retiró todo.',
    actualizar: 'Actualizar saldo',
    saldoDe: 'Cuenta',
    otraCuenta: 'Consultar otra cuenta',
    cuentaEtiqueta: 'Identificador de la cuenta de billetera',
    cuentaAyuda: 'Tiene la forma 8-4-4-4-12. Lo trae el reclamo o la ficha del titular.',
    cuentaError: 'Ese identificador no tiene el formato de una cuenta de billetera.',
    consultar: 'Consultar saldo',
  },
  solicitudesEscaladas: {
    titulo: 'Solicitudes de ingreso escaladas',
    proposito: 'El organizador dejó vencer las 48 horas para resolver una solicitud de ingreso: le toca a operación.',
    cargando: 'Cargando las solicitudes escaladas',
    vacio: 'No hay solicitudes escaladas',
    vacioExplicacion: 'Ninguna solicitud lleva 48 horas sin respuesta del organizador. Cuando una cumpla el plazo, aparece acá.',
    registros: 'solicitudes',
    sinAdmisiones: 'Podés ver la cola, pero aceptar o rechazar es de quien tiene acceso a Admisiones. Pedí ese acceso o avisale a esa persona.',
  },
} as const
