import axios from "axios";

const axiosInstance = axios.create({
   baseURL: process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080",
  headers: {
    "Content-Type": "application/json",
  },
});

// Send the token with every request
axiosInstance.interceptors.request.use((config) => {
  if (typeof window !== "undefined") {
    try {
      const stored = localStorage.getItem("user");
      const token = stored ? JSON.parse(stored)?.token : null;
      if (token) {
        config.headers.Authorization = `Bearer ${token}`;
      }
    } catch {
      // Ignore broken storage data
    }
  }
  return config;
});

// If the token is missing or expired, go back to the login page
axiosInstance.interceptors.response.use(
  (response) => response,
  (error) => {
    const url: string = error.config?.url ?? "";
    const isAuthCall =
      url.includes("/api/users/login") || url.includes("/api/users/signup");

    if (
      error.response?.status === 401 &&
      !isAuthCall &&
      typeof window !== "undefined"
    ) {
      localStorage.removeItem("user");
      localStorage.removeItem("selectedProject");
      window.location.href = "/login";
    }
    return Promise.reject(error);
  }
);

export default axiosInstance;