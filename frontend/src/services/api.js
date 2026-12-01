import { ApiError } from './stockService.js';

const API_BASE_URL = import.meta.env.VITE_API_URL || 'http://localhost:8080';

// Sends one request to the API. A failure becomes an ApiError whose message is the backend's
// { "message" } (for example "It is not your pick.") so the page can show it as is.
export async function call(path, { method = 'GET', token, body } = {}) {
  const headers = token ? { Authorization: `Bearer ${token}` } : {};
  const options = { method, headers };
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
    options.body = JSON.stringify(body);
  }
  const response = await fetch(`${API_BASE_URL}${path}`, options);
  if (!response.ok) {
    let data = null;
    try {
      data = await response.json();
    } catch {
      // No JSON body; the generic message below is used.
    }
    const fieldErrors = data && data.errors && typeof data.errors === 'object' ? data.errors : {};
    const message = (data && data.message) || Object.values(fieldErrors)[0] || `Request failed: ${response.status}`;
    throw new ApiError(response.status, message, fieldErrors);
  }
  if (response.status === 204) {
    return null;
  }
  return response.json();
}
