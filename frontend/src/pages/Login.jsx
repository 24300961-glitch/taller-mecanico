import { useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { useAuth } from '../auth.jsx';
import BrandPanel from '../components/BrandPanel.jsx';
import { Alerta, BotonCargando, PasswordConOjo, useAlerta } from '../components/ui.jsx';
import { registrarPasskey } from '../webauthn.js';

const AVISOS = {
  error: 'Correo o contraseña incorrectos. Verifica tus datos e inténtalo de nuevo.',
  logout: 'Sesión cerrada correctamente.',
  reset: 'Contraseña restablecida. Inicia sesión con tu nueva contraseña.',
  registro: 'Cuenta creada correctamente. Inicia sesión con tu correo y contraseña.',
  password: 'Contraseña actualizada. Por seguridad, inicia sesión nuevamente.',
  expirada: 'Tu sesión se cerró porque cambiaron tus permisos o tu contraseña. Inicia sesión de nuevo.',
  sesion: 'Inicia sesión para continuar.',
  bloqueada: 'Acceso bloqueado temporalmente por demasiados intentos fallidos. Intenta de nuevo más tarde.',
};

export default function Login() {
  const { login, loginConPasskey, solicitarCodigoAcceso, verificarCodigoAcceso, verificarCodigoRespaldo } = useAuth();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const [modo, setModo] = useState('contrasena'); // 'contrasena' | 'otp'
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [codigo, setCodigo] = useState('');
  const [codigoEnviado, setCodigoEnviado] = useState(false);
  const [segundoFactor, setSegundoFactor] = useState(params.get('codigoRespaldo') === 'true');
  const [passkeyPendiente, setPasskeyPendiente] = useState(params.get('windowsHello') === 'true');
  const [registroPasskeyPendiente, setRegistroPasskeyPendiente] = useState(params.get('registrarWindowsHello') === 'true');
  const [nombrePasskey, setNombrePasskey] = useState('Windows Hello');
  const [errores, setErrores] = useState({});
  const [ocupado, setOcupado] = useState(false);
  const { alerta, mostrar, mostrarError, limpiar } = useAlerta();

  const avisoInicial = (() => {
    if (params.get('error') === 'desactivada')
      return { tipo: 'danger', mensaje: 'Tu cuenta está desactivada. Contacta al administrador del taller.' };
    if (params.get('error') === 'bloqueada')
      return { tipo: 'danger', mensaje: AVISOS.bloqueada };
    for (const k of Object.keys(AVISOS)) {
      if (params.get(k) !== null)
        return { tipo: k === 'error' || k === 'bloqueada' ? 'danger' : k === 'expirada' || k === 'sesion' ? 'warning' : 'success', mensaje: AVISOS[k] };
    }
    return null;
  })();

  const enviarContrasena = async (ev) => {
    ev.preventDefault();
    limpiar();
    const e = {};
    if (!email || !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email.trim())) e.email = 'Ingresa un correo electrónico válido';
    if (!password) e.password = 'Ingresa tu contraseña';
    setErrores(e);
    if (Object.keys(e).length > 0) {
      mostrar('danger', 'Completa correctamente tu correo y contraseña.');
      return;
    }
    setOcupado(true);
    try {
      const r = await login(email.trim(), password);
      if (r.ok) navigate('/dashboard', { replace: true });
      else if (r.passkeyRequired) {
        setPasskeyPendiente(true);
        setRegistroPasskeyPendiente(r.enrollmentRequired);
      }
      else if (r.segundoFactor) setSegundoFactor(true);
      else mostrar('danger', r.mensaje);
    } catch (err) {
      mostrarError(err);
    } finally {
      setOcupado(false);
    }
  };

  const verificarRespaldo = async (ev) => {
    ev.preventDefault(); setOcupado(true); limpiar();
    try { const r = await verificarCodigoRespaldo(codigo); if (r.ok) navigate('/dashboard', { replace: true }); }
    catch (err) { mostrarError(err); } finally { setOcupado(false); }
  };

  const verificarWindowsHello = async () => {
    setOcupado(true); limpiar();
    try {
      const r = await loginConPasskey();
      if (r.ok) navigate('/dashboard', { replace: true });
      else mostrar('danger', 'No se pudo verificar Windows Hello.');
    } catch (err) {
      mostrarError(err);
    } finally {
      setOcupado(false);
    }
  };

  const registrarWindowsHello = async (ev) => {
    ev.preventDefault(); setOcupado(true); limpiar();
    try {
      await registrarPasskey(nombrePasskey);
      setRegistroPasskeyPendiente(false);
      window.history.replaceState({}, '', '/login?windowsHello=true');
      mostrar('success', 'Dispositivo registrado. Ahora confirma tu identidad con Windows Hello para continuar.');
    } catch (err) {
      mostrarError(err);
    } finally {
      setOcupado(false);
    }
  };

  const entrarConWindowsHello = async () => {
    limpiar();
    setOcupado(true);
    try {
      const r = await loginConPasskey();
      if (r.ok) navigate('/dashboard', { replace: true });
      else mostrar('danger', 'No se pudo iniciar sesión con Windows Hello.');
    } catch (err) {
      mostrarError(err);
    } finally {
      setOcupado(false);
    }
  };

  const solicitarCodigo = async () => {
    limpiar();
    if (!email || !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email.trim())) {
      setErrores({ email: 'Ingresa un correo electrónico válido' });
      mostrar('danger', 'Ingresa un correo válido.');
      return;
    }
    setOcupado(true);
    try {
      await solicitarCodigoAcceso(email.trim());
      setCodigoEnviado(true);
      mostrar('success', 'Se envió un código de acceso a tu correo. Revísalo e ingrésalo abajo.');
    } catch (err) {
      mostrarError(err);
    } finally {
      setOcupado(false);
    }
  };

  const verificarCodigo = async (ev) => {
    ev.preventDefault();
    limpiar();
    const e = {};
    if (!codigo || !/^\d{6}$/.test(codigo.trim())) e.codigo = 'Ingresa el código de 6 dígitos.';
    setErrores(e);
    if (Object.keys(e).length > 0) {
      mostrar('danger', 'Ingresa el código de 6 dígitos.');
      return;
    }
    setOcupado(true);
    try {
      const r = await verificarCodigoAcceso(email.trim(), codigo.trim());
      if (r.ok) navigate('/dashboard', { replace: true });
      else if (r.passkeyRequired) {
        setPasskeyPendiente(true);
        setRegistroPasskeyPendiente(r.enrollmentRequired);
      }
      else if (r.segundoFactor) setSegundoFactor(true);
      else mostrar('danger', r.mensaje || 'No se pudo verificar el código.');
    } catch (err) {
      mostrarError(err);
    } finally {
      setOcupado(false);
    }
  };

  return (
    <div className="container-fluid login-shell">
      <div className="row g-0 login-shell">
        <BrandPanel variante="login" />
        <div className="col-lg-6 form-panel d-flex align-items-center justify-content-center p-3 p-sm-4 p-md-5">
          <div className="w-100 py-4" style={{ maxWidth: '440px' }}>
            <h2 className="h4 fw-bold mb-1">Bienvenido de nuevo</h2>
            <p className="text-muted mb-4">Ingresa a tu cuenta para continuar.</p>
            {avisoInicial && <Alerta tipo={avisoInicial.tipo} mensaje={avisoInicial.mensaje} onCerrar={() => {}} />}
            {alerta && <Alerta tipo={alerta.tipo} mensaje={alerta.mensaje} detalles={alerta.detalles} onCerrar={limpiar} />}

            {!segundoFactor && !passkeyPendiente && <div className="mb-3">
              <div className="btn-group w-100" role="group">
                <button
                  type="button"
                  className={`btn btn-outline-secondary ${modo === 'contrasena' ? 'btn-secondary active' : ''}`}
                  onClick={() => { setModo('contrasena'); limpiar(); }}
                >
                  Contraseña
                </button>
                <button
                  type="button"
                  className={`btn btn-outline-secondary ${modo === 'otp' ? 'btn-secondary active' : ''}`}
                  onClick={() => { setModo('otp'); limpiar(); }}
                >
                  Código de acceso (sin contraseña)
                </button>
              </div>
            </div>}

            {segundoFactor ? (
              <form onSubmit={verificarRespaldo}>
                <label htmlFor="codigoRespaldo" className="form-label">Código de respaldo</label>
                <input id="codigoRespaldo" className="form-control mb-3" autoComplete="one-time-code" required
                  value={codigo} onChange={(e) => setCodigo(e.target.value)} placeholder="XXXX-XXXX-XXXX" />
                <p className="small text-muted">Cada código sirve una sola vez.</p>
                <BotonCargando type="submit" className="btn btn-login-primary w-100" cargando={ocupado} textoCargando="Verificando...">Verificar e ingresar</BotonCargando>
              </form>
            ) : passkeyPendiente ? (
              <section className="border rounded p-3 bg-white" aria-live="polite">
                <h3 className="h6 fw-bold">Verificación obligatoria</h3>
                {registroPasskeyPendiente ? (
                  <>
                    <p className="text-muted">Esta cuenta aún no tiene Windows Hello registrado. Registra este dispositivo para continuar.</p>
                    <form onSubmit={registrarWindowsHello}>
                      <label htmlFor="nombrePasskeyLogin" className="form-label">Nombre del dispositivo</label>
                      <input id="nombrePasskeyLogin" className="form-control mb-3" maxLength="100" required
                        value={nombrePasskey} onChange={(ev) => setNombrePasskey(ev.target.value)} />
                      <BotonCargando type="submit" className="btn btn-login-primary w-100" cargando={ocupado} textoCargando="Esperando a Windows...">
                        Registrar Windows Hello
                      </BotonCargando>
                    </form>
                  </>
                ) : (
                  <>
                    <p className="text-muted">Confirma con el PIN o la biometría de Windows Hello para entrar al sistema.</p>
                    <BotonCargando type="button" className="btn btn-login-primary w-100" cargando={ocupado}
                      textoCargando="Esperando a Windows..." onClick={verificarWindowsHello}>
                      Verificar con Windows Hello
                    </BotonCargando>
                  </>
                )}
                <button type="button" className="btn btn-link w-100 mt-2" disabled={ocupado}
                  onClick={() => { setPasskeyPendiente(false); setSegundoFactor(true); setCodigo(''); limpiar(); }}>
                  Usar un código de respaldo de emergencia
                </button>
              </section>
            ) : modo === 'contrasena' && (
              <form noValidate onSubmit={enviarContrasena}>
                <div className="mb-3">
                  <label htmlFor="email" className="form-label">Correo electrónico</label>
                  <input
                    type="email" id="email" name="email"
                    className={`form-control${errores.email ? ' is-invalid' : ''}`}
                    maxLength="190" placeholder="tu@correo.com" required autoFocus autoComplete="email"
                    value={email} onChange={(e) => setEmail(e.target.value)}
                  />
                  {errores.email && <div className="invalid-feedback">{errores.email}</div>}
                </div>
                <div className="mb-3">
                  <label htmlFor="password" className="form-label">Contraseña</label>
                  <PasswordConOjo
                    id="password" name="password" placeholder="••••••••" required autoComplete="current-password"
                    maxLength="72" value={password} onChange={(e) => setPassword(e.target.value)}
                    className={`form-control${errores.password ? ' is-invalid' : ''}`}
                  />
                  {errores.password && <div className="invalid-feedback d-block">{errores.password}</div>}
                </div>
                <div className="d-flex justify-content-end mb-4">
                  <Link to="/recuperar" className="small link-muted">¿Olvidaste tu contraseña?</Link>
                </div>
                <BotonCargando type="submit" className="btn btn-login-primary w-100" cargando={ocupado} textoCargando="Verificando...">
                  Entrar al portal
                </BotonCargando>
                <button type="button" className="btn btn-outline-primary w-100 mt-2" onClick={entrarConWindowsHello} disabled={ocupado}>
                  Entrar con PIN de Windows Hello
                </button>
                <div className="form-text mt-2">Windows verifica tu PIN en este dispositivo; el taller no lo recibe.</div>
              </form>
            )}

            {modo === 'otp' && (
              <>
                {!codigoEnviado && (
                  <form noValidate onSubmit={(ev) => { ev.preventDefault(); solicitarCodigo(); }}>
                    <div className="mb-3">
                      <label htmlFor="email" className="form-label">Correo electrónico</label>
                      <input
                        type="email" id="email" name="email"
                        className={`form-control${errores.email ? ' is-invalid' : ''}`}
                        maxLength="190" placeholder="tu@correo.com" required autoFocus autoComplete="email"
                        value={email} onChange={(e) => setEmail(e.target.value)}
                      />
                      {errores.email && <div className="invalid-feedback">{errores.email}</div>}
                    </div>
                    <div className="form-text">
                      Se enviará un código de 6 dígitos a tu correo para acceder sin contraseña.
                    </div>
                    <BotonCargando type="submit" className="btn btn-accent w-100" cargando={ocupado} textoCargando="Enviando...">
                      Enviar código de acceso
                    </BotonCargando>
                  </form>
                )}
                {codigoEnviado && (
                  <form noValidate onSubmit={verificarCodigo}>
                    <div className="mb-3">
                      <label htmlFor="codigo" className="form-label">Código de acceso (6 dígitos)</label>
                      <input
                        type="text" id="codigo" name="codigo" maxLength="6"
                        className={`form-control${errores.codigo ? ' is-invalid' : ''}`}
                        placeholder="123456" required autoFocus
                        value={codigo} onChange={(e) => setCodigo(e.target.value)}
                      />
                      {errores.codigo && <div className="invalid-feedback">{errores.codigo}</div>}
                    </div>
                    <div className="form-text">
                      El código es de un solo uso y expira en 10 minutos.
                    </div>
                    <div className="d-flex gap-2 mb-3">
                      <BotonCargando type="submit" className="btn btn-accent w-50" cargando={ocupado} textoCargando="Verificando...">
                        Verificar código
                      </BotonCargando>
                      <button type="button" className="btn btn-outline-secondary w-50" onClick={() => { setCodigoEnviado(false); setCodigo(''); limpiar(); }}>
                        Volver a enviar
                      </button>
                    </div>
                  </form>
                )}
              </>
            )}

            <div className="my-4 text-center divider-text">— o —</div>
            <div className="text-center">
              <p className="mb-2 text-muted small">¿No tienes cuenta?</p>
              <Link to="/registro" className="btn btn-outline-primary w-100" style={{ minHeight: '50px', borderRadius: '12px', fontWeight: 600 }}>
                Crear cuenta nueva
              </Link>
            </div>
            <div className="text-center mt-4 px-2">
              <small className="text-muted">Al continuar aceptas nuestras políticas de privacidad y términos de uso.</small>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
