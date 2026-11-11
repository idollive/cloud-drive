import request from './request'

export function login(data) {
  return request.post('/auth/login', data)
}

export function register(data) {
  return request.post('/auth/register', data)
}

export function getMe() {
  return request.get('/users/me')
}

export function logout() {
  return request.post('/auth/logout')
}

export function getHealth() {
  return request.get('/health')
}
