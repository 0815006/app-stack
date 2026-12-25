import request, { http } from '@/utils/request'
import { encryptAuthPayload } from '@/utils/authCrypto'
import type { AuthPurpose } from '@/utils/authCrypto'

export interface AuthUser {
  empNo: string
  name: string
}

export interface CurrentUserResponse {
  authenticated: boolean
  user: AuthUser | null
}

export interface LoginInput {
  empNo: string
  password: string
}

export interface RegisterInput extends LoginInput {
  name: string
  confirmPassword: string
}

export interface ChangePasswordInput {
  currentPassword: string
  newPassword: string
  confirmPassword: string
}

interface TransitKeyResponse {
  kid: string
  algorithm: string
  publicKeySpki: string
}

interface ChallengeResponse {
  challengeToken: string
  expiresAt: string
}

interface CsrfResponse {
  headerName: string
  token: string
}

let csrfInitialized = false
let csrfPromise: Promise<void> | null = null

async function ensureCsrf(): Promise<void> {
  if (csrfInitialized) {
    return
  }
  if (!csrfPromise) {
    csrfPromise = http.get<CsrfResponse>('/auth/csrf')
      .then(() => {
        csrfInitialized = true
      })
      .finally(() => {
        csrfPromise = null
      })
  }
  await csrfPromise
}

async function issueChallenge(purpose: AuthPurpose): Promise<ChallengeResponse> {
  await ensureCsrf()
  return http.post<ChallengeResponse>('/auth/challenge', { purpose })
}

async function sendEncrypted<T>(
  path: string,
  purpose: AuthPurpose,
  payload: object,
): Promise<T> {
  await ensureCsrf()
  const [key, challenge] = await Promise.all([
    http.get<TransitKeyResponse>('/auth/transit-key'),
    issueChallenge(purpose),
  ])
  const envelope = encryptAuthPayload(purpose, payload, {
    kid: key.kid,
    publicKeySpki: key.publicKeySpki,
    challengeToken: challenge.challengeToken,
  })
  return http.post<T>(path, envelope)
}

export function getCurrentUser(): Promise<CurrentUserResponse> {
  return http.get<CurrentUserResponse>('/auth/me', { silent: true })
}

export function login(input: LoginInput): Promise<AuthUser> {
  return sendEncrypted<AuthUser>('/auth/login', 'LOGIN', input)
}

export function register(input: RegisterInput): Promise<AuthUser> {
  return sendEncrypted<AuthUser>('/auth/register', 'REGISTER', input)
}

export function changePassword(input: ChangePasswordInput): Promise<void> {
  return sendEncrypted<void>('/auth/password', 'CHANGE_PASSWORD', input)
}

export async function logout(): Promise<void> {
  await ensureCsrf()
  await request.post('/auth/logout')
}
