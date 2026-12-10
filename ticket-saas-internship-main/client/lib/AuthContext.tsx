"use client";

import React, {
  createContext,
  useContext,
  useEffect,
  useState,
  ReactNode,
} from "react";

import { isTokenExpired } from "./jwt";

// User Type
export type User = {
  id: string;
  name: string;
  email: string;
  role: string;
  avatar?: string;
  group?: string;
  token?: string;
  createdAt?: any;
  phone?: string;
};

// Project Type
export type Project = {
  id: string;
  name: string;
  key?: string;
  ownerId?: string;
  memberIds?: string[];
  description?: string;
};

// Auth Context Type
type AuthContextType = {
  user: User | null;
  isAuthenticated: boolean;
  isLoading: boolean;

  login: (user: User) => void;
  logout: () => void;

  selectedProject: Project | null;
  setSelectedProject: (project: Project | null) => void;
};

// Create Context
const AuthContext = createContext<AuthContextType | undefined>(
  undefined
);

// Auth Provider
export const AuthProvider = ({
  children,
}: {
  children: ReactNode;
}) => {
  const [user, setUser] = useState<User | null>(null);

  const [selectedProject, setSelectedProjectState] =
    useState<Project | null>(null);

  const [isLoading, setIsLoading] = useState(true);

  // Load saved user and project
  useEffect(() => {
    const loadAuthData = () => {
      try {
        const storedUser = localStorage.getItem("user");

        if (storedUser) {
          const parsedUser: User = JSON.parse(storedUser);

          // Check token expiration
          if (
            parsedUser.token &&
            isTokenExpired(parsedUser.token)
          ) {
            localStorage.removeItem("user");
            localStorage.removeItem("selectedProject");
          } else {
            setUser(parsedUser);
          }
        }

        // Load selected project only if user exists
        const currentUser = localStorage.getItem("user");

        if (currentUser) {
          const storedProject =
            localStorage.getItem("selectedProject");

          if (storedProject) {
            setSelectedProjectState(
              JSON.parse(storedProject)
            );
          }
        }
      } catch (error) {
        console.error("Error loading authentication:", error);

        localStorage.removeItem("user");
        localStorage.removeItem("selectedProject");

        setUser(null);
        setSelectedProjectState(null);
      } finally {
        setIsLoading(false);
      }
    };

    loadAuthData();
  }, []);

  // Login Function
  const login = (userData: User) => {
    try {
      localStorage.setItem("user", JSON.stringify(userData));

      setUser(userData);
    } catch (error) {
      console.error("Login storage error:", error);
    }
  };

  // Logout Function
  const logout = () => {
    localStorage.removeItem("user");
    localStorage.removeItem("selectedProject");

    setUser(null);
    setSelectedProjectState(null);
  };

  // Select Project Function
  const handleSelectProject = (project: Project | null) => {
    setSelectedProjectState(project);

    if (project) {
      localStorage.setItem(
        "selectedProject",
        JSON.stringify(project)
      );
    } else {
      localStorage.removeItem("selectedProject");
    }
  };

  // Context Value
  const contextValue: AuthContextType = {
    user,
    isAuthenticated: !!user,
    isLoading,
    login,
    logout,
    selectedProject,
    setSelectedProject: handleSelectProject,
  };

  return (
    <AuthContext.Provider value={contextValue}>
      {children}
    </AuthContext.Provider>
  );
};

// Custom Hook
export const useAuth = (): AuthContextType => {
  const context = useContext(AuthContext);

  if (context === undefined) {
    throw new Error(
      "useAuth must be used inside AuthProvider"
    );
  }

  return context;
};
