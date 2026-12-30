import { UserManager, WebStorageStateStore, type User } from 'oidc-client-ts'
import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
import { setTokenSource } from './api'
import { DEMO } from './demo'

interface Auth {
  name: string | null
  isOrganizer: boolean
  signIn: () => void
  signOut: () => void
}

const AuthContext = createContext<Auth | null>(null)

export function useAuth() {
  const auth = useContext(AuthContext)
  if (!auth) throw new Error('useAuth needs an AuthProvider')
  return auth
}

const manager = DEMO
  ? null
  : new UserManager({
      authority: import.meta.env.VITE_OIDC_AUTHORITY ?? 'http://localhost:8180/realms/seatrush',
      client_id: import.meta.env.VITE_OIDC_CLIENT_ID ?? 'seatrush-web',
      redirect_uri: `${location.origin}/`,
      post_logout_redirect_uri: `${location.origin}/`,
      scope: 'openid profile email',
      userStore: new WebStorageStateStore({ store: sessionStorage }),
      automaticSilentRenew: true,
    })

/** Completes the redirect from Keycloak. Runs once, before React renders, because the code is single use. */
export async function restoreSession(): Promise<User | null> {
  if (!manager) return null
  const params = new URLSearchParams(location.search)
  if (params.has('code') && params.has('state')) {
    try {
      const user = await manager.signinRedirectCallback()
      history.replaceState(null, '', typeof user.state === 'string' ? user.state : '/')
      return user
    } catch {
      history.replaceState(null, '', '/')
    }
  }
  const user = await manager.getUser()
  return user && !user.expired ? user : null
}

function rolesOf(user: User): string[] {
  const payload = user.access_token.split('.')[1] ?? ''
  const claims = JSON.parse(atob(payload.replace(/-/g, '+').replace(/_/g, '/'))) as {
    realm_access?: { roles?: string[] }
  }
  return claims.realm_access?.roles ?? []
}

export function AuthProvider({ initial, children }: { initial: User | null; children: ReactNode }) {
  const [user, setUser] = useState(initial)
  // Set during render so that queries fired by children on first mount already carry the token.
  setTokenSource(() => user?.access_token)

  useEffect(() => {
    if (!manager) return
    const clear = () => setUser(null)
    manager.events.addUserLoaded(setUser)
    manager.events.addUserUnloaded(clear)
    manager.events.addAccessTokenExpired(clear)
    return () => {
      manager.events.removeUserLoaded(setUser)
      manager.events.removeUserUnloaded(clear)
      manager.events.removeAccessTokenExpired(clear)
    }
  }, [])

  const roles = user ? rolesOf(user) : []
  const auth: Auth = DEMO
    ? { name: 'Demo Guest', isOrganizer: true, signIn: () => {}, signOut: () => {} }
    : {
        name: user ? (user.profile.name ?? user.profile.email ?? 'Signed in') : null,
        isOrganizer: roles.includes('organizer') || roles.includes('admin'),
        signIn: () => void manager!.signinRedirect({ state: location.pathname + location.search }),
        signOut: () => void manager!.signoutRedirect(),
      }
  return <AuthContext value={auth}>{children}</AuthContext>
}
