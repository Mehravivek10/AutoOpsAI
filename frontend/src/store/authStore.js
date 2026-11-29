import { create } from 'zustand'
const read = (key) => localStorage.getItem(key)
export const useAuthStore = create((set) => ({
  user: read('autoops_user') ? JSON.parse(read('autoops_user')) : null,
  accessToken: read('autoops_access_token'), refreshToken: read('autoops_refresh_token'),
  setAuth: (auth) => { localStorage.setItem('autoops_access_token', auth.accessToken); localStorage.setItem('autoops_refresh_token', auth.refreshToken); set({ accessToken:auth.accessToken, refreshToken:auth.refreshToken }) },
  setUser: (user) => { localStorage.setItem('autoops_user', JSON.stringify(user)); set({ user }) },
  clear: () => { ['autoops_user','autoops_access_token','autoops_refresh_token'].forEach(k=>localStorage.removeItem(k)); set({user:null,accessToken:null,refreshToken:null}) },
}))
