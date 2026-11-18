// Returns true if the token is missing, broken or expired
export function isTokenExpired(token?: string): boolean {
  if (!token) return true;
  try {
    const payload = token.split(".")[1];
    const json = JSON.parse(atob(payload.replace(/-/g, "+").replace(/_/g, "/")));
    return !json.exp || json.exp * 1000 < Date.now();
  } catch {
    return true;
  }
}