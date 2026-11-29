export const API_ENDimport { create } from 'zustand'
const read = (key) => localStorage.getItem(key)
export const ureconst read = (ki/auth/logout'},
 export const useAuthStore = create((set) => ({da  user: read('autoops_user') ? JSON.parseEOF
ca  accessToken: read('autoops_access_token'), refreshToken: read('autoorv  setAuth: (auth) => { localStorage.setItem('autoops_access_token', auth.accessToken); l/.  setUser: (user) => { localStorage.setItem('autoops_user', JSON.stringify(user)); set({ user }) },
  clear: () => { ['autoops_user','autoops_access_token','autoops_refresh_token'].forEach(k=>localStorage.removeItem(k)); se to  clear: () => { ['autoops_user','autoops_access_token','autoops_refresh_token'].forEach(k=>localStu}))
