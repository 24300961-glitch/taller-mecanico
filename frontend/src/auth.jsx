import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { api, csrf, olvidarCsrf } from './api.js';
import { autenticarPasskey, completarPasskeyMfa } from './webauthn.js';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [me, setMe] = useState(null);
  const [cargando, setCargando] = useState(true);

  const refrescar = useCallback(async () => {
    try {
      const data = await api('/api/auth/me', { redirigir401: false });
      setMe(data);
      return data;
    } catch (e) {
      setMe(null);
      return null;
    }
  }, []);

  useEffect(() => {
    refrescar().finally(() => setCargando(false));
  }, [refrescar]);

  const login = useCallback(async (email, password) => {
    const t = await csrf();
    const res = await fetch('/login', {
      method: 'POST',
      credentials: 'same-origin',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded', [t.header]: t.token },
      body: new URLSearchParams({ email, password }),
      redirect: 'follow',
    });
    if (res.status === 429) {
      const data = await res.json().catch(() => ({}));
      return { ok: false, mensaje: data.message || 'Acceso bloqueado temporalmente por demasiados intentos fallidos.' };
    }
    const url = res.url || '';
    if (url.includes('codigoRespaldo=true')) return { ok: false, segundoFactor: true };
    if (url.includes('windowsHello=true')) {
      return { ok: false, passkeyRequired: true, enrollmentRequired: url.includes('registrarWindowsHello=true') };
    }
    if (url.includes('/dashboard')) {
      olvidarCsrf();
      const data = await refrescar();
      return { ok: true, me: data };
    }
    if (url.includes('error=desactivada')) {
      return { ok: false, mensaje: 'Tu cuenta está desactivada. Contacta al administrador del taller.' };
    }
    if (url.includes('error=bloqueada')) {
      return { ok: false, mensaje: 'Acceso bloqueado por 30 minutos después de cinco intentos fallidos.' };
    }
    return { ok: false, mensaje: 'Correo o contraseña incorrectos. Verifica tus datos e inténtalo de nuevo.' };
  }, [refrescar]);

  const verificarCodigoRespaldo = useCallback(async (codigo) => {
    const t = await csrf();
    const res = await fetch('/api/auth/respaldo/verificar', { method: 'POST', credentials: 'same-origin',
      headers: { 'Content-Type': 'application/json', Accept: 'application/json', [t.header]: t.token }, body: JSON.stringify({ codigo }) });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(data.message || 'Código incorrecto o ya utilizado.');
    olvidarCsrf(); const me = await refrescar(); return { ok: !!me };
  }, [refrescar]);

  const generarCodigosRespaldo = useCallback(async () => {
    const t = await csrf();
    const res = await fetch('/api/auth/respaldo/generar', { method: 'POST', credentials: 'same-origin',
      headers: { 'Content-Type': 'application/json', [t.header]: t.token }, body: '{}' });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(data.message || 'No se pudieron generar los códigos.');
    return data.codigos;
  }, []);

  const loginConPasskey = useCallback(async () => {
    const resultado = await autenticarPasskey();
    if (!resultado.authenticated) throw new Error('No se pudo verificar Windows Hello.');
    olvidarCsrf();
    await completarPasskeyMfa();
    olvidarCsrf();
    const data = await refrescar();
    return { ok: !!data, me: data };
  }, [refrescar]);

  /** Solicita un código de acceso de un solo uso (OTP) para el correo indicado. */
  const solicitarCodigoAcceso = useCallback(async (correo) => {
    const t = await csrf();
    const res = await fetch('/api/auth/login-solicitar-codigo', {
      method: 'POST',
      credentials: 'same-origin',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'application/json',
        [t.header]: t.token,
      },
      body: JSON.stringify({ correo }),
    });
    if (!res.ok) {
      const err = await res.json().catch(() => ({}));
      throw new Error(err.message || 'No se pudo enviar el código de acceso.');
    }
    return await res.json();
  }, []);

  /** Verifica un código de acceso de un solo uso y crea la sesión. */
  const verificarCodigoAcceso = useCallback(async (correo, codigo) => {
    const t = await csrf();
    const res = await fetch('/api/auth/login-verificar-codigo', {
      method: 'POST',
      credentials: 'same-origin',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'application/json',
        [t.header]: t.token,
      },
      body: JSON.stringify({ correo, codigo }),
    });
    if (!res.ok) {
      const err = await res.json().catch(() => ({}));
      throw new Error(err.message || 'Código de acceso inválido.');
    }
    const data = await res.json();
    if (data.passkeyRequired === 'true') {
      return {
        ...data,
        ok: false,
        passkeyRequired: true,
        enrollmentRequired: data.enrollmentRequired === 'true',
      };
    }
    if (data.segundoFactor === 'true') return { ok: false, segundoFactor: true, ...data };
    olvidarCsrf();
    const me = await refrescar();
    return { ok: true, me, ...data };
  }, [refrescar]);

  const logout = useCallback(async () => {
    try {
      const t = await csrf();
      await fetch('/logout', {
        method: 'POST',
        credentials: 'same-origin',
        headers: { [t.header]: t.token },
        redirect: 'follow',
      });
    } catch (e) {
      /* El cierre es local aunque falle la red */
    } finally {
      olvidarCsrf();
      setMe(null);
    }
  }, []);

  const tienePermiso = useCallback(
    (permiso) => !!me && Array.isArray(me.permisos) && me.permisos.includes(permiso),
    [me]
  );

  return (
    <AuthContext.Provider value={{ me, cargando, refrescar, login, loginConPasskey, logout, solicitarCodigoAcceso, verificarCodigoAcceso, verificarCodigoRespaldo, generarCodigosRespaldo, tienePermiso }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  return useContext(AuthContext);
}
