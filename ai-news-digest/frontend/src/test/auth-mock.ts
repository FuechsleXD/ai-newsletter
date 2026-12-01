/** Roles of the signed-in test user; renderApp sets them, the mock in setup.ts reads them. */
export const authState: { roles: string[]; signedIn: boolean } = { roles: ['ADMIN'], signedIn: true }

/** Unsigned test token: the frontend only reads the roles, the API checks the signature. */
export function tokenWithRoles(roles: string[]) {
  const encode = (value: object) => btoa(JSON.stringify(value)).replace(/=+$/, '')
  return `${encode({ alg: 'none' })}.${encode({ realm_access: { roles }, preferred_username: 'tester' })}.x`
}
