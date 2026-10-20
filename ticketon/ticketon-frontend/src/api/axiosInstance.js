const baseURL = import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080/api';

export async function request(path, options = {}) {
  const response = await fetch(`${baseURL}${path}`, options);
  if (!response.ok) throw new Error('API request failed');
  return response.json();
}

export { baseURL };
