const API_URL = import.meta.env.VITE_API_URL ?? 'http://localhost:8080'
const TOKEN_STORAGE_KEY = 'enquete-token'

async function request(path, options = {}) {
  const token = localStorage.getItem(TOKEN_STORAGE_KEY)
  const response = await fetch(`${API_URL}${path}`, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...options.headers,
    },
  })

  if (!response.ok) {
    const body = await response.json().catch(() => null)
    throw new Error(body?.detail ?? body?.message ?? 'Não foi possível concluir a operação')
  }

  if (response.status === 204) return null
  return response.json()
}

export const api = {
  getPolls: () => request('/polls'),
  getPoll: (id) => request(`/poll/${id}`),
  getResults: (id) => request(`/polls/${id}/results`),
  createPoll: (data) => request('/poll', {
    method: 'POST',
    body: JSON.stringify(data),
  }),
  updatePoll: (id, data) => request(`/poll/${id}`, {
    method: 'PUT',
    body: JSON.stringify(data),
  }),
  deletePoll: (id) => request(`/poll/${id}`, {
    method: 'DELETE',
  }),
  vote: (pollId, optionId) => request(`/polls/${pollId}/vote`, {
    method: 'POST',
    body: JSON.stringify({ optionId }),
  }),
  register: (data) => request('/users', {
    method: 'POST',
    body: JSON.stringify(data),
  }),
  login: (data) => request('/users/login', {
    method: 'POST',
    body: JSON.stringify(data),
  }),
}
