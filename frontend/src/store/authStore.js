import { create } from 'zustand'

export const useAuthStore = create((set) => ({
  session: null,
  initialized: false,
  setSession: (session) => set({ session, initialized: true }),
}))
