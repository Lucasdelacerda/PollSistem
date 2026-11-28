import { createContext, useContext, useMemo, useState } from 'react'

const AuthContext = createContext(null)
const USER_STORAGE_KEY = 'enquete-user'
const TOKEN_STORAGE_KEY = 'enquete-token'

function getSavedUser() {
  if (!localStorage.getItem(TOKEN_STORAGE_KEY)) {
    localStorage.removeItem(USER_STORAGE_KEY)
    return null
  }
  try {
    return JSON.parse(localStorage.getItem(USER_STORAGE_KEY))
  } catch {
    localStorage.removeItem(USER_STORAGE_KEY)
    localStorage.removeItem(TOKEN_STORAGE_KEY)
    return null
  }
}

export function AuthProvider({ children }) {
  const [user, setUser] = useState(getSavedUser)

  const login = (authResponse) => {
    localStorage.setItem(USER_STORAGE_KEY, JSON.stringify(authResponse.user))
    localStorage.setItem(TOKEN_STORAGE_KEY, authResponse.token)
    setUser(authResponse.user)
  }

  const logout = () => {
    localStorage.removeItem(USER_STORAGE_KEY)
    localStorage.removeItem(TOKEN_STORAGE_KEY)
    setUser(null)
  }

  const value = useMemo(() => ({ user, login, logout }), [user])
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const context = useContext(AuthContext)
  if (!context) throw new Error('useAuth deve ser usado dentro de AuthProvider')
  return context
}
