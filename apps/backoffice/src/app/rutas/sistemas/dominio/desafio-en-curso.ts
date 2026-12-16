import { HttpClient } from '@angular/common/http'
import { inject, signal } from '@angular/core'
import { map, of, switchMap, throwError, type Observable } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'
import { AtaduraInvalida, cuerpoDelDesafio, problemaDeAtadura, type Atadura } from './paso-de-seguridad-v2'

/** The factor identity resolved for the challenge (`SalidaDesafioDeStepUp.tipoDeFactor`, identidad.yaml 2.2.0). */
export type FactorDelDesafio = 'TOTP' | 'CORREO' | 'SMS' | 'WHATSAPP' | 'RESPALDO'
/** Factors whose code is a message the server sends when the challenge opens: they can be resent. */
export const esFactorDeMensaje = (f: FactorDelDesafio | null): boolean => f === 'CORREO' || f === 'SMS' || f === 'WHATSAPP'

/**
 * The code was typed before the message existed: opening the challenge just sent it. The person types the new one and
 * confirms again; nothing was verified, nothing was spent.
 */
export class CodigoRecienEnviado extends Error {
  readonly codigo = 'CODIGO_RECIEN_ENVIADO'
  constructor(readonly factor: FactorDelDesafio) {
    super(`code just sent by ${factor}`)
  }
}

type SalidaDesafio = { desafioId: string; expiraEn: string; tipoDeFactor?: FactorDelDesafio }
type SalidaEvidencia = { evidencia: string }
type Abierto = { id: string; vence: number; factor: FactorDelDesafio; huella: string }

/** Margin so a challenge is not presented seconds before it expires (identity keeps it 5 minutes). */
const MARGEN_MS = 20_000

/**
 * A step-up challenge in two steps: open (the server picks the factor and, for a message factor, sends the code), then
 * verify the code typed AFTER that. Identity consumes a challenge on its first verification, right or wrong
 * (`CU04StepUp.verificar`), and every new challenge invalidates earlier e-mailed codes, so a message code is only valid
 * against the challenge that sent it. A TOTP code works against any live challenge, so for TOTP a missing or expired
 * challenge is reopened silently.
 */
export class DesafioEnCurso {
  /** Factor of the last opened challenge; `null` until one opens. */
  readonly factor = signal<FactorDelDesafio | null>(null)
  private abierto: Abierto | null = null

  constructor(
    private readonly http: HttpClient,
    private readonly gateway: string,
    private readonly ahora: () => number = Date.now,
  ) {}

  /** Opens a challenge bound to `atadura`. With a message factor this sends a new code and voids the previous ones. */
  abrir(atadura: Atadura): Observable<FactorDelDesafio> {
    const problema = problemaDeAtadura(atadura)
    if (problema) return throwError(() => new AtaduraInvalida(problema))
    const cuerpo = cuerpoDelDesafio(atadura)
    return this.http.post<SalidaDesafio>(`${this.gateway}/sesiones/desafios`, cuerpo, { context: contextoIdempotente() }).pipe(
      map((d) => {
        const factor = d.tipoDeFactor ?? 'TOTP'
        this.abierto = { id: d.desafioId, vence: Date.parse(d.expiraEn), factor, huella: JSON.stringify(cuerpo) }
        this.factor.set(factor)
        return factor
      }),
    )
  }

  /** Verifies `codigo` against the live challenge for `atadura` and returns the single-use evidence. */
  evidencia(atadura: Atadura, codigo: string): Observable<string> {
    const vivo = this.vivoPara(atadura)
    const abierto$ = vivo ? of(vivo) : this.abrir(atadura).pipe(map(() => this.abierto as Abierto))
    return abierto$.pipe(
      switchMap((a) => (vivo || a.factor === 'TOTP' ? this.verificar(a, codigo) : throwError(() => new CodigoRecienEnviado(a.factor)))),
    )
  }

  /** Forget the open challenge (dialog closed). */
  descartar(): void {
    this.abierto = null
  }

  private verificar(a: Abierto, codigo: string): Observable<string> {
    // Spent on the first attempt whatever the outcome: never reuse it.
    this.abierto = null
    return this.http
      .post<SalidaEvidencia>(`${this.gateway}/sesiones/desafios/${a.id}/verificacion`, { factor: { tipo: a.factor, valor: codigo } })
      .pipe(map((s) => s.evidencia))
  }

  private vivoPara(atadura: Atadura): Abierto | null {
    const a = this.abierto
    if (!a || problemaDeAtadura(atadura)) return null
    const misma = a.huella === JSON.stringify(cuerpoDelDesafio(atadura))
    return misma && a.vence - MARGEN_MS > this.ahora() ? a : null
  }
}

/** A `DesafioEnCurso` wired to the app's `HttpClient` and gateway (call in an injection context). */
export function desafioEnCurso(): DesafioEnCurso {
  return new DesafioEnCurso(inject(HttpClient), inject(GATEWAY))
}

/** Where the code comes from, said in plain words for the code field. */
export function origenDelCodigo(f: FactorDelDesafio | null, largo: number): { etiqueta: string; ayuda: string } {
  if (f === 'CORREO') return { etiqueta: `Código de ${largo} dígitos que te enviamos por correo`, ayuda: 'Te enviamos un código a tu correo. Vence en 5 minutos y sirve una sola vez.' }
  if (f === 'SMS' || f === 'WHATSAPP') return { etiqueta: `Código de ${largo} dígitos que te enviamos por mensaje`, ayuda: 'Te enviamos un código por mensaje. Vence en 5 minutos y sirve una sola vez.' }
  if (f === 'RESPALDO') return { etiqueta: 'Código de respaldo', ayuda: 'Usá uno de tus códigos de respaldo. Cada uno sirve una sola vez.' }
  return { etiqueta: `Código de ${largo} dígitos de tu aplicación de autenticación`, ayuda: `Abrí tu aplicación de autenticación y escribí el código de ${largo} dígitos. Sirve una sola vez.` }
}

